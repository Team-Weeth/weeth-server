package com.weeth.global.config.properties

import jakarta.validation.constraints.NotBlank
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.validation.annotation.Validated

@Validated
@ConfigurationProperties(prefix = "auth.providers")
data class OAuthProperties(
    val kakao: KakaoProperties,
    val apple: AppleProperties,
) {
    data class KakaoProperties(
        @field:NotBlank
        val authorizeUri: String,
        @field:NotBlank
        val clientId: String,
        @field:NotBlank
        val redirectUri: String,
        @field:NotBlank
        val grantType: String,
        @field:NotBlank
        val tokenUri: String,
        @field:NotBlank
        val userInfoUri: String,
    )

    data class AppleProperties(
        @field:NotBlank
        val clientId: String,
        val appBundleId: String? = null,
        @field:NotBlank
        val teamId: String,
        @field:NotBlank
        val keyId: String,
        @field:NotBlank
        val redirectUri: String,
        @field:NotBlank
        val tokenUri: String,
        @field:NotBlank
        val keysUri: String,
        @field:NotBlank
        val privateKeyPath: String,
        @field:NotBlank
        val frontendRedirectUri: String,
    ) {
        /** 웹(Services ID)과 앱(Bundle ID) 모두 유효한 audience로 허용 */
        val allowedAudiences: Set<String>
            get() = setOfNotNull(clientId, appBundleId?.takeIf { it.isNotBlank() })
    }
}
