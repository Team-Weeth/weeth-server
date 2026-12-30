package com.weeth.domain.minigame.application.dto.request

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.NotBlank

data class CreateWaxGroupRequest(
    @field:Schema(description = "그룹 이름 (2~20자 한글·영문·숫자·띄어쓰기)", example = "컴공 24학번")
    // 누락되면 역직렬화 예외 대신 검증 오류(400)로 답하도록 nullable로 받는다.
    @field:NotBlank
    val name: String?,
)
