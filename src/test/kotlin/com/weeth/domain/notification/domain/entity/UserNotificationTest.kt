package com.weeth.domain.notification.domain.entity

import com.weeth.domain.notification.fixture.UserNotificationTestFixture
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import java.time.LocalDateTime

class UserNotificationTest :
    StringSpec({

        "markRead는 읽음 상태와 최초 읽은 시각을 기록하고 재호출 시각으로 덮어쓰지 않는다" {
            val notification = UserNotificationTestFixture.createNotice()
            val firstReadAt = LocalDateTime.of(2026, 9, 21, 10, 0)
            val secondReadAt = LocalDateTime.of(2026, 9, 21, 10, 5)

            notification.isRead shouldBe false
            notification.readAt.shouldBeNull()

            notification.markRead(firstReadAt)
            notification.markRead(secondReadAt)

            notification.isRead shouldBe true
            notification.readAt shouldBe firstReadAt
        }

        "body가 최대 길이를 초과하면 말줄임표를 붙여 잘라낸다" {
            val notification = UserNotificationTestFixture.createNotice(body = "가".repeat(300))

            notification.body.length shouldBe 255
            notification.body.last() shouldBe '…'
        }
    })
