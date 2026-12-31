package com.weeth.domain.minigame.domain.port

import com.weeth.domain.minigame.domain.vo.WaxGroup
import com.weeth.domain.minigame.domain.vo.WaxGroupId
import com.weeth.domain.minigame.domain.vo.WaxGroupRankEntry
import com.weeth.domain.minigame.domain.vo.WaxGroupScore
import com.weeth.domain.minigame.domain.vo.WaxRankEntry
import com.weeth.domain.minigame.domain.vo.WaxRankingBucket

/** 왁뿌볼 자유 그룹과 그룹별 주간 누적 랭킹 저장소. */
interface WaxGroupRankingPort {
    /** 하루 생성 한도 안이면 한 번 쓰고 true, 넘었으면 false. */
    fun acquireCreation(tokenHash: String): Boolean

    /** 같은 id가 이미 있으면 덮어쓰지 않고 false. */
    fun create(group: WaxGroup): Boolean

    fun findGroup(id: WaxGroupId): WaxGroup?

    /**
     * 같은 판에서 이미 더한 개수를 뺀 만큼만 전체 개수에 더하고, 그중 기록 시각이 속한 주에 깬 만큼만 주간 합계에 더한다.
     * 그래서 같은 기록을 다시 보내도 결과가 같다.
     * 없는 그룹이면 아무것도 하지 않는다.
     */
    fun record(score: WaxGroupScore)

    /** 합계가 높은 순으로 상위 [limit]명. */
    fun top(
        groupId: WaxGroupId,
        bucket: WaxRankingBucket,
        limit: Int,
    ): List<WaxRankEntry>

    /** [tokenHash]의 순위. 기록이 없으면 null. */
    fun find(
        groupId: WaxGroupId,
        bucket: WaxRankingBucket,
        tokenHash: String,
    ): WaxRankEntry?

    /** 이번 기간에 기록이 있는 인원. */
    fun countMembers(
        groupId: WaxGroupId,
        bucket: WaxRankingBucket,
    ): Int

    /** 주와 상관없이 그룹이 지금까지 깬 전체 개수. 기록이 없으면 0. */
    fun totalBrokenWaxes(groupId: WaxGroupId): Int

    /** 구성원 합계가 높은 순으로 상위 [limit]개 그룹. 기록한 사람이 [MIN_RANKED_MEMBERS]명 이상인 그룹만 올라간다. */
    fun topGroups(
        bucket: WaxRankingBucket,
        limit: Int,
    ): List<WaxGroupRankEntry>

    /** 그룹 간 랭킹에서 [groupId]의 순위. 아직 올라가지 못했으면 null. */
    fun findGroupRank(
        groupId: WaxGroupId,
        bucket: WaxRankingBucket,
    ): WaxGroupRankEntry?

    companion object {
        /** 혼자 만든 그룹이 랭킹을 채우지 않게 하고, 한 명을 더 부를 이유를 준다. */
        const val MIN_RANKED_MEMBERS = 2
    }
}
