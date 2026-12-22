package com.weeth.domain.schedule.application.mapper

import com.weeth.domain.schedule.application.dto.response.ScheduleCalendarResponse
import com.weeth.domain.schedule.domain.entity.ScheduleCalendar
import org.springframework.stereotype.Component

@Component
class ScheduleCalendarMapper {
    fun toResponse(
        calendar: ScheduleCalendar,
        scheduleCount: Long?,
    ): ScheduleCalendarResponse =
        ScheduleCalendarResponse(
            id = calendar.id,
            name = calendar.name,
            color = calendar.color,
            type = calendar.type,
            scheduleCount = scheduleCount,
        )
}
