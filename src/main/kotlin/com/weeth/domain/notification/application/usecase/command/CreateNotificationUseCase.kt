package com.weeth.domain.notification.application.usecase.command

import com.weeth.domain.notification.application.event.NotificationCreatedEvent
import com.weeth.domain.notification.application.event.NotificationsCreatedEvent
import com.weeth.domain.notification.domain.entity.NotificationEvent
import com.weeth.domain.notification.domain.entity.NotificationFailure
import com.weeth.domain.notification.domain.entity.UserNotification
import com.weeth.domain.notification.domain.enums.NotificationChannel
import com.weeth.domain.notification.domain.enums.NotificationType
import com.weeth.domain.notification.domain.port.UserNotificationBulkWriter
import com.weeth.domain.notification.domain.repository.NotificationEventRepository
import com.weeth.domain.notification.domain.repository.NotificationFailureRepository
import com.weeth.domain.notification.domain.service.NotificationRecipientPolicy
import com.weeth.domain.notification.domain.service.NotificationTemplateRenderer
import com.weeth.domain.notification.domain.vo.NotificationContent
import com.weeth.domain.notification.domain.vo.NotificationCreation
import com.weeth.domain.notification.domain.vo.NotificationRenderingResult
import com.weeth.domain.notification.domain.vo.NotificationRequest
import com.weeth.domain.notification.domain.vo.RenderedNotification
import com.weeth.domain.user.domain.entity.User
import com.weeth.domain.user.domain.repository.UserReader
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class CreateNotificationUseCase(
    private val userReader: UserReader,
    private val userNotificationBulkWriter: UserNotificationBulkWriter,
    private val eventPublisher: ApplicationEventPublisher,
    private val recipientPolicy: NotificationRecipientPolicy,
    private val templateRenderer: NotificationTemplateRenderer,
    private val failureRepository: NotificationFailureRepository,
    private val enqueueDeliveryUseCase: EnqueueNotificationDeliveryUseCase,
    private val eventRepository: NotificationEventRepository,
    @Value("\${notification.dispatch.enabled:false}") private val durableEnabled: Boolean = false,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Transactional
    fun execute(
        request: NotificationRequest,
        targetUserIds: List<Long>,
    ) {
        create(listOf(NotificationCreation(request, targetUserIds)), batchPush = false)
    }

    @Transactional
    fun executeBatch(notifications: List<NotificationCreation>) {
        create(notifications, batchPush = true)
    }

    private fun create(
        notifications: List<NotificationCreation>,
        batchPush: Boolean,
    ) {
        val claimed = claim(notifications)
        val eligibleByGroup =
            claimed.groupBy { it.request.clubId to it.request.type.category }.mapValues { (group, creations) ->
                val candidates = creations.flatMap { it.targetUserIds }.distinct()
                if (candidates.isEmpty()) {
                    emptySet()
                } else {
                    recipientPolicy
                        .filterEligibleUserIds(
                            group.first,
                            group.second,
                            candidates,
                        ).toSet()
                }
            }
        val eligibleIds = eligibleByGroup.values.flatMap { it }.distinct()
        if (eligibleIds.isEmpty()) return
        val users = userReader.findAllByIds(eligibleIds).associateBy { it.id }
        val prepared =
            claimed.mapNotNull { creation ->
                val request = creation.request
                val eligible = eligibleByGroup.getValue(request.clubId to request.type.category)
                val recipients =
                    creation.targetUserIds
                        .distinct()
                        .filter { it in eligible }
                        .mapNotNull(users::get)
                if (recipients.isEmpty()) null else prepare(request, recipients)
            }
        if (prepared.isEmpty()) return
        userNotificationBulkWriter.saveAll(prepared.flatMap { it.notifications })
        val events = prepared.map { it.event }
        when {
            durableEnabled -> enqueueDeliveryUseCase.executeBatch(events)
            batchPush -> eventPublisher.publishEvent(NotificationsCreatedEvent(events))
            else -> events.forEach(eventPublisher::publishEvent)
        }
    }

    private fun claim(notifications: List<NotificationCreation>): List<NotificationCreation> {
        // 여러 목록이 겹쳐도 중복 선점 행의 잠금 순서를 일정하게 유지한다.
        val claimedEventIds =
            notifications
                .filter { requiresDeduplication(it.request) }
                .map { NotificationEvent.create(it.request.eventId, it.request.clubId) }
                .distinctBy { it.eventId }
                .sortedBy { it.eventId }
                .filter { eventRepository.claimIfAbsent(it.eventId, it.clubId) == 1 }
                .mapTo(mutableSetOf()) { it.eventId }
        return notifications.filter { !requiresDeduplication(it.request) || claimedEventIds.remove(it.request.eventId) }
    }

    private fun prepare(
        request: NotificationRequest,
        users: List<User>,
    ): PreparedNotification? {
        val messages = mutableMapOf<NotificationChannel, RenderedNotification>()
        for (channel in NotificationChannel.entries) {
            when (val result = templateRenderer.render(request.type, channel, request.variables)) {
                is NotificationRenderingResult.Success -> {
                    messages[channel] = result.message
                }

                is NotificationRenderingResult.Failure -> {
                    failureRepository.save(NotificationFailure.create(request, channel, result))
                    log.warn(
                        "알림 템플릿 렌더링 실패. eventId={}, type={}, channel={}, version={}, reason={}, missingVariables={}",
                        request.eventId,
                        request.type,
                        channel,
                        result.templateVersion,
                        result.reason,
                        result.missingVariables,
                    )
                    return null
                }
            }
        }
        val app = messages.getValue(NotificationChannel.IN_APP)
        val content =
            NotificationContent.create(
                type = request.type,
                title = app.title,
                body = app.body,
                targetPath = request.targetPath,
                clubId = request.clubId,
                referenceType = request.referenceType,
                referenceId = request.referenceId,
                data = request.data.toMap(),
                templateVersion = app.templateVersion,
                eventId = request.eventId.takeIf { requiresDeduplication(request) },
                sourceSessionIds = request.sourceSessionIds,
                expiresAt = request.expiresAt,
            )
        val notifications =
            users.map { user ->
                UserNotification.create(
                    user = user,
                    type = content.type,
                    title = content.title,
                    body = content.body,
                    targetPath = content.targetPath,
                    clubId = content.clubId,
                    referenceType = content.referenceType,
                    referenceId = content.referenceId,
                    templateVersion = app.templateVersion,
                    eventId = content.eventId,
                )
            }
        val event =
            NotificationCreatedEvent(
                content = content,
                targetUserIds = users.map { it.id },
                pushMessage = messages.getValue(NotificationChannel.PUSH),
                eventId = request.eventId,
            )
        return PreparedNotification(notifications, event)
    }

    private fun requiresDeduplication(request: NotificationRequest): Boolean =
        durableEnabled ||
            request.type in setOf(NotificationType.DUES_OBLIGATION_CREATED, NotificationType.WARNING_ASSIGNED)

    private data class PreparedNotification(
        val notifications: List<UserNotification>,
        val event: NotificationCreatedEvent,
    )
}
