package com.weeth.domain.account.application.event

/** 장부 등록 한 건에서 발생한 사용자별 납부 의무의 snapshot. */
data class DuesObligationsCreatedEvent(
    val obligations: List<DuesObligationCreatedEvent>,
)
