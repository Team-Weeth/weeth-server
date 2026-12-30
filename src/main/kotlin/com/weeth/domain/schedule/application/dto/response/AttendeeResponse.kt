package com.weeth.domain.schedule.application.dto.response

import com.weeth.domain.club.domain.enums.MemberRole
import io.swagger.v3.oas.annotations.media.Schema

data class AttendeeResponse(
    @field:Schema(
        description = "동아리 멤버 ID (멤버 상세 조회 시 사용). 유저용 응답에서는 활동 중인 멤버가 아니면 null",
        example = "1",
        nullable = true,
    )
    val clubMemberId: Long?,
    @field:Schema(description = "이름. 유저용 응답에서는 탈퇴한 멤버면 '탈퇴한 사용자'", example = "홍길동")
    val name: String,
    @field:Schema(
        description = "학과. 유저용 응답에서는 학적 정보를 비공개했거나 탈퇴한 멤버면 null",
        example = "컴퓨터공학과",
        nullable = true,
    )
    val department: String?,
    @field:Schema(description = "권한", example = "USER")
    val role: MemberRole,
    @field:Schema(description = "프로필 이미지 URL (사진 미설정 또는 탈퇴한 멤버면 null)", nullable = true)
    val profileImageUrl: String?,
)
