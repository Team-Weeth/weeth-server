package com.weeth.domain.session.application.dto.request

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.Positive
import jakarta.validation.constraints.Size
import java.time.LocalDate
import java.time.LocalDateTime

data class SessionUpdateRequest(
    @field:Schema(description = "세션 제목 (null=변경 안 함)", example = "1차 정기모임")
    val title: String?,
    @field:Schema(description = "세션 내용 (null=변경 안 함)", example = "OT 및 자기소개")
    @field:Size(max = 1000)
    val content: String?,
    @field:Schema(description = "모임 장소 (null=변경 안 함)", example = "공학관 401호")
    val location: String?,
    @field:Schema(description = "시작 시간 (null=변경 안 함)", example = "2026-03-27T10:00:00")
    val start: LocalDateTime?,
    @field:Schema(description = "종료 시간 (null=변경 안 함)", example = "2026-03-27T22:00:00")
    val end: LocalDateTime?,
    @field:Schema(
        description = "기수 (null=변경 안 함). 반복 정기모임은 scope와 무관하게 그룹 전체에 적용되며, 출석이 처리된 회차가 있으면 변경할 수 없습니다",
        example = "4",
        nullable = true,
    )
    @field:Positive
    val cardinal: Int? = null,
    @field:Schema(
        description =
            "반복 설정 (null=변경 안 함, NONE=반복 해제). 변경 시 반복 정기모임은 scope=THIS_AND_FUTURE만 허용되며 이 세션 이후 회차를 다시 만듭니다. " +
                "출석이 처리된 정기모임은 반복 해제·유형 변경·단일→반복 전환 불가(종료일 변경은 가능). 이전 회차가 있으면 유형 변경 불가",
        example = "WEEKLY",
        nullable = true,
    )
    val recurrenceType: SessionRecurrenceOption? = null,
    @field:Schema(
        description = "반복 종료일 (null=변경 안 함). 반복 설정 시 시작일 기준 최대 1년. 반복이 아닌 정기모임은 recurrenceType과 함께 보내야 합니다",
        example = "2026-06-30",
        nullable = true,
    )
    val recurrenceEndDate: LocalDate? = null,
)
