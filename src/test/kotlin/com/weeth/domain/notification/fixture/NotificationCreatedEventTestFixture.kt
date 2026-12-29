package com.weeth.domain.notification.fixture

import com.weeth.domain.notification.application.event.NotificationCreatedEvent
import com.weeth.domain.notification.domain.enums.NotificationReferenceType
import com.weeth.domain.notification.domain.enums.NotificationType
import com.weeth.domain.notification.domain.vo.NotificationContent
import com.weeth.domain.notification.domain.vo.RenderedNotification

object NotificationCreatedEventTestFixture {
    fun createNotice(
        postId: Long = 100L,
        targetUserIds: List<Long> = listOf(2L),
    ) = NotificationCreatedEvent(
        content =
            NotificationContent.create(
                type = NotificationType.NOTICE_CREATED,
                title = "새 공지가 등록되었습니다",
                body = "공지",
                targetPath = "/clubs/10/boards/10/posts/$postId",
                clubId = 62L,
                referenceType = NotificationReferenceType.POST,
                referenceId = postId,
                data = mapOf("referenceType" to "POST"),
            ),
        targetUserIds = targetUserIds,
        pushMessage = RenderedNotification("생성 당시 푸시 제목", "생성 당시 푸시 본문", 1),
        eventId = "NOTICE_CREATED:62:$postId",
    )

    fun createWarning() =
        NotificationCreatedEvent(
            content =
                NotificationContent.create(
                    type = NotificationType.WARNING_ASSIGNED,
                    title = "경고 알림",
                    body = "경고가 부여되었습니다",
                    targetPath = "/clubs/10/penalties",
                    clubId = 62L,
                    referenceType = NotificationReferenceType.PENALTY,
                    referenceId = 100L,
                    data = mapOf("referenceType" to "PENALTY"),
                ),
            targetUserIds = listOf(2L),
            pushMessage = RenderedNotification("경고 알림", "경고가 부여되었습니다", 1),
            eventId = "WARNING_ASSIGNED:62:100",
        )
}
