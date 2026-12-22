package com.weeth.domain.schedule.application.dto.response

import com.weeth.domain.schedule.domain.enums.Type
import com.weeth.domain.session.domain.enums.SessionStatus
import io.swagger.v3.oas.annotations.media.Schema
import java.time.LocalDateTime

data class ScheduleResponse(
    @field:Schema(description = "일정 ID", example = "1")
    val id: Long,
    @field:Schema(description = "제목", example = "1차 정기모임")
    val title: String,
    @field:Schema(description = "시작 시간")
    val start: LocalDateTime,
    @field:Schema(description = "종료 시간")
    val end: LocalDateTime,
    @field:Schema(description = "일정 유형", example = "SESSION")
    val type: Type,
    @field:Schema(description = "일정이 속한 캘린더 ID", example = "115")
    val calendarId: Long,
    @field:Schema(description = "장소", example = "가천대 체육관")
    val location: String?,
    @field:Schema(description = "기수", example = "7")
    val cardinal: Int,
    @field:Schema(description = "정기모임 상태 (SESSION만, EVENT는 null)", example = "OPEN", nullable = true)
    val sessionStatus: SessionStatus? = null,
)
