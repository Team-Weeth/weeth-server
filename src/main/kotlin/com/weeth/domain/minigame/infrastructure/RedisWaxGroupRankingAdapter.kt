package com.weeth.domain.minigame.infrastructure

import com.weeth.domain.minigame.domain.port.WaxGroupRankingPort
import com.weeth.domain.minigame.domain.vo.WaxGroup
import com.weeth.domain.minigame.domain.vo.WaxGroupId
import com.weeth.domain.minigame.domain.vo.WaxGroupRankEntry
import com.weeth.domain.minigame.domain.vo.WaxGroupScore
import com.weeth.domain.minigame.domain.vo.WaxRankEntry
import com.weeth.domain.minigame.domain.vo.WaxRankingBucket
import com.weeth.domain.minigame.domain.vo.WaxRankingPeriod
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.data.redis.core.script.DefaultRedisScript
import org.springframework.stereotype.Component
import java.time.Duration

/**
 * 그룹 이름(string), 주마다 새로 생기는 합계 sorted set·닉네임 hash, 판마다 이미 더한 개수(string)를 저장한다.
 * 그룹이 지금까지 깬 전체 개수(string)는 주가 바뀌어도 이어지고, 그룹과 함께 만료된다.
 * 그룹 간 랭킹은 주마다 그룹별 합계·기록 인원과, 순위에 오른 그룹만 담은 sorted set을 따로 둔다.
 * 합계의 점수 형식은 전체 랭킹과 같은 [WaxRankingBucket.scoreOf]라서, 동점이면 그 합계에 먼저 도달한 사람이 위에 온다.
 */
