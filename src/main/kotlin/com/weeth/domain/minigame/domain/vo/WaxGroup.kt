package com.weeth.domain.minigame.domain.vo

import java.security.SecureRandom
import java.time.Instant

/** 링크를 받은 사람만 그룹을 볼 수 있게 추측하기 어려운 무작위 값으로 만든다. */
@JvmInline
value class WaxGroupId(
    val value: String,
) {
    init {
        require(PATTERN.matches(value)) { "팀 링크가 올바르지 않아요." }
    }

    /** 로그에서 그룹을 구분하는 값. 로그만 보고 그룹 링크를 만들 수 없게 앞부분만 쓴다. */
    val logKey: String get() = value.take(LOG_KEY_LENGTH)

    companion object {
        private const val LENGTH = 12
        private const val LOG_KEY_LENGTH = 6
        private const val ALPHABET = "abcdefghijklmnopqrstuvwxyz0123456789"
        private val PATTERN = Regex("^[a-z0-9]{$LENGTH}$")
        private val random = SecureRandom()

        fun random() = WaxGroupId(String(CharArray(LENGTH) { ALPHABET[random.nextInt(ALPHABET.length)] }))

        fun parseOrNull(value: String?): WaxGroupId? = value?.let { runCatching { WaxGroupId(it) }.getOrNull() }
    }
}

/** 그룹 이름. 앞뒤 공백 없이 2~20자의 한글(완성형)·영문·숫자·띄어쓰기. */
@JvmInline
value class WaxGroupName(
    val value: String,
) {
    init {
        require(value.length in MIN_LENGTH..MAX_LENGTH && PATTERN.matches(value)) {
            "팀 이름은 ${MIN_LENGTH}~${MAX_LENGTH}자의 한글·영문·숫자로 정해주세요."
        }
    }

    companion object {
        const val MIN_LENGTH = 2
        const val MAX_LENGTH = 20
        private val PATTERN = Regex("^[가-힣a-zA-Z0-9]+( [가-힣a-zA-Z0-9]+)*$")
    }
}

data class WaxGroup(
    val id: WaxGroupId,
    val name: String,
)

/** 그룹 간 랭킹 한 줄. 그룹 id를 알면 누구나 참여할 수 있으므로 담지 않는다. */
data class WaxGroupRankEntry(
    val rank: Int,
    val name: String,
    val memberCount: Int,
    val brokenWaxes: Int,
)

/** 그룹 랭킹에 반영할 한 판의 진행 상황. */
data class WaxGroupScore(
    val groupId: WaxGroupId,
    /** 한 판(입장~퇴장)마다 새로 만드는 값. 같은 판에서 이미 더한 개수를 가려내는 데 쓴다. */
    val playId: String,
    val tokenHash: String,
    val name: String,
    /** 이번 판에서 지금까지 깬 왁스 수. 늘어난 만큼이 아니라 판 전체 개수다. */
    val brokenWaxes: Int,
    val recordedAt: Instant,
    /** [brokenWaxes] 가운데 [recordedAt]이 속한 주가 시작되기 전에 깬 수. 저장이 늦거나 그룹을 늦게 정해도 이번 주 합계에는 넣지 않는다. */
    val brokenBeforeWeek: Int,
)

/** 한 판에서 이번 주가 시작되기 전에 깬 왁스 수를 기억한다. 판 도중 월요일 0시가 지날 때만 값이 바뀐다. */
class WaxWeekBoundary {
    private var weekEndsAt: Instant? = null
    private var brokenBeforeWeek = 0

    /** [previousWaxes]는 바로 앞 확인 때까지 깬 수. [now]에 새 주가 시작됐으면 그만큼을 지난주 몫으로 돌린다. */
    fun brokenBeforeWeek(
        previousWaxes: Int,
        now: Instant,
    ): Int {
        val endsAt = weekEndsAt
        if (endsAt == null || now >= endsAt) {
            if (endsAt != null) brokenBeforeWeek = previousWaxes
            weekEndsAt = WaxRankingPeriod.WEEKLY.bucketOf(now).endsAt
        }
        return brokenBeforeWeek
    }
}
