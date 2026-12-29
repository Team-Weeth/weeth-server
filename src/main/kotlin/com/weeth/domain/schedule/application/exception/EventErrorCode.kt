package com.weeth.domain.schedule.application.exception

import com.weeth.global.common.exception.ErrorCodeInterface
import com.weeth.global.common.exception.ExplainError
import org.springframework.http.HttpStatus

enum class EventErrorCode(
    override val code: Int,
    override val status: HttpStatus,
    override val message: String,
) : ErrorCodeInterface {
    @ExplainError("요청한 일정 ID에 해당하는 일정이 존재하지 않거나 동아리에 속하지 않은 경우에 발생합니다.")
    EVENT_NOT_FOUND(20800, HttpStatus.NOT_FOUND, "존재하지 않는 일정입니다."),

    @ExplainError("요청한 캘린더 ID에 해당하는 캘린더가 없거나 다른 동아리의 캘린더인 경우에 발생합니다.")
    CALENDAR_NOT_FOUND(20801, HttpStatus.NOT_FOUND, "존재하지 않는 캘린더입니다."),

    @ExplainError("기본 캘린더(캘린더·세션)를 수정하거나 삭제하려는 경우에 발생합니다.")
    SYSTEM_CALENDAR_NOT_EDITABLE(20802, HttpStatus.BAD_REQUEST, "기본 캘린더는 수정하거나 삭제할 수 없습니다."),

    @ExplainError("일반 일정을 세션 캘린더에 넣으려는 경우에 발생합니다. 세션은 세션 생성 API로 만듭니다.")
    SESSION_CALENDAR_NOT_ASSIGNABLE(20803, HttpStatus.BAD_REQUEST, "세션 캘린더에는 일반 일정을 넣을 수 없습니다."),

    @ExplainError("같은 동아리에 같은 이름의 캘린더가 이미 있는 경우에 발생합니다.")
    CALENDAR_NAME_DUPLICATED(20804, HttpStatus.CONFLICT, "이미 같은 이름의 캘린더가 있습니다."),

    @ExplainError("같은 동아리의 다른 캘린더가 이미 그 색을 쓰고 있는 경우에 발생합니다.")
    CALENDAR_COLOR_DUPLICATED(20805, HttpStatus.CONFLICT, "다른 캘린더가 이미 사용 중인 색입니다."),

    @ExplainError("커스텀 캘린더가 이미 최대 개수(6개)만큼 있는데 새로 만들려는 경우에 발생합니다.")
    CALENDAR_LIMIT_EXCEEDED(20806, HttpStatus.BAD_REQUEST, "캘린더는 최대 6개까지 추가할 수 있습니다."),

    @ExplainError("일정이 남아 있는 캘린더를 deleteSchedules 없이 삭제하려는 경우에 발생합니다. data.scheduleCount에 남은 일정 수가 담깁니다.")
    CALENDAR_HAS_SCHEDULES(20807, HttpStatus.CONFLICT, "일정이 남아 있는 캘린더입니다."),

    @ExplainError("커스텀 캘린더에 기본 캘린더 전용 색(SECONDARY, PRIMARY)을 지정하려는 경우에 발생합니다.")
    CALENDAR_COLOR_NOT_SELECTABLE(20808, HttpStatus.BAD_REQUEST, "커스텀 캘린더에서 쓸 수 없는 색입니다."),
}
