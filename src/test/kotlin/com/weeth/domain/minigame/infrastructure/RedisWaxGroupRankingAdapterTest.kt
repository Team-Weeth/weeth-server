package com.weeth.domain.minigame.infrastructure

import com.weeth.config.TestContainersConfig
import com.weeth.domain.minigame.domain.vo.WaxGroup
import com.weeth.domain.minigame.domain.vo.WaxGroupId
import com.weeth.domain.minigame.domain.vo.WaxGroupRankEntry
import com.weeth.domain.minigame.domain.vo.WaxGroupScore
import com.weeth.domain.minigame.domain.vo.WaxRankEntry
import com.weeth.domain.minigame.domain.vo.WaxRankingPeriod
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.longs.shouldBeInRange
import io.kotest.matchers.shouldBe
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.test.context.ActiveProfiles
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

@SpringBootTest
@ActiveProfiles("test")
@Import(TestContainersConfig::class)
class RedisWaxGroupRankingAdapterTest(
    private val adapter: RedisWaxGroupRankingAdapter,
    private val redisTemplate: StringRedisTemplate,
) : DescribeSpec({
        fun kst(value: String): Instant = LocalDateTime.parse(value).atZone(ZoneId.of("Asia/Seoul")).toInstant()

        val wednesday = kst("2026-12-30T12:00:00")
        val week = WaxRankingPeriod.WEEKLY.bucketOf(wednesday)
        val group = WaxGroup(WaxGroupId("a1b2c3d4e5f6"), "컴공 24학번")

        fun score(
            token: String,
            play: String,
            brokenWaxes: Int,
            at: Instant = wednesday,
            name: String = token,
            groupId: WaxGroupId = group.id,
            beforeWeek: Int = 0,
        ) = WaxGroupScore(groupId, play, token, name, brokenWaxes, at, beforeWeek)

        beforeTest {
            redisTemplate.execute<Unit> { connection -> connection.serverCommands().flushDb() }
            adapter.create(group)
        }

        describe("create / findGroup") {
            it("만든 그룹을 찾고, 같은 id로 다시 만들면 덮어쓰지 않는다") {
                adapter.create(group.copy(name = "다른 이름")) shouldBe false
                adapter.findGroup(group.id) shouldBe group
                adapter.findGroup(WaxGroupId("zzzzzzzzzzzz")) shouldBe null
            }

            it("기록이 없는 그룹은 30일 뒤 사라진다") {
                redisTemplate.getExpire("wax:group:${group.id.value}") shouldBeInRange
                    (Duration.ofDays(29).seconds..Duration.ofDays(30).seconds)
            }
        }

        describe("record") {
            it("여러 판의 개수를 더하고 합계가 높은 순으로 돌려준다") {
                adapter.record(score("a", "a-1", 3))
                adapter.record(score("a", "a-2", 4))
                adapter.record(score("b", "b-1", 5))

                adapter.top(group.id, week, 10) shouldBe listOf(WaxRankEntry(1, "a", 7), WaxRankEntry(2, "b", 5))
                adapter.countMembers(group.id, week) shouldBe 2
            }

            it("한 판에서 개수가 늘면 늘어난 만큼만 더한다") {
                listOf(1, 2, 5).forEach { adapter.record(score("a", "a-1", it)) }

                adapter.find(group.id, week, "a") shouldBe WaxRankEntry(1, "a", 5)
            }

            it("같은 기록이 다시 오거나 더 작은 개수가 늦게 와도 더하지 않는다") {
                listOf(5, 5, 3, 5).forEach { adapter.record(score("a", "a-1", it)) }

                adapter.find(group.id, week, "a") shouldBe WaxRankEntry(1, "a", 5)
            }

            it("판 도중 월요일 0시가 지나면 새로 깬 만큼만 새 주에 더한다") {
                val sundayNight = kst("2027-01-03T23:59:59")
                val monday = kst("2027-01-04T00:00:01")
                adapter.record(score("a", "a-1", 5, sundayNight))
                adapter.record(score("a", "a-1", 7, monday))

                adapter.find(group.id, week, "a") shouldBe WaxRankEntry(1, "a", 5)
                adapter.find(group.id, WaxRankingPeriod.WEEKLY.bucketOf(monday), "a") shouldBe WaxRankEntry(1, "a", 2)
            }

            it("지난주 기록이 저장되지 않았어도 이번 주에 깬 만큼만 주간 합계에 더하고, 전체 개수에는 모두 더한다") {
                val monday = kst("2027-01-04T00:00:01")
                val newWeek = WaxRankingPeriod.WEEKLY.bucketOf(monday)
                adapter.record(score("a", "a-1", 5, monday, beforeWeek = 5))
                adapter.countMembers(group.id, newWeek) shouldBe 0
                adapter.totalBrokenWaxes(group.id) shouldBe 5

                adapter.record(score("b", "b-1", 7, monday, beforeWeek = 5))
                adapter.record(score("b", "b-1", 8, monday, beforeWeek = 5))
                adapter.find(group.id, newWeek, "b") shouldBe WaxRankEntry(1, "b", 3)
                adapter.totalBrokenWaxes(group.id) shouldBe 13
            }

            it("그룹의 전체 개수는 주가 바뀌어도 이어지고, 같은 기록이 다시 와도 한 번만 더한다") {
                val monday = kst("2027-01-04T00:00:01")
                adapter.totalBrokenWaxes(group.id) shouldBe 0
                repeat(2) { adapter.record(score("a", "a-1", 5)) }
                adapter.record(score("a", "a-1", 7, monday))
                adapter.record(score("b", "b-1", 3, monday))

                adapter.totalBrokenWaxes(group.id) shouldBe 10
            }

            it("합계가 같으면 먼저 도달한 사람이 위에 온다") {
                adapter.record(score("late", "l-1", 4, wednesday.plusSeconds(600)))
                adapter.record(score("early", "e-1", 2))
                adapter.record(score("early", "e-2", 2, wednesday.plusSeconds(60)))

                adapter.top(group.id, week, 10).map { it.name } shouldBe listOf("early", "late")
            }

            it("닉네임은 가장 최근 값으로 바뀐다") {
                adapter.record(score("a", "a-1", 1, name = "새내기"))
                adapter.record(score("a", "a-2", 1, name = "복학생"))

                adapter.find(group.id, week, "a") shouldBe WaxRankEntry(1, "복학생", 2)
            }

            it("없는 그룹에는 아무 키도 남기지 않는다") {
                val missing = WaxGroupId("zzzzzzzzzzzz")
                adapter.record(score("a", "a-1", 3, groupId = missing))

                redisTemplate.keys("*${missing.value}*") shouldBe emptySet()
            }

            it("다른 그룹의 합계와 섞이지 않는다") {
                val other = WaxGroup(WaxGroupId("ffffffffffff"), "다른 그룹").also(adapter::create)
                adapter.record(score("a", "a-1", 3))

                adapter.top(other.id, week, 10) shouldBe emptyList()
            }

            it("그룹과 기록의 모든 키에 만료가 걸리고, 기록하면 그룹과 전체 개수는 1년으로 늘어난다") {
                val groupKey = "wax:group:${group.id.value}"
                redisTemplate.expire(groupKey, Duration.ofMinutes(1))
                adapter.record(score("a", "a-1", 3))

                val totalKey = "$groupKey:total"
                listOf(groupKey, totalKey).forEach {
                    redisTemplate.getExpire(it) shouldBeInRange
                        (Duration.ofDays(364).seconds..Duration.ofDays(365).seconds)
                }
                redisTemplate
                    .keys("$groupKey:*")
                    .minus(totalKey)
                    .onEach { redisTemplate.getExpire(it) shouldBeInRange (1L..8 * 86_400L) }
                    .size shouldBe
                    3
            }
        }

        describe("topGroups / findGroupRank") {
            val other = WaxGroup(WaxGroupId("ffffffffffff"), "새내기네 팀")

            it("두 명 이상 기록한 그룹만 혼자일 때 깬 것까지 합쳐 올라간다") {
                adapter.record(score("a", "a-1", 5))
                adapter.topGroups(week, 10) shouldBe emptyList()
                adapter.findGroupRank(group.id, week) shouldBe null

                adapter.record(score("b", "b-1", 2))

                val entry = WaxGroupRankEntry(1, "컴공 24학번", 2, 7)
                adapter.topGroups(week, 10) shouldBe listOf(entry)
                adapter.findGroupRank(group.id, week) shouldBe entry
            }

            it("합계가 높은 순으로, 같으면 먼저 도달한 그룹이 위에 온다") {
                adapter.create(other)
                adapter.record(score("a", "a-1", 3))
                adapter.record(score("b", "b-1", 1, wednesday.plusSeconds(60)))
                adapter.record(score("c", "c-1", 2, groupId = other.id))
                adapter.record(score("d", "d-1", 2, wednesday.plusSeconds(30), groupId = other.id))

                adapter.topGroups(week, 10).map { it.name } shouldBe listOf("새내기네 팀", "컴공 24학번")
                adapter.findGroupRank(group.id, week)?.rank shouldBe 2

                adapter.record(score("a", "a-1", 4, wednesday.plusSeconds(90)))

                adapter.topGroups(week, 1) shouldBe listOf(WaxGroupRankEntry(1, "컴공 24학번", 2, 5))
            }

            it("같은 기록이 다시 와도 그룹 합계는 한 번만 더하고, 다음 주는 0부터 시작한다") {
                val monday = kst("2027-01-04T00:00:01")
                adapter.record(score("a", "a-1", 3))
                repeat(3) { adapter.record(score("b", "b-1", 4)) }

                adapter.findGroupRank(group.id, week)?.brokenWaxes shouldBe 7
                adapter.topGroups(WaxRankingPeriod.WEEKLY.bucketOf(monday), 10) shouldBe emptyList()
            }

            it("그룹 간 랭킹의 키에도 만료가 걸린다") {
                adapter.record(score("a", "a-1", 3))
                adapter.record(score("b", "b-1", 4))

                redisTemplate
                    .keys("wax:groups:*")
                    .onEach { redisTemplate.getExpire(it) shouldBeInRange (1L..8 * 86_400L) }
                    .size shouldBe 3
            }
        }

        describe("acquireCreation") {
            it("기기 한도를 넘으면 거절하고 다른 기기는 받는다") {
                repeat(RedisWaxGroupRankingAdapter.CREATIONS_PER_DEVICE) { adapter.acquireCreation("a") shouldBe true }

                adapter.acquireCreation("a") shouldBe false
                adapter.acquireCreation("b") shouldBe true
                redisTemplate.getExpire("wax:group-quota:a") shouldBeInRange (1L..86_400L)
            }

            it("전체 한도를 넘으면 새 기기도 거절한다") {
                redisTemplate.opsForValue().set(
                    "wax:group-quota:all",
                    RedisWaxGroupRankingAdapter.CREATIONS_TOTAL.toString(),
                    Duration.ofHours(1),
                )

                adapter.acquireCreation("new") shouldBe false
            }
        }
    })
