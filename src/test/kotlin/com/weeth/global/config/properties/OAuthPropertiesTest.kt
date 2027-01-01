package com.weeth.global.config.properties

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class OAuthPropertiesTest :
    StringSpec({
        "appBundleId가 없으면 allowedAudiences는 clientId만 포함한다" {
            val props = appleProps(appBundleId = null)
            props.allowedAudiences shouldBe setOf("com.weeth.service")
        }

        "appBundleId가 빈 문자열이면 allowedAudiences는 clientId만 포함한다" {
            val props = appleProps(appBundleId = "")
            props.allowedAudiences shouldBe setOf("com.weeth.service")
        }

        "appBundleId가 있으면 allowedAudiences에 clientId와 appBundleId 모두 포함한다" {
            val props = appleProps(appBundleId = "kr.weeth.client")
            props.allowedAudiences shouldBe setOf("com.weeth.service", "kr.weeth.client")
        }
    }) {
    companion object {
        private fun appleProps(appBundleId: String? = null) =
            OAuthProperties.AppleProperties(
                clientId = "com.weeth.service",
                appBundleId = appBundleId,
                teamId = "TEAM123",
                keyId = "KEY123",
                redirectUri = "https://example.com/callback",
                tokenUri = "https://appleid.apple.com/auth/token",
                keysUri = "https://appleid.apple.com/auth/keys",
                privateKeyPath = "apple/key.p8",
                frontendRedirectUri = "https://example.com",
            )
    }
}
