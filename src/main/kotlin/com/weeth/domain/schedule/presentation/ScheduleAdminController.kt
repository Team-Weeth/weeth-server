package com.weeth.domain.schedule.presentation

import com.weeth.domain.schedule.application.dto.response.AdminMonthlyScheduleResponse
import com.weeth.domain.schedule.application.dto.response.AdminScheduleDetailResponse
import com.weeth.domain.schedule.application.exception.EventErrorCode
import com.weeth.domain.schedule.application.usecase.query.GetScheduleQueryService
import com.weeth.domain.schedule.domain.enums.Type
import com.weeth.domain.session.application.exception.SessionErrorCode
import com.weeth.global.auth.annotation.CurrentUser
import com.weeth.global.common.exception.ApiErrorCodeExample
import com.weeth.global.common.response.CommonResponse
import com.weeth.global.common.web.TsidParam
import com.weeth.global.common.web.TsidPathVariable
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.format.annotation.DateTimeFormat
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.time.LocalDateTime

@Tag(name = "SCHEDULE ADMIN", description = "[ADMIN] 캘린더 어드민 조회 API")
@RestController
@RequestMapping("/api/v4/admin/clubs/{clubId}/schedules")
@ApiErrorCodeExample(EventErrorCode::class, SessionErrorCode::class)
class ScheduleAdminController(
    private val getScheduleQueryService: GetScheduleQueryService,
) {
    @GetMapping
    @Operation(summary = "어드민 기간별 통합 일정 조회 (일반 일정 + 정기모임, 타입별 개수 포함)")
    fun findMonthly(
        @TsidParam
        @TsidPathVariable clubId: Long,
        @Parameter(hidden = true) @CurrentUser userId: Long,
        @Parameter(description = "기수 (생략 시 전 기수)")
        @RequestParam(required = false)
        cardinal: Int?,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) start: LocalDateTime,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) end: LocalDateTime,
    ): CommonResponse<AdminMonthlyScheduleResponse> =
        CommonResponse.success(
            ScheduleResponseCode.ADMIN_SCHEDULE_MONTHLY_FIND_SUCCESS,
            getScheduleQueryService.findMonthlyByAdmin(clubId, userId, cardinal, start, end),
        )

    @GetMapping("/{id}")
    @Operation(summary = "어드민 일정 상세 조회 (출석 코드·참석자 포함)")
    fun findDetail(
        @TsidParam
        @TsidPathVariable clubId: Long,
        @Parameter(hidden = true) @CurrentUser userId: Long,
        @PathVariable id: Long,
        @RequestParam type: Type,
    ): CommonResponse<AdminScheduleDetailResponse> =
        CommonResponse.success(
            ScheduleResponseCode.ADMIN_SCHEDULE_DETAIL_FIND_SUCCESS,
            getScheduleQueryService.findDetailByAdmin(clubId, userId, id, type),
        )
}
