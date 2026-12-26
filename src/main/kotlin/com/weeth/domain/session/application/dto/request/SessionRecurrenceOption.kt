package com.weeth.domain.session.application.dto.request

import com.weeth.domain.session.domain.enums.RecurrenceType

/**
 * 정기모임 수정 요청의 반복 설정.
 * PATCH에서 null은 "변경 안 함"이므로 반복 해제를 표현할 NONE이 필요하다.
 * NONE은 요청에서만 쓰며, 저장되는 [RecurrenceType]에는 없다.
 */
enum class SessionRecurrenceOption {
    NONE,
    DAILY,
    WEEKLY,
    MONTHLY,
    ;

    fun toRecurrenceType(): RecurrenceType? =
        when (this) {
            NONE -> null
            DAILY -> RecurrenceType.DAILY
            WEEKLY -> RecurrenceType.WEEKLY
            MONTHLY -> RecurrenceType.MONTHLY
        }
}
