package com.weeth.domain.schedule.application.usecase.query

import com.weeth.domain.club.domain.service.ClubMemberPolicy
import com.weeth.domain.club.domain.service.ClubPermissionPolicy
import com.weeth.domain.schedule.application.dto.response.AdminScheduleCalendarResponse
import com.weeth.domain.schedule.application.dto.response.ScheduleCalendarResponse
import com.weeth.domain.schedule.application.mapper.ScheduleCalendarMapper
import com.weeth.domain.schedule.domain.entity.ScheduleCalendar
import com.weeth.domain.schedule.domain.repository.EventRepository
import com.weeth.domain.schedule.domain.repository.ScheduleCalendarRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
@Transactional(readOnly = true)
class GetScheduleCalendarQueryService(
    private val scheduleCalendarRepository: ScheduleCalendarRepository,
    private val eventRepository: EventRepository,
    private val clubMemberPolicy: ClubMemberPolicy,
    private val clubPermissionPolicy: ClubPermissionPolicy,
    private val scheduleCalendarMapper: ScheduleCalendarMapper,
) {
    fun findAll(
        clubId: Long,
        userId: Long,
    ): List<ScheduleCalendarResponse> {
        clubMemberPolicy.getActiveMember(clubId, userId)

        return findAllSorted(clubId).map(scheduleCalendarMapper::toResponse)
    }

    /** 일정 수는 커스텀 캘린더에만 채운다. */
    fun findAllByAdmin(
        clubId: Long,
        userId: Long,
    ): List<AdminScheduleCalendarResponse> {
        clubPermissionPolicy.requireAdmin(clubId, userId)

        val eventCounts =
            eventRepository
                .countByClubIdGroupByCalendar(clubId)
                .associate { it.calendarId to it.eventCount }

        return findAllSorted(clubId).map { calendar ->
            val scheduleCount = if (calendar.isCustom) eventCounts[calendar.id] ?: 0L else null
            scheduleCalendarMapper.toAdminResponse(calendar, scheduleCount)
        }
    }

    // 캘린더 → 세션 → 커스텀(만든 순서)
    private fun findAllSorted(clubId: Long): List<ScheduleCalendar> =
        scheduleCalendarRepository
            .findAllByClubId(clubId)
            .sortedWith(compareBy({ it.type.ordinal }, { it.id }))
}
