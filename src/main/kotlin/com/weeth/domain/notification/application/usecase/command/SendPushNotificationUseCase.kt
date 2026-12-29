package com.weeth.domain.notification.application.usecase.command

import com.weeth.domain.notification.application.event.NotificationCreatedEvent
import com.weeth.domain.notification.domain.port.PushNotificationSenderPort
import com.weeth.domain.notification.domain.repository.NotificationTokenReader
import com.weeth.domain.notification.domain.service.DuesNotificationPolicy
import com.weeth.domain.notification.domain.service.NotificationRecipientPolicy
import com.weeth.domain.notification.domain.service.WarningNotificationPolicy
import com.weeth.domain.notification.domain.vo.PushNotificationCommand
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

@Service
class SendPushNotificationUseCase(
    private val notificationTokenReader: NotificationTokenReader,
    private val pushNotificationSenderPort: PushNotificationSenderPort,
    private val manageNotificationTokenUseCase: ManageNotificationTokenUseCase,
    private val recipientPolicy: NotificationRecipientPolicy,
    private val duesPolicy: DuesNotificationPolicy,
    private val warningPolicy: WarningNotificationPolicy,
) {
    // 포화 시 AFTER_COMMIT 호출 스레드에서도 실행되므로 커밋된 트랜잭션 자원을 중단한다.
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    fun execute(event: NotificationCreatedEvent) {
        val candidates =
            recipientPolicy.filterEligibleUserIds(
                event.content.clubId,
                event.content.type.category,
                event.targetUserIds,
            )
        val duesEligibleIds =
            duesPolicy.filterEligibleUserIds(
                event.content.type,
                event.content.clubId,
                event.content.referenceId,
                candidates,
                event.content.data["accountId"]?.toLongOrNull(),
            )
        val eligibleUserIds =
            warningPolicy.filterEligibleUserIds(
                event.content.type,
                event.content.clubId,
                event.content.referenceId,
                duesEligibleIds,
            )
        if (eligibleUserIds.isEmpty()) return
        val targets = notificationTokenReader.findActiveTargetsByUserIds(eligibleUserIds)
        if (targets.isEmpty()) return

        val sendStartedAt = LocalDateTime.now()
        val result =
            pushNotificationSenderPort.sendMulticast(
                PushNotificationCommand(
                    title = event.pushMessage.title,
                    body = event.pushMessage.body,
                    targets = targets,
                    data = event.content.data,
                ),
            )
        manageNotificationTokenUseCase.deactivateInvalidTokens(result.invalidTokens, sendStartedAt)
    }
}
