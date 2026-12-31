package com.weeth.domain.minigame.application.mapper

import com.weeth.domain.minigame.application.dto.response.WaxGroupRankingEntryResponse
import com.weeth.domain.minigame.application.dto.response.WaxGroupRankingResponse
import com.weeth.domain.minigame.application.dto.response.WaxGroupResponse
import com.weeth.domain.minigame.application.dto.response.WaxGroupsRankingEntryResponse
import com.weeth.domain.minigame.application.dto.response.WaxGroupsRankingResponse
import com.weeth.domain.minigame.domain.vo.WaxGroup
import com.weeth.domain.minigame.domain.vo.WaxGroupRankEntry
import com.weeth.domain.minigame.domain.vo.WaxRankEntry
import com.weeth.domain.minigame.domain.vo.WaxRankingBucket
import com.weeth.domain.minigame.domain.vo.WaxRankingPeriod
import org.springframework.stereotype.Component
import java.time.LocalDateTime

@Component
class WaxGroupMapper {
    fun toResponse(group: WaxGroup) = WaxGroupResponse(id = group.id.value, name = group.name)

    fun toRankingResponse(
        group: WaxGroup,
        bucket: WaxRankingBucket,
        memberCount: Int,
        totalBrokenWaxes: Int,
        rankings: List<WaxRankEntry>,
        me: WaxRankEntry?,
    ) = WaxGroupRankingResponse(
        group = toResponse(group),
        startDate = bucket.startDate,
        resetAt = LocalDateTime.ofInstant(bucket.endsAt, WaxRankingPeriod.ZONE),
        memberCount = memberCount,
        totalBrokenWaxes = totalBrokenWaxes,
        rankings = rankings.map(::toEntryResponse),
        me = me?.let(::toEntryResponse),
    )

    fun toGroupsRankingResponse(
        bucket: WaxRankingBucket,
        rankings: List<WaxGroupRankEntry>,
        mine: WaxGroupRankEntry?,
    ) = WaxGroupsRankingResponse(
        startDate = bucket.startDate,
        resetAt = LocalDateTime.ofInstant(bucket.endsAt, WaxRankingPeriod.ZONE),
        rankings = rankings.map(::toGroupsEntryResponse),
        mine = mine?.let(::toGroupsEntryResponse),
    )

    private fun toGroupsEntryResponse(entry: WaxGroupRankEntry) =
        WaxGroupsRankingEntryResponse(entry.rank, entry.name, entry.memberCount, entry.brokenWaxes)

    private fun toEntryResponse(entry: WaxRankEntry) =
        WaxGroupRankingEntryResponse(rank = entry.rank, name = entry.name, brokenWaxes = entry.brokenWaxes)
}
