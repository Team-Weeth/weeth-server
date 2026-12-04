package com.weeth.domain.session.domain.entity

import com.weeth.domain.session.domain.enums.SessionStatus
import com.weeth.domain.session.fixture.SessionTestFixture
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.time.LocalDateTime

class SessionTest :
    StringSpec({
        "close는 status를 CLOSED로 변경한다" {
            val session = SessionTestFixture.createSession(status = SessionStatus.OPEN)

            session.close()

            session.status shouldBe SessionStatus.CLOSED
        }

        "이미 CLOSED 상태에서 close 호출 시 예외가 발생한다" {
            val session = SessionTestFixture.createSession(status = SessionStatus.CLOSED)

            shouldThrow<IllegalStateException> {
                session.close()
            }
        }

        "isBeforeCheckIn은 시작 10분 전보다 이전이면 true, 그 이후면 false를 반환한다" {
            val start = LocalDateTime.of(2026, 3, 1, 10, 0)
            val session = SessionTestFixture.createSession(start = start, end = start.plusHours(2))

            session.isBeforeCheckIn(start.minusMinutes(11)) shouldBe true
            session.isBeforeCheckIn(start.minusMinutes(10)) shouldBe false
            session.isBeforeCheckIn(start.plusMinutes(30)) shouldBe false
        }

        "changeCardinal은 1 미만 기수를 거부한다" {
            val session = SessionTestFixture.createSession()

            shouldThrow<IllegalArgumentException> { session.changeCardinal(0) }
            session.changeCardinal(3)
            session.cardinal shouldBe 3
        }

        "isAttendanceInProgress는 마감 전이면서 체크인 허용 시간 안일 때만 true다" {
            val start = LocalDateTime.of(2026, 3, 1, 10, 0)
            val open = SessionTestFixture.createSession(start = start, end = start.plusHours(2))
            val closed =
                SessionTestFixture.createSession(
                    start = start,
                    end = start.plusHours(2),
                    status = com.weeth.domain.session.domain.enums.SessionStatus.CLOSED,
                )

            open.isAttendanceInProgress(start) shouldBe true
            open.isAttendanceInProgress(start.minusMinutes(11)) shouldBe false
            closed.isAttendanceInProgress(start) shouldBe false
        }

        "SessionGroup.extendEndDateToInclude는 종료일보다 늦은 날짜일 때만 종료일을 늘린다" {
            val group =
                SessionTestFixture.createSessionGroup(recurrenceEndDate = java.time.LocalDate.of(2026, 6, 30))

            group.extendEndDateToInclude(java.time.LocalDate.of(2026, 5, 1))
            group.recurrenceEndDate shouldBe java.time.LocalDate.of(2026, 6, 30)
            group.extendEndDateToInclude(java.time.LocalDate.of(2026, 7, 7))
            group.recurrenceEndDate shouldBe java.time.LocalDate.of(2026, 7, 7)
        }

        "SessionGroup.endAt은 기존 종료일보다 늦은 날짜도 받는다 (개별 이동된 기존 데이터 대응)" {
            val group =
                SessionTestFixture.createSessionGroup(recurrenceEndDate = java.time.LocalDate.of(2026, 6, 30))

            group.endAt(java.time.LocalDate.of(2026, 7, 14))
            group.recurrenceEndDate shouldBe java.time.LocalDate.of(2026, 7, 14)
        }
    })