@Component
class RedisWaxGroupRankingAdapter(
    private val redisTemplate: StringRedisTemplate,
) : WaxGroupRankingPort {
    override fun acquireCreation(tokenHash: String): Boolean =
        redisTemplate.execute(
            creationScript,
            listOf("$QUOTA_PREFIX$tokenHash", "${QUOTA_PREFIX}all"),
            CREATIONS_PER_DEVICE.toString(),
            CREATIONS_TOTAL.toString(),
            CREATION_WINDOW.seconds.toString(),
        ) == 1L

    override fun create(group: WaxGroup): Boolean =
        redisTemplate.opsForValue().setIfAbsent(groupKey(group.id), group.name, GROUP_RETENTION) == true

    override fun findGroup(id: WaxGroupId): WaxGroup? =
        redisTemplate.opsForValue().get(groupKey(id))?.let { WaxGroup(id, it) }

    override fun record(score: WaxGroupScore) {
        val bucket = WaxRankingPeriod.WEEKLY.bucketOf(score.recordedAt)
        redisTemplate.execute(
            recordScript,
            listOf(
                groupKey(score.groupId),
                "${groupKey(score.groupId)}:play:${score.playId}",
                scoresKey(score.groupId, bucket),
                namesKey(score.groupId, bucket),
                groupTotalsKey(bucket),
                groupMembersKey(bucket),
                groupRanksKey(bucket),
                totalKey(score.groupId),
            ),
            score.tokenHash,
            score.name,
            score.brokenWaxes.toString(),
            // 개수 자리를 비운 점수, 곧 동점을 가르는 뒷자리만 넘긴다.
            bucket.scoreOf(0, score.recordedAt).toLong().toString(),
            WaxRankingBucket.TIE_BREAK_SCALE.toString(),
            WaxRankingPeriod.WEEKLY.retention.seconds
                .toString(),
            RECORDED_GROUP_RETENTION.seconds.toString(),
            score.groupId.value,
            WaxGroupRankingPort.MIN_RANKED_MEMBERS.toString(),
            score.brokenBeforeWeek.toString(),
        )
    }

    override fun top(
        groupId: WaxGroupId,
        bucket: WaxRankingBucket,
        limit: Int,
    ): List<WaxRankEntry> {
        val rows =
            redisTemplate
                .opsForZSet()
                .reverseRangeWithScores(scoresKey(groupId, bucket), 0, limit - 1L)
                .orEmpty()
                .toList()
        if (rows.isEmpty()) return emptyList()
        val names =
            redisTemplate
                .opsForHash<String, String>()
                .multiGet(namesKey(groupId, bucket), rows.mapNotNull { it.value })
        return rows.mapIndexed { index, row ->
            WaxRankEntry(index + 1, names.getOrNull(index) ?: "", WaxRankingBucket.brokenWaxesOf(row.score ?: 0.0))
        }
    }

    override fun find(
        groupId: WaxGroupId,
        bucket: WaxRankingBucket,
        tokenHash: String,
    ): WaxRankEntry? {
        val zset = redisTemplate.opsForZSet()
        val rank = zset.reverseRank(scoresKey(groupId, bucket), tokenHash) ?: return null
        val score = zset.score(scoresKey(groupId, bucket), tokenHash) ?: return null
        val name = redisTemplate.opsForHash<String, String>().get(namesKey(groupId, bucket), tokenHash) ?: ""
        return WaxRankEntry(rank.toInt() + 1, name, WaxRankingBucket.brokenWaxesOf(score))
    }

    override fun countMembers(
        groupId: WaxGroupId,
        bucket: WaxRankingBucket,
    ): Int = redisTemplate.opsForZSet().zCard(scoresKey(groupId, bucket))?.toInt() ?: 0

    override fun totalBrokenWaxes(groupId: WaxGroupId): Int =
        redisTemplate.opsForValue().get(totalKey(groupId))?.toInt() ?: 0

    override fun topGroups(
        bucket: WaxRankingBucket,
        limit: Int,
    ): List<WaxGroupRankEntry> {
        val rows =
            redisTemplate
                .opsForZSet()
                .reverseRangeWithScores(groupRanksKey(bucket), 0, limit - 1L)
                .orEmpty()
                .mapNotNull { row -> row.value?.let { WaxGroupId(it) to (row.score ?: 0.0) } }
        if (rows.isEmpty()) return emptyList()
        val names = redisTemplate.opsForValue().multiGet(rows.map { groupKey(it.first) }).orEmpty()
        val members =
            redisTemplate.opsForHash<String, String>().multiGet(groupMembersKey(bucket), rows.map { it.first.value })
        return rows.mapIndexed { index, (_, score) ->
            WaxGroupRankEntry(
                rank = index + 1,
                name = names.getOrNull(index) ?: "",
                memberCount = members.getOrNull(index)?.toInt() ?: 0,
                brokenWaxes = WaxRankingBucket.brokenWaxesOf(score),
            )
        }
    }

    override fun findGroupRank(
        groupId: WaxGroupId,
        bucket: WaxRankingBucket,
    ): WaxGroupRankEntry? {
        val zset = redisTemplate.opsForZSet()
        val rank = zset.reverseRank(groupRanksKey(bucket), groupId.value) ?: return null
        val score = zset.score(groupRanksKey(bucket), groupId.value) ?: return null
        val name = findGroup(groupId)?.name ?: return null
        return WaxGroupRankEntry(
            rank.toInt() + 1,
            name,
            countMembers(groupId, bucket),
            WaxRankingBucket.brokenWaxesOf(score),
        )
    }

    private fun groupTotalsKey(bucket: WaxRankingBucket) = "$GROUPS_PREFIX${bucket.id}:totals"

    private fun groupMembersKey(bucket: WaxRankingBucket) = "$GROUPS_PREFIX${bucket.id}:members"

    private fun groupRanksKey(bucket: WaxRankingBucket) = "$GROUPS_PREFIX${bucket.id}"

    private fun groupKey(id: WaxGroupId) = "$KEY_PREFIX${id.value}"

    private fun totalKey(id: WaxGroupId) = "${groupKey(id)}:total"

    private fun scoresKey(
        id: WaxGroupId,
        bucket: WaxRankingBucket,
    ) = "${groupKey(id)}:${bucket.id}"

    private fun namesKey(
        id: WaxGroupId,
        bucket: WaxRankingBucket,
    ) = "${scoresKey(id, bucket)}:names"

    /**
     * 이미 더한 개수 확인과 합산을 한 번에 처리해야 저장 도중 끊겨 재시도해도 두 번 더해지지 않는다.
     * 전체 개수에는 아직 더하지 않은 만큼을 모두, 주간 합계에는 그중 이번 주에 깬 만큼만 더한다.
     */
    private val recordScript =
        DefaultRedisScript(
            """
            if redis.call('EXISTS', KEYS[1]) == 0 then return 0 end
            local broken = tonumber(ARGV[3])
            local counted = tonumber(redis.call('GET', KEYS[2]) or '0')
            if broken <= counted then return 0 end
            redis.call('SET', KEYS[2], ARGV[3], 'EX', ARGV[6])
            redis.call('INCRBY', KEYS[8], broken - counted)
            redis.call('EXPIRE', KEYS[8], ARGV[7])
            redis.call('EXPIRE', KEYS[1], ARGV[7])
            local added = broken - math.max(counted, tonumber(ARGV[10]))
            if added <= 0 then return 1 end
            local scale = tonumber(ARGV[5])
            local current = redis.call('ZSCORE', KEYS[3], ARGV[1])
            local total = current and math.floor(tonumber(current) / scale) or 0
            redis.call('ZADD', KEYS[3], string.format('%.0f', (total + added) * scale + tonumber(ARGV[4])), ARGV[1])
            redis.call('HSET', KEYS[4], ARGV[1], ARGV[2])
            redis.call('EXPIRE', KEYS[3], ARGV[6])
            redis.call('EXPIRE', KEYS[4], ARGV[6])
            local groupTotal = redis.call('HINCRBY', KEYS[5], ARGV[8], added)
            local members = redis.call('ZCARD', KEYS[3])
            redis.call('HSET', KEYS[6], ARGV[8], members)
            redis.call('EXPIRE', KEYS[5], ARGV[6])
            redis.call('EXPIRE', KEYS[6], ARGV[6])
            if members >= tonumber(ARGV[9]) then
              redis.call('ZADD', KEYS[7], string.format('%.0f', groupTotal * scale + tonumber(ARGV[4])), ARGV[8])
              redis.call('EXPIRE', KEYS[7], ARGV[6])
            end
            return 1
            """.trimIndent(),
            Long::class.java,
        )

    private val creationScript =
        DefaultRedisScript(
            """
            for i = 1, 2 do
              if tonumber(redis.call('GET', KEYS[i]) or '0') >= tonumber(ARGV[i]) then return 0 end
            end
            for i = 1, 2 do
              if redis.call('INCR', KEYS[i]) == 1 then redis.call('EXPIRE', KEYS[i], ARGV[3]) end
            end
            return 1
            """.trimIndent(),
            Long::class.java,
        )

    companion object {
        private const val KEY_PREFIX = "wax:group:"
        private const val GROUPS_PREFIX = "wax:groups:"
        private const val QUOTA_PREFIX = "wax:group-quota:"

        /** 만들고 나서 이 기간 동안 아무도 깨지 않으면 그룹이 사라진다. */
        private val GROUP_RETENTION: Duration = Duration.ofDays(30)

        /** 한 번이라도 기록한 그룹은 누적 기록이 쉽게 사라지지 않도록 마지막 기록 뒤 이 기간 동안 남긴다. */
        private val RECORDED_GROUP_RETENTION: Duration = Duration.ofDays(365)

        /** 로그인 없는 생성이 Redis 메모리를 채우지 못하게 막는다. 기기 토큰은 새로 만들 수 있어 전체 한도도 함께 둔다. */
        const val CREATIONS_PER_DEVICE = 10
        const val CREATIONS_TOTAL = 1000
        private val CREATION_WINDOW: Duration = Duration.ofDays(1)
    }
}
