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
    })
