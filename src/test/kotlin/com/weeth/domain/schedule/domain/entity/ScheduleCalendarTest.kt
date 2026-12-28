package com.weeth.domain.schedule.domain.entity

import com.weeth.domain.club.fixture.ClubTestFixture
import com.weeth.domain.schedule.domain.enums.CalendarColor
import com.weeth.domain.schedule.domain.enums.CalendarType
import com.weeth.domain.schedule.fixture.ScheduleCalendarTestFixture
import io.kotest.assertions.throwables.shouldThrow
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

        "커스텀 캘린더를 만든다" {
            val calendar = ScheduleCalendar.createCustom(club, "홍보부", CalendarColor.PINK, currentCustomCount = 0)

            calendar.type shouldBe CalendarType.CUSTOM
            calendar.isCustom shouldBe true
            calendar.name shouldBe "홍보부"
            calendar.color shouldBe CalendarColor.PINK
        }

        "커스텀 캘린더가 이미 6개면 만들 수 없다" {
            shouldThrow<IllegalArgumentException> {
                ScheduleCalendar.createCustom(club, "학술부", CalendarColor.PINK, currentCustomCount = 6)
            }
        }

        "커스텀 캘린더는 기본 캘린더 전용 색을 쓸 수 없다" {
            shouldThrow<IllegalArgumentException> {
                ScheduleCalendar.createCustom(club, "홍보부", CalendarColor.SECONDARY, currentCustomCount = 0)
            }
        }

        "이름이 비었거나 20자를 넘으면 만들 수 없다" {
            shouldThrow<IllegalArgumentException> {
                ScheduleCalendar.createCustom(club, " ", CalendarColor.PINK, currentCustomCount = 0)
            }
            shouldThrow<IllegalArgumentException> {
                ScheduleCalendar.createCustom(club, "가".repeat(21), CalendarColor.PINK, currentCustomCount = 0)
            }
        }

        "update는 보낸 값만 바꾼다" {
            val calendar =
                ScheduleCalendarTestFixture.createCalendar(
                    club = club,
                    name = "홍보부",
                    color = CalendarColor.PINK,
                )

            calendar.update(name = "홍보·SNS부", color = null)
            calendar.name shouldBe "홍보·SNS부"
            calendar.color shouldBe CalendarColor.PINK

            calendar.update(name = null, color = CalendarColor.ORANGE)
            calendar.name shouldBe "홍보·SNS부"
            calendar.color shouldBe CalendarColor.ORANGE
        }

        "기본 캘린더는 수정할 수 없다" {
            shouldThrow<IllegalStateException> {
                ScheduleCalendarTestFixture.createDefaultCalendar(club = club).update(name = "전체", color = null)
            }
        }
    })
