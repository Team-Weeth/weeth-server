package com.weeth.domain.user.application.dto.request

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.NotBlank

data class SocialLoginRequest(
    @field:Schema(description = "OAuth2 인가 코드(auth code)", example = "SplxlOBeZQQYbYS6WxSbIA")
    @field:NotBlank
    val authCode: String,
    @field:Schema(
        description = "요청 출처 (web: 웹 브라우저, app: 네이티브 앱). 미전송 시 web으로 간주",
        example = "web",
        nullable = true,
    )
    val platform: String? = null,
) {
    val isNativeApp: Boolean get() = platform?.lowercase() == "app"
}
