package com.weeth.domain.session.application.mapper

import com.weeth.domain.club.fixture.ClubMemberTestFixture
import com.weeth.domain.session.domain.service.RecurringSessionPolicy
import com.weeth.domain.session.fixture.SessionTestFixture
import com.weeth.domain.user.application.dto.response.UserInfo
import com.weeth.domain.user.fixture.UserTestFixture
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.time.LocalDateTime

class SessionMapperTest :
    StringSpec({
        val mapper = SessionMapper(RecurringSessionPolicy())
        val creator = UserTestFixture.createActiveUser1(id = 10L)
        val session = SessionTestFixture.createSession(user = creator)

        "활동 중인 작성자의 이름은 유저 응답에 그대로 담긴다" {
            val member = ClubMemberTestFixture.createActiveMember(user = creator)

            mapper.toResponse(session, member).name shouldBe "적순"
        }

        "탈퇴했거나 멤버 기록이 없는 작성자는 유저 응답에서 탈퇴한 사용자이고 어드민 응답에서는 실명이다" {
            val left = ClubMemberTestFixture.createActiveMember(user = creator).apply { leave(LocalDateTime.now()) }

            mapper.toResponse(session, left).name shouldBe UserInfo.ANONYMOUS_USER_NAME
            mapper.toResponse(session, null).name shouldBe UserInfo.ANONYMOUS_USER_NAME
            mapper.toAdminResponse(session).name shouldBe "적순"
        }

        "작성자 정보가 없으면 이름은 null이다" {
            mapper.toResponse(SessionTestFixture.createSession(user = null), null).name shouldBe null
        }
    })
