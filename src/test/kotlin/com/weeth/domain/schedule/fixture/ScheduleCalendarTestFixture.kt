package com.weeth.domain.schedule.fixture

import com.weeth.domain.club.domain.entity.Club
import com.weeth.domain.club.fixture.ClubTestFixture
import com.weeth.domain.schedule.domain.entity.ScheduleCalendar
import com.weeth.domain.schedule.domain.enums.CalendarColor
import com.weeth.domain.schedule.domain.enums.CalendarType
import org.springframework.test.util.ReflectionTestUtils

object ScheduleCalendarTestFixture {
    fun createCalendar(
        id: Long = 0L,
        club: Club = ClubTestFixture.createClub(),
        name: String = "홍보부",
        color: CalendarColor = CalendarColor.PINK,
        type: CalendarType = CalendarType.CUSTOM,
    ): ScheduleCalendar {
        val calendar = ScheduleCalendar(club = club, name = name, color = color, type = type)
        if (id != 0L) ReflectionTestUtils.setField(calendar, "id", id)
        return calendar
    }

    fun createDefaultCalendar(
        id: Long = 0L,
        club: Club = ClubTestFixture.createClub(),
    ): ScheduleCalendar =
        createCalendar(
            id = id,
            club = club,
            name = ScheduleCalendar.DEFAULT_CALENDAR_NAME,
            color = CalendarColor.SECONDARY,
            type = CalendarType.DEFAULT,
        )

    fun createSessionCalendar(
        id: Long = 0L,
        club: Club = ClubTestFixture.createClub(),
    ): ScheduleCalendar =
        createCalendar(
            id = id,
            club = club,
            name = ScheduleCalendar.SESSION_CALENDAR_NAME,
            color = CalendarColor.PRIMARY,
            type = CalendarType.SESSION,
        )
}
