package com.weeth.domain.schedule.application.mapper

import com.weeth.domain.club.fixture.ClubMemberTestFixture
import com.weeth.domain.schedule.fixture.ScheduleTestFixture
import com.weeth.domain.user.application.dto.response.UserInfo
import com.weeth.domain.user.fixture.UserTestFixture
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.time.LocalDateTime

class EventMapperTest :
    StringSpec({
        val mapper = EventMapper()
        val creator = UserTestFixture.createActiveUser1(id = 10L)
        val event = ScheduleTestFixture.createEvent(user = creator)

        "활동 중인 작성자의 이름은 유저 응답에 그대로 담긴다" {
            val member = ClubMemberTestFixture.createActiveMember(user = creator)

            mapper.toResponse(event, member).name shouldBe "적순"
        }

        "탈퇴했거나 멤버 기록이 없는 작성자는 유저 응답에서 탈퇴한 사용자이고 어드민 응답에서는 실명이다" {
            val left = ClubMemberTestFixture.createActiveMember(user = creator).apply { leave(LocalDateTime.now()) }

            mapper.toResponse(event, left).name shouldBe UserInfo.ANONYMOUS_USER_NAME
            mapper.toResponse(event, null).name shouldBe UserInfo.ANONYMOUS_USER_NAME
            mapper.toAdminResponse(event).name shouldBe "적순"
        }

        "작성자 정보가 없으면 이름은 null이다" {
            mapper.toResponse(ScheduleTestFixture.createEvent(user = null), null).name shouldBe null
        }
    })
