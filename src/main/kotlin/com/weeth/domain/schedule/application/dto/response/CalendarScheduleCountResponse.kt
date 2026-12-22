package com.weeth.domain.schedule.application.dto.response

import io.swagger.v3.oas.annotations.media.Schema

data class CalendarScheduleCountResponse(
    @field:Schema(description = "캘린더에 남아 있는 일정 수", example = "12")
    val scheduleCount: Long,
)
