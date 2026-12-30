package com.weeth.domain.user.application.dto.request

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class SocialLoginRequestTest :
    StringSpec({
        "platform이 null이면 isNativeApp은 false" {
            SocialLoginRequest(authCode = "code").isNativeApp shouldBe false
        }

        "platform이 web이면 isNativeApp은 false" {
            SocialLoginRequest(authCode = "code", platform = "web").isNativeApp shouldBe false
        }

        "platform이 app이면 isNativeApp은 true" {
            SocialLoginRequest(authCode = "code", platform = "app").isNativeApp shouldBe true
        }

        "platform이 APP(대문자)이면 isNativeApp은 true" {
            SocialLoginRequest(authCode = "code", platform = "APP").isNativeApp shouldBe true
        }
    })
