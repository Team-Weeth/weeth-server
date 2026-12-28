package com.weeth.domain.schedule.presentation

import com.weeth.global.common.response.ResponseCodeInterface
import org.springframework.http.HttpStatus

enum class ScheduleResponseCode(
    override val code: Int,
    override val status: HttpStatus,
    override val message: String,
) : ResponseCodeInterface {
    EVENT_SAVE_SUCCESS(10800, HttpStatus.OK, "일정이 성공적으로 생성되었습니다."),
    EVENT_UPDATE_SUCCESS(10801, HttpStatus.OK, "일정이 성공적으로 수정되었습니다."),
    EVENT_DELETE_SUCCESS(10802, HttpStatus.OK, "일정이 성공적으로 삭제되었습니다."),
    EVENT_FIND_SUCCESS(10803, HttpStatus.OK, "일정이 성공적으로 조회되었습니다."),
    SCHEDULE_MONTHLY_FIND_SUCCESS(10804, HttpStatus.OK, "월별 일정이 성공적으로 조회되었습니다."),
    SCHEDULE_YEARLY_FIND_SUCCESS(10805, HttpStatus.OK, "연도별 일정이 성공적으로 조회되었습니다."),
    SCHEDULE_DETAIL_FIND_SUCCESS(10806, HttpStatus.OK, "일정 상세가 성공적으로 조회되었습니다."),
    EVENT_FIND_ALL_SUCCESS(10807, HttpStatus.OK, "일정 목록이 성공적으로 조회되었습니다."),
    ADMIN_SCHEDULE_DETAIL_FIND_SUCCESS(10808, HttpStatus.OK, "어드민 일정 상세가 성공적으로 조회되었습니다."),
    ADMIN_SCHEDULE_MONTHLY_FIND_SUCCESS(10809, HttpStatus.OK, "어드민 기간별 통합 일정이 성공적으로 조회되었습니다."),
    CALENDAR_FIND_ALL_SUCCESS(10810, HttpStatus.OK, "캘린더 목록이 성공적으로 조회되었습니다."),
    CALENDAR_SAVE_SUCCESS(10811, HttpStatus.OK, "캘린더가 성공적으로 생성되었습니다."),
    CALENDAR_UPDATE_SUCCESS(10812, HttpStatus.OK, "캘린더가 성공적으로 수정되었습니다."),
    CALENDAR_DELETE_SUCCESS(10813, HttpStatus.OK, "캘린더가 성공적으로 삭제되었습니다."),
    ADMIN_CALENDAR_FIND_ALL_SUCCESS(10814, HttpStatus.OK, "어드민 캘린더 목록이 성공적으로 조회되었습니다."),
}
