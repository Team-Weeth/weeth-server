package com.weeth.domain.minigame.application.usecase.query

import com.weeth.domain.minigame.application.dto.response.WaxGroupRankingResponse
import com.weeth.domain.minigame.application.dto.response.WaxGroupsRankingResponse
import com.weeth.domain.minigame.application.exception.WaxGroupNotFoundException
import com.weeth.domain.minigame.application.mapper.WaxGroupMapper
import com.weeth.domain.minigame.domain.port.WaxGroupRankingPort
import com.weeth.domain.minigame.domain.vo.WaxGroupId
import com.weeth.domain.minigame.domain.vo.WaxPlayerToken
import com.weeth.domain.minigame.domain.vo.WaxRankingPeriod
import org.springframework.stereotype.Service
import java.time.Clock

/** 그룹 랭킹은 Redis에만 있어 DB 트랜잭션(커넥션)을 열지 않는다. */
@Service
class GetWaxGroupRankingQueryService(
    private val groupRankingPort: WaxGroupRankingPort,
    private val waxGroupMapper: WaxGroupMapper,
    private val clock: Clock,
) {
    fun getRanking(
        groupId: String,
        token: String?,
    ): WaxGroupRankingResponse {
        val group =
            WaxGroupId.parseOrNull(groupId)?.let(groupRankingPort::findGroup) ?: throw WaxGroupNotFoundException()
        val bucket = WaxRankingPeriod.WEEKLY.bucketOf(clock.instant())
        return waxGroupMapper.toRankingResponse(
            group = group,
            bucket = bucket,
            memberCount = groupRankingPort.countMembers(group.id, bucket),
            totalBrokenWaxes = groupRankingPort.totalBrokenWaxes(group.id),
            rankings = groupRankingPort.top(group.id, bucket, TOP_LIMIT),
            // 토큰 형식이 틀리면 내 순위만 빼고 돌려준다.
            me = WaxPlayerToken.parseOrNull(token)?.let { groupRankingPort.find(group.id, bucket, it.hash()) },
        )
    }

    /** 그룹끼리 겨루는 이번 주 랭킹. [groupId]가 없거나 틀리면 내 그룹 순위만 빼고 돌려준다. */
    fun getGroupsRanking(groupId: String?): WaxGroupsRankingResponse {
        val bucket = WaxRankingPeriod.WEEKLY.bucketOf(clock.instant())
        return waxGroupMapper.toGroupsRankingResponse(
            bucket = bucket,
            rankings = groupRankingPort.topGroups(bucket, TOP_LIMIT),
            mine = WaxGroupId.parseOrNull(groupId)?.let { groupRankingPort.findGroupRank(it, bucket) },
        )
    }

    companion object {
        const val TOP_LIMIT = 30
    }
}
