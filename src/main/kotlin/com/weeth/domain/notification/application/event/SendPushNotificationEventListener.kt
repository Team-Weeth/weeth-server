package com.weeth.domain.notification.application.event

import com.weeth.domain.notification.application.usecase.command.SendPushNotificationUseCase
import org.slf4j.LoggerFactory
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.scheduling.annotation.Async
import org.springframework.stereotype.Component
import org.springframework.transaction.event.TransactionPhase
import org.springframework.transaction.event.TransactionalEventListener

@Component
@ConditionalOnProperty(
    prefix = "notification.dispatch",
    name = ["enabled"],
    havingValue = "false",
    matchIfMissing = true,
)
class SendPushNotificationEventListener(
    private val sendPushNotificationUseCase: SendPushNotificationUseCase,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun handle(event: NotificationCreatedEvent) {
        send(listOf(event))
    }

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    fun handle(event: NotificationsCreatedEvent) {
        send(event.notifications)
    }

    private fun send(events: List<NotificationCreatedEvent>) {
        events.forEach { event ->
            try {
                sendPushNotificationUseCase.execute(event)
            } catch (exception: Exception) {
                log.warn(
                    "알림 FCM 발송 실패. type={}, referenceType={}, referenceId={}",
                    event.content.type,
                    event.content.referenceType,
                    event.content.referenceId,
                    exception,
                )
            }
        }
    }
}
