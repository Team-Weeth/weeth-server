package com.weeth.domain.minigame.application.usecase.command

import com.weeth.domain.minigame.application.dto.request.CreateWaxGroupRequest
import com.weeth.domain.minigame.application.dto.response.WaxGroupResponse
import com.weeth.domain.minigame.application.exception.InvalidWaxGroupNameException
import com.weeth.domain.minigame.application.exception.InvalidWaxTokenException
import com.weeth.domain.minigame.application.exception.WaxGroupCreationLimitExceededException
import com.weeth.domain.minigame.application.mapper.WaxGroupMapper
import com.weeth.domain.minigame.domain.port.WaxGroupRankingPort
import com.weeth.domain.minigame.domain.vo.WaxGroup
import com.weeth.domain.minigame.domain.vo.WaxGroupId
import com.weeth.domain.minigame.domain.vo.WaxGroupName
import com.weeth.domain.minigame.domain.vo.WaxPlayerToken
import org.springframework.stereotype.Service

/** 그룹은 Redis에만 있어 DB 트랜잭션(커넥션)을 열지 않는다. */
@Service
class CreateWaxGroupUseCase(
    private val groupRankingPort: WaxGroupRankingPort,
    private val waxGroupMapper: WaxGroupMapper,
) {
    fun execute(
        request: CreateWaxGroupRequest,
        token: String?,
    ): WaxGroupResponse {
        val name =
            runCatching { WaxGroupName(request.name.orEmpty().trim()) }
                .getOrElse { throw InvalidWaxGroupNameException() }
        val player = WaxPlayerToken.parseOrNull(token) ?: throw InvalidWaxTokenException()
        if (!groupRankingPort.acquireCreation(player.hash())) throw WaxGroupCreationLimitExceededException()
        while (true) {
            val group = WaxGroup(WaxGroupId.random(), name.value)
            // id가 겹치면 남의 그룹에 들어가게 되므로 비어 있는 id가 나올 때까지 다시 만든다.
            if (groupRankingPort.create(group)) return waxGroupMapper.toResponse(group)
        }
    }
}
