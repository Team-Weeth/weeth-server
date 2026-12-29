package com.weeth.domain.notification.domain.vo

/** 사용자별 문구·참조를 유지하면서 수신자 조회와 저장을 일괄 처리하는 생성 명세. */
data class NotificationCreation(
    val request: NotificationRequest,
    val targetUserIds: List<Long>,
)
