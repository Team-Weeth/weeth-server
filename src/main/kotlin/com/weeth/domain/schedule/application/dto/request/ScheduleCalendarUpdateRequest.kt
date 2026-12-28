package com.weeth.domain.schedule.application.dto.request

import com.weeth.domain.schedule.domain.enums.CalendarColor
import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size

data class ScheduleCalendarUpdateRequest(
    @field:Schema(description = "캘린더 이름 (null=변경 안 함)", example = "홍보·SNS부", nullable = true)
    @field:Size(max = 20)
    @field:Pattern(regexp = ".*\\S.*", message = "캘린더 이름은 공백만으로 이루어질 수 없습니다")
    val name: String? = null,
    @field:Schema(description = "캘린더 색 (null=변경 안 함)", example = "ORANGE", nullable = true)
    val color: CalendarColor? = null,
)
