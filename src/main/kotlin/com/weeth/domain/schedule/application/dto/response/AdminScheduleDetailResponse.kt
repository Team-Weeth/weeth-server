package com.weeth.domain.schedule.application.dto.response

import com.weeth.domain.schedule.domain.enums.Type
import com.weeth.domain.session.domain.enums.RecurrenceType
import io.swagger.v3.oas.annotations.media.Schema
import java.time.LocalDate
import java.time.LocalDateTime

data class AdminScheduleDetailResponse(
    @field:Schema(description = "일정 ID", example = "1")
    val id: Long,
    @field:Schema(description = "일정 유형", example = "SESSION")
    val type: Type,
    @field:Schema(description = "제목", example = "1주차 정기모임")
    val title: String,
    @field:Schema(description = "설명")
    val description: String?,
    @field:Schema(description = "장소", example = "가천대 체육관")
    val location: String?,
    @field:Schema(description = "기수", example = "4")
    val cardinal: Int,
    @field:Schema(description = "시작 시간")
    val start: LocalDateTime,
    @field:Schema(description = "종료 시간")
    val end: LocalDateTime,
    @field:Schema(description = "생성자 이름", example = "홍길동")
    val creatorName: String?,
    @field:Schema(description = "출석 코드 (SESSION만, EVENT는 null)", example = "1234")
    val code: Int? = null,
    @field:Schema(
        description = "참석자 수 (SESSION만, EVENT는 null). 출석 체크 시작(시작 10분 전) 전에는 참석 예정자(PENDING), 이후에는 출석(ATTEND) 인원",
    )
    val totalAttendees: Int? = null,
    @field:Schema(
        description = "참석자 목록 (SESSION만, EVENT는 null). 출석 체크 시작 전에는 참석 예정자(PENDING), 이후에는 출석(ATTEND) 인원이며 결석은 제외",
    )
    val attendees: List<AttendeeResponse>? = null,
    @field:Schema(description = "반복 그룹 ID (반복 SESSION만, 단발 SESSION·EVENT는 null)", example = "3", nullable = true)
    val sessionGroupId: Long? = null,
    @field:Schema(description = "반복 유형 (반복 SESSION만, 단발 SESSION·EVENT는 null)", example = "WEEKLY", nullable = true)
    val recurrenceType: RecurrenceType? = null,
    @field:Schema(description = "반복 종료일 (반복 SESSION만, 단발 SESSION·EVENT는 null)", example = "2026-06-30", nullable = true)
    val recurrenceEndDate: LocalDate? = null,
)
