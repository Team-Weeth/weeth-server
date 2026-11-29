package com.weeth.domain.schedule.application.dto.response

import io.swagger.v3.oas.annotations.media.Schema

data class AdminMonthlyScheduleResponse(
    @field:Schema(description = "기간 내 일반 일정(EVENT) 수", example = "3")
    val eventCount: Int,
    @field:Schema(
        description = "기간 내 정기모임 수 (반복 그룹 단위). 같은 반복 그룹의 회차는 1개로, 반복 없는 단발 정기모임은 각각 1개로 센다",
        example = "2",
    )
    val sessionGroupCount: Int,
    @field:Schema(description = "일반 일정과 정기모임 통합 목록 (시작 시각 오름차순)")
    val schedules: List<ScheduleResponse>,
)
