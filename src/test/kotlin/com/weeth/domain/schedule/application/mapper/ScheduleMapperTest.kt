package com.weeth.domain.schedule.application.mapper

import com.weeth.domain.file.domain.port.FileAccessUrlPort
import com.weeth.domain.schedule.fixture.ScheduleCalendarTestFixture
import com.weeth.domain.schedule.fixture.ScheduleTestFixture
import com.weeth.domain.session.domain.enums.SessionStatus
import com.weeth.domain.session.fixture.SessionTestFixture
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.mockk.mockk

class ScheduleMapperTest :
    StringSpec({
        val mapper = ScheduleMapper(mockk<FileAccessUrlPort>())

        "정기모임 일정 응답에는 세션 상태가 담긴다" {
            val session = SessionTestFixture.createSession(status = SessionStatus.CLOSED)

            mapper.toResponse(session).sessionStatus shouldBe SessionStatus.CLOSED
        }

        "일반 일정 응답의 세션 상태는 null이다" {
            mapper.toResponse(ScheduleTestFixture.createEvent()).sessionStatus shouldBe null
        }

        "일반 일정 응답에는 일정이 속한 캘린더 ID가 담긴다" {
            val event =
                ScheduleTestFixture.createEvent(
                    calendar = ScheduleCalendarTestFixture.createCalendar(id = 115L),
                )

            mapper.toResponse(event).calendarId shouldBe 115L
            mapper.toDetailResponse(event).calendarId shouldBe 115L
            mapper.toAdminDetailResponse(event).calendarId shouldBe 115L
        }

        "정기모임 일정 응답에는 세션 캘린더 ID가 담긴다" {
            val session = SessionTestFixture.createSession(calendarId = 102L)

            mapper.toResponse(session).calendarId shouldBe 102L
            mapper.toAdminDetailResponse(session, emptyList()).calendarId shouldBe 102L
        }
    })
