package com.weeth.domain.session.application.usecase.command

import com.weeth.domain.attendance.domain.entity.Attendance
import com.weeth.domain.attendance.domain.repository.AttendanceRepository
import com.weeth.domain.cardinal.application.exception.CardinalNotFoundException
import com.weeth.domain.cardinal.domain.repository.CardinalReader
import com.weeth.domain.club.domain.entity.Club
import com.weeth.domain.club.domain.entity.ClubMember
import com.weeth.domain.club.domain.enums.MemberStatus
import com.weeth.domain.club.domain.repository.ClubMemberCardinalReader
import com.weeth.domain.club.domain.repository.ClubReader
import com.weeth.domain.club.domain.service.ClubPermissionPolicy
import com.weeth.domain.schedule.domain.enums.CalendarType
import com.weeth.domain.schedule.domain.repository.ScheduleCalendarReader
import com.weeth.domain.session.application.dto.request.SessionCreateRequest
import com.weeth.domain.session.application.event.SessionCreatedEvent
import com.weeth.domain.session.application.exception.RecurrenceEndDateBeforeStartException
import com.weeth.domain.session.application.exception.RecurrenceEndDateExceedsMaxException
import com.weeth.domain.session.application.exception.RecurrenceEndDateRequiredException
import com.weeth.domain.session.application.mapper.SessionMapper
import com.weeth.domain.session.domain.repository.SessionGroupRepository
import com.weeth.domain.session.domain.repository.SessionRepository
import com.weeth.domain.session.domain.service.RecurringSessionPolicy
import com.weeth.domain.user.domain.entity.User
import com.weeth.domain.user.domain.repository.UserReader
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class CreateSessionUseCase(
    private val sessionRepository: SessionRepository,
    private val attendanceRepository: AttendanceRepository,
    private val sessionGroupRepository: SessionGroupRepository,
    private val userReader: UserReader,
    private val cardinalReader: CardinalReader,
    private val sessionMapper: SessionMapper,
    private val clubReader: ClubReader,
    private val clubMemberCardinalReader: ClubMemberCardinalReader,
    private val clubPermissionPolicy: ClubPermissionPolicy,
    private val recurringSessionPolicy: RecurringSessionPolicy,
    private val eventPublisher: ApplicationEventPublisher,
    private val scheduleCalendarReader: ScheduleCalendarReader,
) {
    @Transactional
    fun create(
        clubId: Long,
        request: SessionCreateRequest,
        userId: Long,
    ) {
        clubPermissionPolicy.requireAdmin(clubId, userId)

        val club = clubReader.getClubById(clubId)
        val user = userReader.getById(userId)
        cardinalReader.findByClubIdAndCardinalNumber(clubId, request.cardinal) ?: throw CardinalNotFoundException()

        val members =
            clubMemberCardinalReader
                .findAllByClubIdAndCardinalNumber(clubId, request.cardinal, MemberStatus.ACTIVE)
                .map { it.clubMember }

        // 모든 동아리는 생성 시(또는 V27·V28에서) 세션 캘린더를 갖는다
        val calendarId =
            checkNotNull(scheduleCalendarReader.findByClubIdAndType(clubId, CalendarType.SESSION)) {
                "세션 캘린더가 없는 동아리입니다. clubId=$clubId"
            }.id

        when (request.recurrenceType) {
            null -> createSingleSession(club, request, user, members, calendarId)
            else -> createRecurringSessions(club, request, user, members, calendarId)
        }
    }

    private fun createSingleSession(
        club: Club,
        request: SessionCreateRequest,
        user: User,
        members: List<ClubMember>,
        calendarId: Long,
    ) {
        val session = sessionMapper.toEntity(club, request, user, calendarId)

        sessionRepository.save(session)
        attendanceRepository.saveAll(members.map { Attendance.create(session, it) })
        eventPublisher.publishEvent(
            SessionCreatedEvent(club.id, session.id, null, session.cardinal, session.title, session.start, 1, user.id),
        )
    }

    /**
     * 반복 세션 생성 메서드
     */
    private fun createRecurringSessions(
        club: Club,
        request: SessionCreateRequest,
        user: User,
        members: List<ClubMember>,
        calendarId: Long,
    ) {
        val recurrenceType = checkNotNull(request.recurrenceType)
        val startDate = request.start.toLocalDate()
        val endDate =
            request.recurrenceEndDate
                ?: throw RecurrenceEndDateRequiredException()

        if (endDate.isBefore(startDate)) {
            throw RecurrenceEndDateBeforeStartException()
        }
        if (endDate.isAfter(startDate.plusYears(1))) {
            throw RecurrenceEndDateExceedsMaxException()
        }

        val schedules = recurringSessionPolicy.calculateSchedules(request.start, request.end, recurrenceType, endDate)
        if (schedules.isEmpty()) {
            throw RecurrenceEndDateBeforeStartException()
        }

        val group = sessionMapper.toSessionGroup(request, endDate)
        sessionGroupRepository.save(group)

        val sessions = sessionMapper.toEntities(club, request, user, group, schedules, calendarId)
        sessionRepository.saveAll(sessions)

        val attendances = sessions.flatMap { session -> members.map { Attendance.create(session, it) } }
        attendanceRepository.saveAll(attendances)
        val firstSession = sessions.minBy { it.start }
        eventPublisher.publishEvent(
            SessionCreatedEvent(
                club.id,
                firstSession.id,
                group.id,
                firstSession.cardinal,
                firstSession.title,
                firstSession.start,
                sessions.size,
                user.id,
            ),
        )
    }
}
