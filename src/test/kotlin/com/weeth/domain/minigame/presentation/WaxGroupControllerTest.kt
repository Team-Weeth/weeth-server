package com.weeth.domain.minigame.presentation

import com.ninjasquad.springmockk.MockkBean
import com.weeth.config.TestContainersConfig
import com.weeth.domain.minigame.application.exception.MinigameErrorCode
import com.weeth.domain.minigame.domain.port.WaxGroupRankingPort
import com.weeth.domain.minigame.domain.vo.WaxGroup
import com.weeth.domain.minigame.domain.vo.WaxGroupId
import com.weeth.domain.minigame.domain.vo.WaxGroupRankEntry
import io.kotest.core.spec.style.DescribeSpec
import io.mockk.every
import org.hamcrest.Matchers.containsString
import org.hamcrest.Matchers.not
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

/** 로그인 없이 열려 있어야 하는 API라 보안 설정까지 함께 띄워 확인한다. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestContainersConfig::class)
class WaxGroupControllerTest(
    private val mvc: MockMvc,
    @MockkBean private val port: WaxGroupRankingPort,
) : DescribeSpec({
        val token = "3f2b8c1e-6a4d-4e2b-9c1f-7d8e9a0b1c2d"
        val group = WaxGroup(WaxGroupId("a1b2c3d4e5f6"), "컴공 24학번")

        fun create(body: String) =
            mvc.perform(
                post("/api/v4/minigame/wax/groups")
                    .header(WaxRankingController.TOKEN_HEADER, token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body),
            )

        describe("POST /api/v4/minigame/wax/groups") {
            it("로그인 없이 그룹을 만든다") {
                every { port.acquireCreation(any()) } returns true
                every { port.create(any()) } returns true

                create("""{"name":"컴공 24학번"}""")
                    .andExpect(status().isOk)
                    .andExpect(jsonPath("$.code").value(MinigameResponseCode.WAX_GROUP_CREATED_SUCCESS.code))
                    .andExpect(jsonPath("$.data.name").value("컴공 24학번"))
                    .andExpect(jsonPath("$.data.id").isString)
            }

            it("이름이 없거나 규칙에 어긋나면 400, 한도를 넘으면 429다") {
                every { port.acquireCreation(any()) } returns false

                create("{}").andExpect(status().isBadRequest)
                create("""{"name":"!"}""")
                    .andExpect(status().isBadRequest)
                    .andExpect(jsonPath("$.code").value(MinigameErrorCode.INVALID_WAX_GROUP_NAME.code))
                create("""{"name":"컴공"}""").andExpect(status().isTooManyRequests)
            }
        }

        describe("GET /api/v4/minigame/wax/groups/rankings") {
            it("로그인 없이 조회하고, 초대 권한이 되는 그룹 id는 내보내지 않는다") {
                val entry = WaxGroupRankEntry(1, "컴공 24학번", 2, 7)
                every { port.topGroups(any(), any()) } returns listOf(entry)
                every { port.findGroupRank(group.id, any()) } returns entry

                mvc
                    .perform(get("/api/v4/minigame/wax/groups/rankings").param("groupId", group.id.value))
                    .andExpect(status().isOk)
                    .andExpect(jsonPath("$.code").value(MinigameResponseCode.WAX_GROUPS_RANKING_FIND_SUCCESS.code))
                    .andExpect(jsonPath("$.data.rankings[0].name").value("컴공 24학번"))
                    .andExpect(jsonPath("$.data.rankings[0].memberCount").value(2))
                    .andExpect(jsonPath("$.data.mine.brokenWaxes").value(7))
                    .andExpect(content().string(not(containsString(group.id.value))))
            }
        }

        describe("GET /api/v4/minigame/wax/groups/members/rankings") {
            it("로그인 없이 조회하고, 없는 그룹은 404다") {
                every { port.findGroup(WaxGroupId("zzzzzzzzzzzz")) } returns null
                every { port.findGroup(group.id) } returns group
                every { port.countMembers(group.id, any()) } returns 0
                every { port.totalBrokenWaxes(group.id) } returns 512
                every { port.top(group.id, any(), any()) } returns emptyList()

                mvc
                    .perform(get("/api/v4/minigame/wax/groups/members/rankings").param("groupId", group.id.value))
                    .andExpect(status().isOk)
                    .andExpect(jsonPath("$.data.group.name").value("컴공 24학번"))
                    .andExpect(jsonPath("$.data.totalBrokenWaxes").value(512))
                    .andExpect(jsonPath("$.data.rankings").isEmpty)
                mvc
                    .perform(get("/api/v4/minigame/wax/groups/members/rankings").param("groupId", "zzzzzzzzzzzz"))
                    .andExpect(status().isNotFound)
                    .andExpect(jsonPath("$.code").value(MinigameErrorCode.WAX_GROUP_NOT_FOUND.code))
            }
        }
    })
