package com.weeth.domain.schedule.domain.entity

import com.weeth.domain.club.fixture.ClubTestFixture
import com.weeth.domain.schedule.fixture.ScheduleCalendarTestFixture
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.time.LocalDateTime

class EventTest :
    StringSpec({
        val club = ClubTestFixture.createClub()
        val start = LocalDateTime.of(2026, 3, 1, 10, 0)
        val end = LocalDateTime.of(2026, 3, 1, 12, 0)

        fun create(calendar: ScheduleCalendar?) =
            Event.create(
                club = club,
                title = "MT",
                content = null,
                location = null,
                cardinal = 1,
                start = start,
                end = end,
                user = null,
                calendar = calendar,
            )

        "지정한 캘린더에 속한 일정으로 생성된다" {
            val calendar = ScheduleCalendarTestFixture.createCalendar(club = club)

            create(calendar).calendar shouldBe calendar
        }

        "세션 캘린더를 지정하면 예외가 발생한다" {
            shouldThrow<IllegalArgumentException> {
                create(ScheduleCalendarTestFixture.createSessionCalendar(club = club))
            }
        }
    })
