package com.weeth.domain.schedule.domain.repository

import com.weeth.domain.schedule.domain.entity.ScheduleCalendar
import com.weeth.domain.schedule.domain.enums.CalendarColor
import com.weeth.domain.schedule.domain.enums.CalendarType
import org.springframework.data.jpa.repository.JpaRepository

interface ScheduleCalendarRepository :
    JpaRepository<ScheduleCalendar, Long>,
    ScheduleCalendarReader {
    // DEFAULT·SESSION은 동아리마다 1개만 생성되므로 단건 조회로 충분하다
    override fun findByClubIdAndType(
        clubId: Long,
        type: CalendarType,
    ): ScheduleCalendar?

    fun findAllByClubId(clubId: Long): List<ScheduleCalendar>

    fun countByClubIdAndType(
        clubId: Long,
        type: CalendarType,
    ): Long

    fun existsByClubIdAndName(
        clubId: Long,
        name: String,
    ): Boolean

    fun existsByClubIdAndColor(
        clubId: Long,
        color: CalendarColor,
    ): Boolean

    fun existsByClubIdAndNameAndIdNot(
        clubId: Long,
        name: String,
        id: Long,
    ): Boolean

    fun existsByClubIdAndColorAndIdNot(
        clubId: Long,
        color: CalendarColor,
        id: Long,
    ): Boolean
}
