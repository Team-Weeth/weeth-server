package com.weeth.domain.schedule.presentation

import com.weeth.domain.schedule.application.dto.response.ScheduleCalendarResponse
import com.weeth.domain.schedule.application.usecase.query.GetScheduleCalendarQueryService
import com.weeth.global.auth.annotation.CurrentUser
import com.weeth.global.common.response.CommonResponse
import com.weeth.global.common.web.TsidParam
import com.weeth.global.common.web.TsidPathVariable
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@Tag(name = "SCHEDULE CALENDAR", description = "캘린더 목록 API")
@RestController
@RequestMapping("/api/v4/clubs/{clubId}/calendars")
class ScheduleCalendarController(
    private val getScheduleCalendarQueryService: GetScheduleCalendarQueryService,
) {
    @GetMapping
    @Operation(summary = "캘린더 목록 조회", description = "캘린더 → 세션 → 커스텀(만든 순서) 순으로 돌려줍니다.")
    fun findAll(
        @TsidParam
        @TsidPathVariable clubId: Long,
        @Parameter(hidden = true) @CurrentUser userId: Long,
    ): CommonResponse<List<ScheduleCalendarResponse>> =
        CommonResponse.success(
            ScheduleResponseCode.CALENDAR_FIND_ALL_SUCCESS,
            getScheduleCalendarQueryService.findAll(clubId, userId),
        )
}
