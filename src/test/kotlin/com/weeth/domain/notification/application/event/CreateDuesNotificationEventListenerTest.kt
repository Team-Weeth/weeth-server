package com.weeth.domain.notification.application.event

import com.weeth.domain.account.application.event.DuesObligationCreatedEvent
import com.weeth.domain.notification.application.usecase.command.CreateNotificationUseCase
import com.weeth.domain.notification.domain.enums.NotificationReferenceType
import com.weeth.domain.notification.domain.enums.NotificationType
import com.weeth.domain.notification.domain.vo.NotificationRequest
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify

class CreateDuesNotificationEventListenerTest :
    StringSpec({
        "단건 회비 의무를 대상 본인과 금액·장부 식별자가 있는 알림 요청으로 전달한다" {
            val createNotification = mockk<CreateNotificationUseCase>(relaxed = true)
            val request = slot<NotificationRequest>()

            CreateDuesNotificationEventListener(createNotification).handle(
                DuesObligationCreatedEvent(62L, 10L, 100L, 2L, "정기 회비", 30_000),
            )

            verify(exactly = 1) { createNotification.execute(capture(request), listOf(2L)) }
            with(request.captured) {
                eventId shouldBe "DUES_OBLIGATION_CREATED:10:100"
                type shouldBe NotificationType.DUES_OBLIGATION_CREATED
                variables shouldBe mapOf("accountName" to "정기 회비", "dueAmount" to "30,000")
                clubId shouldBe 62L
                referenceType shouldBe NotificationReferenceType.ACCOUNT_PAYMENT_TARGET
                referenceId shouldBe 100L
                targetPath shouldBe "/clubs/10/accounts"
                data shouldBe
                    mapOf(
                        "type" to "DUES_OBLIGATION_CREATED",
                        "referenceType" to "ACCOUNT_PAYMENT_TARGET",
                        "referenceId" to "100",
                        "accountId" to "10",
                        "clubId" to "10",
                        "targetPath" to "/clubs/10/accounts",
                    )
            }
        }
    })
