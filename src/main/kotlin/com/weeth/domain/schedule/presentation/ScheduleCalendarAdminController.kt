package com.weeth.domain.schedule.presentation

import com.weeth.domain.schedule.application.dto.request.ScheduleCalendarCreateRequest
import com.weeth.domain.schedule.application.dto.request.ScheduleCalendarUpdateRequest
import com.weeth.domain.schedule.application.dto.response.ScheduleCalendarResponse
import com.weeth.domain.schedule.application.exception.EventErrorCode
import com.weeth.domain.schedule.application.usecase.command.ManageScheduleCalendarUseCase
import com.weeth.global.auth.annotation.CurrentUser
import com.weeth.global.common.exception.ApiErrorCodeExample
import com.weeth.global.common.response.CommonResponse
import com.weeth.global.common.web.TsidParam
import com.weeth.global.common.web.TsidPathVariable
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@Tag(name = "SCHEDULE CALENDAR ADMIN", description = "[ADMIN] 캘린더 관리 API")
@RestController
@RequestMapping("/api/v4/admin/clubs/{clubId}/calendars")
@ApiErrorCodeExample(EventErrorCode::class)
class ScheduleCalendarAdminController(
    private val manageScheduleCalendarUseCase: ManageScheduleCalendarUseCase,
) {
    @PostMapping
    @Operation(summary = "커스텀 캘린더 추가", description = "커스텀 캘린더는 동아리당 최대 6개이고, 이름·색은 동아리 안에서 겹칠 수 없습니다.")
    fun create(
        @TsidParam
        @TsidPathVariable clubId: Long,
        @Valid @RequestBody request: ScheduleCalendarCreateRequest,
        @Parameter(hidden = true) @CurrentUser userId: Long,
    ): CommonResponse<ScheduleCalendarResponse> =
        CommonResponse.success(
            ScheduleResponseCode.CALENDAR_SAVE_SUCCESS,
            manageScheduleCalendarUseCase.create(clubId, request, userId),
        )

    @PatchMapping("/{calendarId}")
    @Operation(summary = "커스텀 캘린더 수정", description = "보낸 필드(이름·색)만 바꿉니다. 기본 캘린더는 수정할 수 없습니다.")
    fun update(
        @TsidParam
        @TsidPathVariable clubId: Long,
        @PathVariable calendarId: Long,
        @Valid @RequestBody request: ScheduleCalendarUpdateRequest,
        @Parameter(hidden = true) @CurrentUser userId: Long,
    ): CommonResponse<ScheduleCalendarResponse> =
        CommonResponse.success(
            ScheduleResponseCode.CALENDAR_UPDATE_SUCCESS,
            manageScheduleCalendarUseCase.update(clubId, calendarId, request, userId),
        )

    @DeleteMapping("/{calendarId}")
    @Operation(
        summary = "커스텀 캘린더 삭제",
        description =
            "일정이 남아 있으면 409와 함께 data.scheduleCount를 돌려줍니다. " +
                "deleteSchedules=true로 보내면 그 캘린더의 일정까지 삭제하며 되돌릴 수 없습니다.",
    )
    fun delete(
        @TsidParam
        @TsidPathVariable clubId: Long,
        @PathVariable calendarId: Long,
        @RequestParam(defaultValue = "false") deleteSchedules: Boolean,
        @Parameter(hidden = true) @CurrentUser userId: Long,
    ): CommonResponse<Void?> {
        manageScheduleCalendarUseCase.delete(clubId, calendarId, deleteSchedules, userId)
        return CommonResponse.success(ScheduleResponseCode.CALENDAR_DELETE_SUCCESS)
    }
}
