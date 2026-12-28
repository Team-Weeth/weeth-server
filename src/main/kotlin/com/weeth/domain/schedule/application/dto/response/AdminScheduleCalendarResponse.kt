package com.weeth.domain.schedule.application.dto.response

import com.weeth.domain.schedule.domain.enums.CalendarColor
import com.weeth.domain.schedule.domain.enums.CalendarType
import io.swagger.v3.oas.annotations.media.Schema

data class AdminScheduleCalendarResponse(
    @field:Schema(description = "캘린더 ID", example = "115")
    val id: Long,
    @field:Schema(description = "캘린더 이름", example = "홍보부")
    val name: String,
    @field:Schema(description = "캘린더 색", example = "PINK")
    val color: CalendarColor,
    @field:Schema(description = "캘린더 종류 (DEFAULT=기본, SESSION=세션, CUSTOM=운영진이 만든 캘린더)", example = "CUSTOM")
    val type: CalendarType,
    @field:Schema(
        description = "캘린더에 속한 일반 일정 수 (모든 기수 합계). 커스텀 캘린더만 값이 있고 기본·세션 캘린더는 null",
        example = "12",
        nullable = true,
    )
    val scheduleCount: Long? = null,
)
