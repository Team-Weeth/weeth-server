package com.weeth.domain.schedule.domain.repository

import com.weeth.domain.schedule.domain.entity.ScheduleCalendar
import com.weeth.domain.schedule.domain.enums.CalendarType

interface ScheduleCalendarReader {
    fun findByClubIdAndType(
        clubId: Long,
        type: CalendarType,
    ): ScheduleCalendar?
}
