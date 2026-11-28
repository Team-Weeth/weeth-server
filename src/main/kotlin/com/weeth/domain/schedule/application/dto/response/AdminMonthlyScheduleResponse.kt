package com.weeth.domain.schedule.application.dto.response

import io.swagger.v3.oas.annotations.media.Schema

data class AdminMonthlyScheduleResponse(
    @field:Schema(description = "기간 내 일반 일정(EVENT) 수", example = "3")
    val eventCount: Int,
    @field:Schema(description = "기간 내 정기모임(SESSION) 수", example = "4")
    val sessionCount: Int,
    @field:Schema(description = "일반 일정과 정기모임 통합 목록 (시작 시각 오름차순)")
    val schedules: List<ScheduleResponse>,
)
