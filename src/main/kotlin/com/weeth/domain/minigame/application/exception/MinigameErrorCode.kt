package com.weeth.domain.minigame.application.exception

import com.weeth.global.common.exception.ErrorCodeInterface
import com.weeth.global.common.exception.ExplainError
import org.springframework.http.HttpStatus

enum class MinigameErrorCode(
    override val code: Int,
    override val status: HttpStatus,
    override val message: String,
) : ErrorCodeInterface {
    @ExplainError("그룹 id의 형식이 틀리거나, 없는 그룹이거나, 만든 뒤 30일 동안 기록이 없거나 마지막 기록 뒤 1년이 지나 사라진 그룹일 때 발생합니다.")
    WAX_GROUP_NOT_FOUND(21600, HttpStatus.NOT_FOUND, "존재하지 않는 팀입니다."),

    @ExplainError("그룹 이름이 2~20자의 한글·영문·숫자·띄어쓰기가 아닐 때 발생합니다. 앞뒤 공백은 지우고 검사합니다.")
    INVALID_WAX_GROUP_NAME(21601, HttpStatus.BAD_REQUEST, "팀 이름은 2~20자의 한글·영문·숫자로 정해주세요."),

    @ExplainError("그룹을 만들 때 X-Wax-Token 헤더가 없거나 형식이 틀리면 발생합니다.")
    INVALID_WAX_TOKEN(21602, HttpStatus.BAD_REQUEST, "기기 정보를 확인할 수 없습니다."),

    @ExplainError("기기별 또는 서비스 전체의 하루 그룹 생성 한도를 넘었을 때 발생합니다.")
    WAX_GROUP_CREATION_LIMIT_EXCEEDED(21603, HttpStatus.TOO_MANY_REQUESTS, "오늘은 팀을 더 만들 수 없습니다. 내일 다시 시도해주세요."),
}
