package com.weeth.domain.notification.application.event

/** 개인별 알림 내용을 하나의 legacy 비동기 작업으로 전달한다. */
data class NotificationsCreatedEvent(
    val notifications: List<NotificationCreatedEvent>,
)
