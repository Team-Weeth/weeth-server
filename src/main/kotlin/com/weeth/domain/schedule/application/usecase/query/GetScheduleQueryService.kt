package com.weeth.domain.schedule.application.usecase.query

import com.weeth.domain.attendance.domain.entity.Attendance
import com.weeth.domain.attendance.domain.enums.AttendanceStatus
import com.weeth.domain.attendance.domain.repository.AttendanceReader
import com.weeth.domain.club.domain.entity.ClubMember
import com.weeth.domain.club.domain.repository.ClubMemberReader
import com.weeth.domain.club.domain.service.ClubMemberPolicy
import com.weeth.domain.club.domain.service.ClubPermissionPolicy
import com.weeth.domain.schedule.application.dto.response.AdminMonthlyScheduleResponse
import com.weeth.domain.schedule.application.dto.response.AdminScheduleDetailResponse
import com.weeth.domain.schedule.application.dto.response.EventResponse
import com.weeth.domain.schedule.application.dto.response.ScheduleAttendanceStatus
import com.weeth.domain.schedule.application.dto.response.ScheduleDetailResponse
import com.weeth.domain.schedule.application.dto.response.ScheduleResponse
import com.weeth.domain.schedule.application.exception.EventNotFoundException
import com.weeth.domain.schedule.application.mapper.EventMapper
import com.weeth.domain.schedule.application.mapper.ScheduleMapper
import com.weeth.domain.schedule.domain.enums.Type
import com.weeth.domain.schedule.domain.repository.EventRepository
import com.weeth.domain.session.application.exception.EndBeforeStartException
import com.weeth.domain.session.application.exception.SessionNotFoundException
import com.weeth.domain.session.domain.entity.Session
import com.weeth.domain.session.domain.enums.SessionStatus
import com.weeth.domain.session.domain.repository.SessionReader
import com.weeth.domain.user.domain.entity.User
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

