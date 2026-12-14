package com.weeth.domain.user.application.dto.response

import com.weeth.domain.user.domain.enums.PlatformRole
import io.swagger.v3.oas.annotations.media.Schema

/**
 * `GET /me/profiles` 전용 복합 응답. 로그인 사용자(me) 단위로만 내려가며,
 * 프로필 목록과 me 전역 권한([platformRole])을 분리해 담는다.
 * 재사용되는 [UserProfileResponse]에는 platformRole을 싣지 않는다(관심사 분리).
 */
data class MyProfilesResponse(
    @field:Schema(
        description = "플랫폼 전역 권한. DEVELOPER면 릴리즈 노트 백오피스 접근 가능, 일반 사용자는 null. UI 제어 용도이며 권한 검증은 서버가 수행한다.",
        example = "DEVELOPER",
        nullable = true,
    )
    val platformRole: PlatformRole? = null,
    @field:Schema(description = "멀티프로필 목록")
    val profiles: List<UserProfileResponse>,
)
