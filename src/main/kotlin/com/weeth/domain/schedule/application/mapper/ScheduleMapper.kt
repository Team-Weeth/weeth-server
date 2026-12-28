package com.weeth.domain.schedule.application.mapper

import com.weeth.domain.attendance.domain.entity.Attendance
import com.weeth.domain.club.domain.entity.ClubMember
import com.weeth.domain.club.domain.enums.MemberStatus
import com.weeth.domain.file.domain.port.FileAccessUrlPort
import com.weeth.domain.schedule.application.dto.response.AdminScheduleDetailResponse
import com.weeth.domain.schedule.application.dto.response.AttendeeResponse
import com.weeth.domain.schedule.application.dto.response.ScheduleAttendanceStatus
import com.weeth.domain.schedule.application.dto.response.ScheduleDetailResponse
import com.weeth.domain.schedule.application.dto.response.ScheduleResponse
import com.weeth.domain.schedule.domain.entity.Event
import com.weeth.domain.schedule.domain.enums.Type
import com.weeth.domain.session.domain.entity.Session
import com.weeth.domain.user.application.dto.response.UserInfo
import org.springframework.stereotype.Component
import java.time.LocalDateTime

@Component
class ScheduleMapper(
    private val fileAccessUrlPort: FileAccessUrlPort,
) {
    fun toResponse(event: Event): ScheduleResponse =
        ScheduleResponse(
            id = event.id,
            title = event.title,
            start = event.start,
            end = event.end,
            type = Type.EVENT,
            calendarId = event.calendar.id,
            location = event.location,
            cardinal = event.cardinal,
        )

    fun toResponse(session: Session): ScheduleResponse =
        ScheduleResponse(
            id = session.id,
            title = session.title,
            start = session.start,
            end = session.end,
            type = Type.SESSION,
            calendarId = session.calendarId,
            location = session.location,
            cardinal = session.cardinal,
            sessionStatus = session.status,
        )

    fun toDetailResponse(
        event: Event,
        creatorMember: ClubMember?,
    ): ScheduleDetailResponse =
        ScheduleDetailResponse(
            id = event.id,
            type = Type.EVENT,
            calendarId = event.calendar.id,
            title = event.title,
            description = event.content,
            location = event.location,
            start = event.start,
            end = event.end,
            creatorName = event.user?.let { UserInfo.publicCreatorName(it, creatorMember) },
            creatorClubMemberId = creatorMember?.let { publicMemberId(it) },
            creatorProfileImageUrl = creatorMember?.let { resolveProfileImage(it) },
            myAttendanceStatus = null,
            attendedAt = null,
            totalAttendees = null,
            attendees = null,
        )

    fun toDetailResponse(
        session: Session,
        creatorMember: ClubMember?,
        attendances: List<Attendance>,
        myAttendanceStatus: ScheduleAttendanceStatus,
        attendedAt: LocalDateTime?,
    ): ScheduleDetailResponse =
        ScheduleDetailResponse(
            id = session.id,
            type = Type.SESSION,
            calendarId = session.calendarId,
            title = session.title,
            description = session.content,
            location = session.location,
            start = session.start,
            end = session.end,
            creatorName = session.user?.let { UserInfo.publicCreatorName(it, creatorMember) },
            creatorClubMemberId = creatorMember?.let { publicMemberId(it) },
            creatorProfileImageUrl = creatorMember?.let { resolveProfileImage(it) },
            myAttendanceStatus = myAttendanceStatus,
            attendedAt = attendedAt,
            totalAttendees = attendances.size,
            attendees = attendances.map { toAttendeeResponse(it.clubMember) },
        )

    fun toAdminDetailResponse(
        event: Event,
        creatorMember: ClubMember?,
    ): AdminScheduleDetailResponse =
        AdminScheduleDetailResponse(
            id = event.id,
            type = Type.EVENT,
            calendarId = event.calendar.id,
            title = event.title,
            description = event.content,
            location = event.location,
            cardinal = event.cardinal,
            start = event.start,
            end = event.end,
            creatorName = event.user?.name,
            creatorClubMemberId = creatorMember?.id,
            creatorProfileImageUrl = creatorMember?.let { resolveProfileImage(it) },
        )

    fun toAdminDetailResponse(
        session: Session,
        creatorMember: ClubMember?,
        attendances: List<Attendance>,
    ): AdminScheduleDetailResponse =
        AdminScheduleDetailResponse(
            id = session.id,
            type = Type.SESSION,
            calendarId = session.calendarId,
            title = session.title,
            description = session.content,
            location = session.location,
            cardinal = session.cardinal,
            start = session.start,
            end = session.end,
            creatorName = session.user?.name,
            creatorClubMemberId = creatorMember?.id,
            creatorProfileImageUrl = creatorMember?.let { resolveProfileImage(it) },
            code = session.code,
            totalAttendees = attendances.size,
            attendees = attendances.map { toAdminAttendeeResponse(it.clubMember) },
        )

    private fun toAttendeeResponse(member: ClubMember): AttendeeResponse =
        AttendeeResponse(
            clubMemberId = publicMemberId(member),
            name = if (isLeft(member)) UserInfo.ANONYMOUS_USER_NAME else member.user.name,
            department = member.user.department.takeIf { !isLeft(member) && member.user.studentInfoPublic },
            role = member.memberRole,
            profileImageUrl = resolveProfileImage(member),
        )

    private fun toAdminAttendeeResponse(member: ClubMember): AttendeeResponse =
        AttendeeResponse(
            clubMemberId = member.id,
            name = member.user.name,
            department = member.user.department,
            role = member.memberRole,
            profileImageUrl = resolveProfileImage(member),
        )

    // 유저용 멤버 상세는 활동 중인 멤버만 조회되므로, 열 수 없는 멤버의 ID는 내려주지 않는다.
    private fun publicMemberId(member: ClubMember): Long? = member.id.takeIf { member.isActive() }

    // 탈퇴(LEFT) 멤버의 사진은 게시글·댓글 작성자와 같은 기준으로 노출하지 않는다.
    private fun resolveProfileImage(member: ClubMember): String? {
        if (isLeft(member)) return null
        return member.currentProfileImageStorageKey()?.let { fileAccessUrlPort.resolve(it) }
    }

    private fun isLeft(member: ClubMember): Boolean = member.memberStatus == MemberStatus.LEFT
}
