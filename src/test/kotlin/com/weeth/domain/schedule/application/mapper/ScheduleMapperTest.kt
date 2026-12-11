package com.weeth.domain.schedule.application.mapper

import com.weeth.domain.file.domain.port.FileAccessUrlPort
import com.weeth.domain.schedule.fixture.ScheduleTestFixture
import com.weeth.domain.session.domain.enums.RecurrenceType
import com.weeth.domain.session.domain.enums.SessionStatus
import com.weeth.domain.session.domain.vo.SessionChangeability
import com.weeth.domain.session.fixture.SessionTestFixture
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.mockk.mockk
import java.time.LocalDate

class ScheduleMapperTest :
    StringSpec({
        val mapper = ScheduleMapper(mockk<FileAccessUrlPort>())
        val unrestricted =
            SessionChangeability.of(SessionTestFixture.createSession(), emptyList(), hasProcessedAttendance = false)

        "정기모임 일정 응답에는 세션 상태가 담긴다" {
            val session = SessionTestFixture.createSession(status = SessionStatus.CLOSED)

            mapper.toResponse(session).sessionStatus shouldBe SessionStatus.CLOSED
        }

        "일반 일정 응답의 세션 상태는 null이다" {
            mapper.toResponse(ScheduleTestFixture.createEvent()).sessionStatus shouldBe null
        }

        "어드민 상세: 반복 정기모임이면 반복 그룹 정보가 담긴다" {
            val group =
                SessionTestFixture.createSessionGroup(
                    id = 7L,
                    recurrenceType = RecurrenceType.WEEKLY,
                    recurrenceEndDate = LocalDate.of(2026, 6, 30),
                )
            val response =
                mapper.toAdminDetailResponse(
                    SessionTestFixture.createSession(sessionGroup = group),
                    emptyList(),
                    unrestricted,
                )

            response.sessionGroupId shouldBe 7L
            response.recurrenceType shouldBe RecurrenceType.WEEKLY
            response.recurrenceEndDate shouldBe LocalDate.of(2026, 6, 30)
        }

        "어드민 상세: 변경 가능 여부를 담고, 일반 일정은 null이다" {
            val session = SessionTestFixture.createSession(id = 2L)
            val previous =
                SessionTestFixture.createSession(
                    id = 1L,
                    start = session.start.minusWeeks(1),
                    end = session.end.minusWeeks(1),
                )
            val response =
                mapper.toAdminDetailResponse(
                    session,
                    emptyList(),
                    SessionChangeability.of(session, listOf(previous, session), hasProcessedAttendance = false),
                )
            val event = mapper.toAdminDetailResponse(ScheduleTestFixture.createEvent())

            response.cardinalChangeable shouldBe true
            response.recurrenceChangeable shouldBe true
            response.recurrenceTypeChangeable shouldBe false
            event.cardinalChangeable shouldBe null
            event.recurrenceChangeable shouldBe null
            event.recurrenceTypeChangeable shouldBe null
        }

        "어드민 상세: 단발 정기모임과 일반 일정은 반복 정보가 null이다" {
            val single = mapper.toAdminDetailResponse(SessionTestFixture.createSession(), emptyList(), unrestricted)
            val event = mapper.toAdminDetailResponse(ScheduleTestFixture.createEvent())

            listOf(single, event).forEach {
                it.sessionGroupId shouldBe null
                it.recurrenceType shouldBe null
                it.recurrenceEndDate shouldBe null
            }
        }
    })
