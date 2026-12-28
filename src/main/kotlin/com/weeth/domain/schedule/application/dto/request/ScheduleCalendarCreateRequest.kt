package com.weeth.domain.schedule.application.dto.request

import com.weeth.domain.schedule.domain.enums.CalendarColor
import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size

data class ScheduleCalendarCreateRequest(
    @field:Schema(description = "캘린더 이름 (1~20자, 동아리 안에서 중복 불가)", example = "홍보부")
    @field:NotBlank
    @field:Size(max = 20)
    val name: String,
    @field:Schema(
        description = "캘린더 색 (커스텀 6색 CAUTION·PINK·PURPLE·GREEN·ORANGE·BROWN 중 다른 캘린더가 쓰지 않는 색)",
        example = "PINK",
    )
    val color: CalendarColor,
)
