package com.weeth.domain.minigame.application.dto.response

import io.swagger.v3.oas.annotations.media.Schema
import java.time.LocalDate
import java.time.LocalDateTime

data class WaxGroupResponse(
    @field:Schema(description = "그룹 id. 공유 링크와 게임 입장(join)의 groupId로 쓴다", example = "a1b2c3d4e5f6")
    val id: String,
    @field:Schema(description = "그룹 이름", example = "컴공 24학번")
    val name: String,
)

data class WaxGroupRankingResponse(
    @field:Schema(description = "그룹")
    val group: WaxGroupResponse,
    @field:Schema(description = "이번 주 시작일(월요일, KST)", example = "2026-12-28")
    val startDate: LocalDate,
    @field:Schema(description = "합계가 초기화되는 시각(KST)", example = "2027-01-04T00:00:00")
    val resetAt: LocalDateTime,
    @field:Schema(description = "이번 주에 왁스를 깬 인원", example = "7")
    val memberCount: Int,
    @field:Schema(description = "그룹이 지금까지 깬 왁스 전체 개수. 매주 초기화되지 않는다", example = "512")
    val totalBrokenWaxes: Int,
    @field:Schema(description = "이번 주에 깬 왁스 합계가 높은 순 상위 랭킹")
    val rankings: List<WaxGroupRankingEntryResponse>,
    @field:Schema(description = "내 순위. X-Wax-Token이 없거나 이번 주 기록이 없으면 null", nullable = true)
    val me: WaxGroupRankingEntryResponse? = null,
)

data class WaxGroupsRankingResponse(
    @field:Schema(description = "이번 주 시작일(월요일, KST)", example = "2026-12-28")
    val startDate: LocalDate,
    @field:Schema(description = "합계가 초기화되는 시각(KST)", example = "2027-01-04T00:00:00")
    val resetAt: LocalDateTime,
    @field:Schema(description = "이번 주에 깬 왁스를 모두 더한 값이 높은 순 상위 그룹. 2명 이상 기록한 그룹만 올라간다")
    val rankings: List<WaxGroupsRankingEntryResponse>,
    @field:Schema(description = "내 그룹 순위. groupId가 없거나 아직 랭킹에 오르지 못했으면 null", nullable = true)
    val mine: WaxGroupsRankingEntryResponse? = null,
)

/** 그룹 id를 알면 누구나 참여할 수 있어 여기에는 담지 않는다. */
data class WaxGroupsRankingEntryResponse(
    @field:Schema(description = "순위(1부터)", example = "1")
    val rank: Int,
    @field:Schema(description = "그룹 이름", example = "컴공 24학번")
    val name: String,
    @field:Schema(description = "이번 주에 왁스를 깬 인원", example = "7")
    val memberCount: Int,
    @field:Schema(description = "그룹 전체가 이번 주에 깬 왁스 합계", example = "128")
    val brokenWaxes: Int,
)

data class WaxGroupRankingEntryResponse(
    @field:Schema(description = "순위(1부터)", example = "1")
    val rank: Int,
    @field:Schema(description = "닉네임(가장 최근에 쓴 이름)", example = "수상한 복학생")
    val name: String,
    @field:Schema(description = "이번 주에 깬 왁스 합계", example = "42")
    val brokenWaxes: Int,
)
