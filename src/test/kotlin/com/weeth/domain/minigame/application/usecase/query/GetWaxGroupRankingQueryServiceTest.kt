package com.weeth.domain.minigame.application.usecase.query

import com.weeth.domain.minigame.application.dto.response.WaxGroupRankingEntryResponse
import com.weeth.domain.minigame.application.dto.response.WaxGroupsRankingEntryResponse
import com.weeth.domain.minigame.application.exception.WaxGroupNotFoundException
import com.weeth.domain.minigame.application.mapper.WaxGroupMapper
import com.weeth.domain.minigame.domain.port.WaxGroupRankingPort
import com.weeth.domain.minigame.domain.vo.WaxGroup
import com.weeth.domain.minigame.domain.vo.WaxGroupId
import com.weeth.domain.minigame.domain.vo.WaxGroupRankEntry
import com.weeth.domain.minigame.domain.vo.WaxPlayerToken
import com.weeth.domain.minigame.domain.vo.WaxRankEntry
import com.weeth.domain.minigame.domain.vo.WaxRankingPeriod
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class GetWaxGroupRankingQueryServiceTest :
    DescribeSpec({
        val kst = ZoneId.of("Asia/Seoul")
        val now = LocalDateTime.parse("2026-12-30T12:00:00").atZone(kst).toInstant()
        val week = WaxRankingPeriod.WEEKLY.bucketOf(now)
        val port = mockk<WaxGroupRankingPort>()
        val service = GetWaxGroupRankingQueryService(port, WaxGroupMapper(), Clock.fixed(now, kst))
        val group = WaxGroup(WaxGroupId("a1b2c3d4e5f6"), "컴공 24학번")
        val token = WaxPlayerToken("3f2b8c1e-6a4d-4e2b-9c1f-7d8e9a0b1c2d")

        beforeTest {
            clearMocks(port)
            every { port.findGroup(group.id) } returns group
            every { port.countMembers(group.id, week) } returns 31
            every { port.totalBrokenWaxes(group.id) } returns 512
            every { port.top(group.id, week, any()) } returns listOf(WaxRankEntry(1, "복학생", 42))
            every { port.find(group.id, week, token.hash()) } returns WaxRankEntry(31, "새내기", 1)
        }

        describe("getGroupsRanking") {
            it("그룹 간 랭킹과 내 그룹 순위를 돌려주고, 그룹 id가 없거나 틀리면 내 순위만 뺀다") {
                every { port.topGroups(week, any()) } returns listOf(WaxGroupRankEntry(1, "새내기네 팀", 7, 128))
                every { port.findGroupRank(group.id, week) } returns WaxGroupRankEntry(31, "컴공 24학번", 2, 3)

                val response = service.getGroupsRanking(group.id.value)

                response.resetAt shouldBe LocalDateTime.parse("2027-01-04T00:00:00")
                response.rankings shouldBe listOf(WaxGroupsRankingEntryResponse(1, "새내기네 팀", 7, 128))
                response.mine shouldBe WaxGroupsRankingEntryResponse(31, "컴공 24학번", 2, 3)
                service.getGroupsRanking(null).mine shouldBe null
                service.getGroupsRanking("bad").mine shouldBe null
            }
        }

        describe("getRanking") {
            it("그룹 이름과 이번 주 랭킹, 인원, 내 순위를 돌려준다") {
                val response = service.getRanking(group.id.value, token.value)

                response.group.name shouldBe "컴공 24학번"
                response.startDate shouldBe LocalDate.parse("2026-12-28")
                response.resetAt shouldBe LocalDateTime.parse("2027-01-04T00:00:00")
                response.memberCount shouldBe 31
                response.totalBrokenWaxes shouldBe 512
                response.rankings shouldBe listOf(WaxGroupRankingEntryResponse(1, "복학생", 42))
                response.me shouldBe WaxGroupRankingEntryResponse(31, "새내기", 1)
            }

            it("토큰이 없거나 형식이 틀리면 내 순위 없이 돌려준다") {
                service.getRanking(group.id.value, null).me shouldBe null
                service.getRanking(group.id.value, "bad").me shouldBe null
                verify(exactly = 0) { port.find(group.id, any(), any()) }
            }

            it("없는 그룹이나 형식이 틀린 id면 없는 그룹으로 답한다") {
                every { port.findGroup(WaxGroupId("zzzzzzzzzzzz")) } returns null

                shouldThrow<WaxGroupNotFoundException> { service.getRanking("zzzzzzzzzzzz", null) }
                shouldThrow<WaxGroupNotFoundException> { service.getRanking("bad", null) }
            }
        }
    })
