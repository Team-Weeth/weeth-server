package com.weeth.domain.schedule.domain.entity

import com.weeth.domain.club.fixture.ClubTestFixture
import com.weeth.domain.schedule.domain.enums.CalendarColor
import com.weeth.domain.schedule.domain.enums.CalendarType
import com.weeth.domain.schedule.fixture.ScheduleCalendarTestFixture
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe

class ScheduleCalendarTest :
    StringSpec({
        val club = ClubTestFixture.createClub()

        "defaultsFor는 기본 캘린더와 세션 캘린더를 만든다" {
            val calendars = ScheduleCalendar.defaultsFor(club)

            calendars.map { it.type } shouldContainExactly listOf(CalendarType.DEFAULT, CalendarType.SESSION)
            calendars.map { it.name } shouldContainExactly listOf("캘린더", "세션")
            calendars.map { it.color } shouldContainExactly listOf(CalendarColor.SECONDARY, CalendarColor.PRIMARY)
            calendars.all { it.club == club } shouldBe true
        }

        "기본 캘린더 색은 커스텀 캘린더가 고를 수 없는 색이다" {
            ScheduleCalendar.defaultsFor(club).all { !it.color.isCustomSelectable } shouldBe true
        }

        "세션 캘린더에는 일반 일정을 넣을 수 없다" {
            ScheduleCalendarTestFixture.createSessionCalendar(club = club).acceptsEvent shouldBe false
        }

        "기본·커스텀 캘린더에는 일반 일정을 넣을 수 있다" {
            ScheduleCalendarTestFixture.createDefaultCalendar(club = club).acceptsEvent shouldBe true
            ScheduleCalendarTestFixture.createCalendar(club = club).acceptsEvent shouldBe true
        }
    })
