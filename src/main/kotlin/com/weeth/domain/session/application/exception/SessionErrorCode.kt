package com.weeth.domain.session.application.exception

import com.weeth.global.common.exception.ErrorCodeInterface
import com.weeth.global.common.exception.ExplainError
import org.springframework.http.HttpStatus

enum class SessionErrorCode(
    override val code: Int,
    override val status: HttpStatus,
    override val message: String,
) : ErrorCodeInterface {
    @ExplainError("요청한 정기모임 ID에 해당하는 정기모임이 존재하지 않을 때 발생합니다.")
    SESSION_NOT_FOUND(20300, HttpStatus.NOT_FOUND, "존재하지 않는 정기모임입니다."),

    @ExplainError("출석 요청 시각이 정기모임 시작 10분 전 ~ 종료 10분 후 범위를 벗어날 때 발생합니다.")
    SESSION_NOT_IN_PROGRESS(20301, HttpStatus.BAD_REQUEST, "출석 가능한 시간이 아닙니다."),

    @ExplainError("반복 설정 시 반복 종료일이 필수인데 제공되지 않았을 때 발생합니다.")
    RECURRENCE_END_DATE_REQUIRED(20302, HttpStatus.BAD_REQUEST, "반복 종료일은 필수입니다."),

    @ExplainError("반복 종료일이 세션 시작일 이전이거나 같을 때 발생합니다.")
    RECURRENCE_END_DATE_BEFORE_START(20303, HttpStatus.BAD_REQUEST, "반복 종료일은 시작일 이후여야 합니다."),

    @ExplainError("요청한 세션 그룹 ID에 해당하는 세션 그룹이 존재하지 않을 때 발생합니다.")
    SESSION_GROUP_NOT_FOUND(20304, HttpStatus.NOT_FOUND, "존재하지 않는 세션 그룹입니다."),

    @ExplainError(
        "THIS_AND_FUTURE 수정 범위에 이미 진행된(CLOSED) 세션이 포함될 때 발생합니다. 반복 설정 변경으로 삭제·재생성될 회차에 포함된 경우도 해당합니다. force=true로 재요청하면 포함하여 수정합니다.",
    )
    CLOSED_SESSION_INCLUDED_IN_UPDATE(
        20305,
        HttpStatus.CONFLICT,
        "이미 진행된 세션이 수정 범위에 포함되어 있습니다. 계속하려면 force=true로 요청하세요.",
    ),

    @ExplainError("THIS_AND_FUTURE 삭제 범위에 이미 진행된(CLOSED) 세션이 포함될 때 발생합니다. force=true로 재요청하면 포함하여 삭제합니다.")
    CLOSED_SESSION_INCLUDED_IN_DELETE(
        20306,
        HttpStatus.CONFLICT,
        "이미 진행된 세션이 삭제 범위에 포함되어 있습니다. 계속하려면 force=true로 요청하세요.",
    ),

    @ExplainError("반복 종료일이 시작일 기준 1년을 초과할 때 발생합니다.")
    RECURRENCE_END_DATE_EXCEEDS_MAX(20307, HttpStatus.BAD_REQUEST, "반복 종료일은 시작일 기준 최대 1년까지 설정할 수 있습니다."),

    @ExplainError(
        "종료 시간이 시작 시간보다 앞설 때 발생합니다. 정기모임 수정에서 start만 변경할 경우 end도 함께 전달해야 합니다. 어드민 일정·정기모임 목록 조회에서 조회 기간 start가 end보다 늦을 때도 발생합니다.",
    )
    END_BEFORE_START(20308, HttpStatus.BAD_REQUEST, "종료 시간은 시작 시간 이후여야 합니다."),

    @ExplainError("정기모임 목록 조회에서 start와 end 중 하나만 전달했을 때 발생합니다.")
    SESSION_PERIOD_INCOMPLETE(20309, HttpStatus.BAD_REQUEST, "조회 기간은 start와 end를 함께 전달해야 합니다."),

    @ExplainError(
        "삭제 대상에 출석이 진행 중인(마감 전이면서 시작 10분 전 ~ 종료 10분 후) 정기모임이 포함될 때 발생합니다. 정기모임 수정에서 반복 설정을 바꿔 이후 회차를 다시 만들 때도 같은 기준으로 발생합니다. 이미 마감된 정기모임은 해당하지 않으며, force=true로도 삭제할 수 없습니다.",
    )
    IN_PROGRESS_SESSION_DELETE(20310, HttpStatus.CONFLICT, "출석이 진행 중인 정기모임은 삭제할 수 없습니다."),

    @ExplainError("기수를 변경하려는 정기모임(반복이면 그룹 전체)에 출석·결석이 처리된 회차가 있을 때 발생합니다. force=true로도 변경할 수 없습니다.")
    CARDINAL_CHANGE_NOT_ALLOWED(20311, HttpStatus.CONFLICT, "출석이 처리된 정기모임이 있어 기수를 변경할 수 없습니다."),

    @ExplainError("반복 정기모임의 반복 설정(recurrenceType, recurrenceEndDate)을 scope=THIS_ONLY로 변경하려 할 때 발생합니다.")
    RECURRENCE_CHANGE_SCOPE_INVALID(
        20312,
        HttpStatus.BAD_REQUEST,
        "반복 설정은 '이 세션 및 이후' 범위로만 변경할 수 있습니다.",
    ),

    @ExplainError("반복이 아닌 정기모임을 수정하면서 recurrenceType 없이 recurrenceEndDate만 보냈을 때 발생합니다.")
    RECURRENCE_TYPE_REQUIRED(20313, HttpStatus.BAD_REQUEST, "반복 종료일을 설정하려면 반복 유형도 함께 보내야 합니다."),

    @ExplainError(
        "출석(ATTEND/ABSENT)이 처리된 회차가 있는 반복 정기모임의 반복을 해제(NONE)하거나 반복 유형을 바꾸려 할 때, 또는 출석이 처리된 단일 정기모임을 반복으로 바꾸려 할 때 발생합니다. 종료일 변경은 허용됩니다.",
    )
    RECURRENCE_CHANGE_NOT_ALLOWED(
        20314,
        HttpStatus.CONFLICT,
        "출석이 처리된 정기모임은 반복 여부·유형을 변경할 수 없습니다.",
    ),

    @ExplainError("이전 회차가 있는 반복 정기모임의 반복 유형을 바꾸려 할 때 발생합니다. 첫 회차에서만 유형을 바꿀 수 있습니다.")
    RECURRENCE_TYPE_CHANGE_NOT_ALLOWED(
        20315,
        HttpStatus.CONFLICT,
        "이전 회차가 있는 반복 정기모임은 반복 유형을 변경할 수 없습니다.",
    ),
}
