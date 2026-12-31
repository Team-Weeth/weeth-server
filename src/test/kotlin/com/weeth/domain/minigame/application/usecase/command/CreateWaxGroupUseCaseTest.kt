package com.weeth.domain.minigame.application.usecase.command

import com.weeth.domain.minigame.application.dto.request.CreateWaxGroupRequest
import com.weeth.domain.minigame.application.exception.InvalidWaxGroupNameException
import com.weeth.domain.minigame.application.exception.InvalidWaxTokenException
import com.weeth.domain.minigame.application.exception.WaxGroupCreationLimitExceededException
import com.weeth.domain.minigame.application.mapper.WaxGroupMapper
import com.weeth.domain.minigame.domain.port.WaxGroupRankingPort
import com.weeth.domain.minigame.domain.vo.WaxPlayerToken
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify

class CreateWaxGroupUseCaseTest :
    DescribeSpec({
        val port = mockk<WaxGroupRankingPort>()
        val useCase = CreateWaxGroupUseCase(port, WaxGroupMapper())
        val token = WaxPlayerToken("3f2b8c1e-6a4d-4e2b-9c1f-7d8e9a0b1c2d")

        beforeTest {
            clearMocks(port)
            every { port.acquireCreation(any()) } returns true
            every { port.create(any()) } returns true
        }

        describe("execute") {
            it("앞뒤 공백을 지운 이름으로 그룹을 만든다") {
                useCase.execute(CreateWaxGroupRequest(" 컴공 24학번 "), token.value).name shouldBe "컴공 24학번"
                verify { port.acquireCreation(token.hash()) }
            }

            it("id가 겹치면 새 id로 다시 만들고 한도는 한 번만 쓴다") {
                every { port.create(any()) } returnsMany listOf(false, true)

                useCase.execute(CreateWaxGroupRequest("컴공"), token.value)

                verify(exactly = 2) { port.create(any()) }
                verify(exactly = 1) { port.acquireCreation(any()) }
            }

            it("이름이나 토큰이 틀리면 한도를 쓰지 않고 거절한다") {
                shouldThrow<InvalidWaxGroupNameException> { useCase.execute(CreateWaxGroupRequest("!"), token.value) }
                shouldThrow<InvalidWaxTokenException> { useCase.execute(CreateWaxGroupRequest("컴공"), null) }
                shouldThrow<InvalidWaxTokenException> { useCase.execute(CreateWaxGroupRequest("컴공"), "bad") }
                verify(exactly = 0) { port.acquireCreation(any()) }
            }

            it("한도를 넘으면 만들지 않는다") {
                every { port.acquireCreation(any()) } returns false

                shouldThrow<WaxGroupCreationLimitExceededException> {
                    useCase.execute(CreateWaxGroupRequest("컴공"), token.value)
                }
                verify(exactly = 0) { port.create(any()) }
            }
        }
    })
