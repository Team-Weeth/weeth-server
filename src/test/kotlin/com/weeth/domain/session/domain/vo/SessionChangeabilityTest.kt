package com.weeth.domain.session.domain.vo

import com.weeth.domain.session.fixture.SessionTestFixture
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.time.LocalDateTime

class SessionChangeabilityTest :
    StringSpec({
        val first =
            SessionTestFixture.createSession(
                id = 1L,
                start = LocalDateTime.of(2027, 1, 4, 10, 0),
                end = LocalDateTime.of(2027, 1, 4, 12, 0),
            )
        val second =
            SessionTestFixture.createSession(
                id = 2L,
                start = LocalDateTime.of(2027, 1, 11, 10, 0),
                end = LocalDateTime.of(2027, 1, 11, 12, 0),
            )

        "처리된 출석과 이전 회차가 없으면 모두 변경할 수 있다" {
            val result = SessionChangeability.of(first, listOf(first, second), hasProcessedAttendance = false)

            result.cardinalChangeable shouldBe true
            result.recurrenceChangeable shouldBe true
            result.recurrenceTypeChangeable shouldBe true
        }

        "처리된 출석이 있으면 기수·반복 여부·반복 유형을 모두 바꿀 수 없다" {
            val result = SessionChangeability.of(first, listOf(first, second), hasProcessedAttendance = true)

            result.cardinalChangeable shouldBe false
            result.recurrenceChangeable shouldBe false
            result.recurrenceTypeChangeable shouldBe false
        }

        "이전 회차가 있으면 반복 유형만 바꿀 수 없다" {
            val result = SessionChangeability.of(second, listOf(first, second), hasProcessedAttendance = false)

            result.hasPreviousSession shouldBe true
            result.cardinalChangeable shouldBe true
            result.recurrenceChangeable shouldBe true
            result.recurrenceTypeChangeable shouldBe false
        }
    })