@Service
@Transactional(readOnly = true)
class GetScheduleQueryService(
    private val eventRepository: EventRepository,
    private val sessionReader: SessionReader,
    private val attendanceReader: AttendanceReader,
    private val clubMemberReader: ClubMemberReader,
    private val clubMemberPolicy: ClubMemberPolicy,
    private val clubPermissionPolicy: ClubPermissionPolicy,
    private val scheduleMapper: ScheduleMapper,
    private val eventMapper: EventMapper,
) {
    fun findEvent(
        clubId: Long,
        userId: Long,
        eventId: Long,
    ): EventResponse {
        clubMemberPolicy.getActiveMember(clubId, userId)
        val event = eventRepository.findByIdOrNull(eventId) ?: throw EventNotFoundException()

        if (event.club.id != clubId) throw EventNotFoundException()

        return eventMapper.toResponse(event, findCreatorMember(clubId, event.user))
    }

    fun findMonthly(
        clubId: Long,
        userId: Long,
        cardinal: Int,
        start: LocalDateTime,
        end: LocalDateTime,
    ): List<ScheduleResponse> {
        clubMemberPolicy.getActiveMember(clubId, userId)

        val events =
            eventRepository
                .findByClubIdAndCardinalAndDateRange(clubId, cardinal, start, end)
                .map { scheduleMapper.toResponse(it) }

        val sessions =
            sessionReader
                .findAllByClubIdAndCardinalAndStartBetween(clubId, cardinal, start, end)
                .map { scheduleMapper.toResponse(it) }

        return (events + sessions).sortedBy { it.start }
    }

    fun findEventsByAdmin(
        clubId: Long,
        userId: Long,
        cardinal: Int?,
        start: LocalDateTime,
        end: LocalDateTime,
    ): List<EventResponse> {
        clubPermissionPolicy.requireAdmin(clubId, userId)
        val events =
            if (cardinal != null) {
                eventRepository.findByClubIdAndCardinalAndDateRange(clubId, cardinal, start, end)
            } else {
                eventRepository.findByClubIdAndDateRange(clubId, start, end)
            }
        return events.map { eventMapper.toAdminResponse(it) }
    }

    fun findDetail(
        clubId: Long,
        userId: Long,
        id: Long,
        type: Type,
    ): ScheduleDetailResponse {
        clubMemberPolicy.getActiveMember(clubId, userId)
        return when (type) {
            Type.EVENT -> {
                val event = eventRepository.findByIdOrNull(id) ?: throw EventNotFoundException()
                if (event.club.id != clubId) throw EventNotFoundException()
                scheduleMapper.toDetailResponse(event, findCreatorMember(clubId, event.user))
            }

            Type.SESSION -> {
                val session = sessionReader.getById(id)
                if (session.club.id != clubId) throw SessionNotFoundException()
                val now = LocalDateTime.now()
                val attendees = findAttendees(session, now)
                val myAttendance = attendanceReader.findBySessionAndUserId(session, userId)
                val myStatus = deriveAttendanceStatus(myAttendance, session, now)
                val attendedAt = myAttendance?.modifiedAt?.takeIf { myStatus == ScheduleAttendanceStatus.COMPLETED }
                scheduleMapper.toDetailResponse(
                    session,
                    findCreatorMember(clubId, session.user),
                    attendees,
                    myStatus,
                    attendedAt,
                )
            }
        }
    }

    fun findMonthlyByAdmin(
        clubId: Long,
        userId: Long,
        cardinal: Int?,
        start: LocalDateTime,
        end: LocalDateTime,
    ): AdminMonthlyScheduleResponse {
        clubPermissionPolicy.requireAdmin(clubId, userId)
        if (start.isAfter(end)) throw EndBeforeStartException()

        val events =
            if (cardinal != null) {
                eventRepository.findByClubIdAndCardinalAndDateRange(clubId, cardinal, start, end)
            } else {
                eventRepository.findByClubIdAndDateRange(clubId, start, end)
            }
        val sessions =
            if (cardinal != null) {
                sessionReader.findAllByClubIdAndCardinalAndStartBetween(clubId, cardinal, start, end)
            } else {
                sessionReader.findAllByClubIdAndStartBetween(clubId, start, end)
            }

        val schedules =
            (events.map { scheduleMapper.toResponse(it) } + sessions.map { scheduleMapper.toResponse(it) })
                .sortedBy { it.start }
        return AdminMonthlyScheduleResponse(
            eventCount = events.size,
            sessionGroupCount = countSessionGroups(sessions),
            schedules = schedules,
        )
    }

    fun findDetailByAdmin(
        clubId: Long,
        userId: Long,
        id: Long,
        type: Type,
    ): AdminScheduleDetailResponse {
        clubPermissionPolicy.requireAdmin(clubId, userId)
        return when (type) {
            Type.EVENT -> {
                val event = eventRepository.findByIdOrNull(id) ?: throw EventNotFoundException()
                if (event.club.id != clubId) throw EventNotFoundException()
                scheduleMapper.toAdminDetailResponse(event, findCreatorMember(clubId, event.user))
            }

            Type.SESSION -> {
                val session = sessionReader.getById(id)
                if (session.club.id != clubId) throw SessionNotFoundException()
                scheduleMapper.toAdminDetailResponse(
                    session,
                    findCreatorMember(clubId, session.user),
                    findAttendees(session, LocalDateTime.now()),
                )
            }
        }
    }

    // 일정은 생성자를 User로만 저장하므로 해당 동아리의 멤버 기록을 따로 찾는다. 탈퇴·추방 멤버도 포함한다
    private fun findCreatorMember(
        clubId: Long,
        creator: User?,
    ): ClubMember? = creator?.let { clubMemberReader.findByClubIdAndUserId(clubId, it.id) }

    // 한 요청 안에서 참석자 목록과 내 출석 상태가 같은 시점을 기준으로 판단되도록 now를 주입받는다
    private fun findAttendees(
        session: Session,
        now: LocalDateTime,
    ): List<Attendance> = attendanceReader.findAllBySession(session).filter { it.isShownAsAttendee(now) }

    // 어드민 일정 화면의 정기모임 목록이 반복 그룹 단위로 묶여 보이므로 개수도 같은 단위로 센다
    private fun countSessionGroups(sessions: List<Session>): Int =
        sessions.mapNotNull { it.sessionGroup?.id }.distinct().size + sessions.count { it.sessionGroup == null }

    private fun deriveAttendanceStatus(
        attendance: Attendance?,
        session: Session,
        now: LocalDateTime,
    ): ScheduleAttendanceStatus {
        if (attendance == null) {
            return when {
                session.isBeforeCheckIn(now) -> ScheduleAttendanceStatus.UPCOMING
                session.status == SessionStatus.OPEN && session.isCheckInAllowed(now) -> ScheduleAttendanceStatus.OPEN
                else -> ScheduleAttendanceStatus.ABSENT
            }
        }
        return when (attendance.status) {
            AttendanceStatus.ATTEND -> {
                ScheduleAttendanceStatus.COMPLETED
            }

            AttendanceStatus.ABSENT -> {
                ScheduleAttendanceStatus.ABSENT
            }

            AttendanceStatus.PENDING -> {
                val isOpen =
                    session.status == SessionStatus.OPEN &&
                        !now.isBefore(session.start) &&
                        !now.isAfter(session.end)
                if (isOpen) ScheduleAttendanceStatus.OPEN else ScheduleAttendanceStatus.UPCOMING
            }
        }
    }

    fun findYearly(
        clubId: Long,
        userId: Long,
        year: Int,
    ): Map<Int, List<ScheduleResponse>> {
        clubMemberPolicy.getActiveMember(clubId, userId)

        val start = LocalDateTime.of(year, 1, 1, 0, 0)
        val end = LocalDateTime.of(year, 12, 31, 23, 59, 59)

        val events =
            eventRepository
                .findByClubIdAndStartLessThanEqualAndEndGreaterThanEqualOrderByStartAsc(clubId, end, start)
                .map { scheduleMapper.toResponse(it) }

        val sessions =
            sessionReader
                .findAllByClubIdAndStartBetween(clubId, start, end)
                .map { scheduleMapper.toResponse(it) }

        return (events + sessions)
            .sortedBy { it.start }
            .flatMap { schedule ->
                (schedule.start.monthValue..schedule.end.monthValue).map { month -> month to schedule }
            }.groupBy({ it.first }, { it.second })
    }
}
