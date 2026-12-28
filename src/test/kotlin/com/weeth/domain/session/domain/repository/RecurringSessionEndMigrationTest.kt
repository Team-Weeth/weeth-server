package com.weeth.domain.session.domain.repository

import com.weeth.config.TestContainersConfig
import com.weeth.domain.club.domain.entity.Club
import com.weeth.domain.club.domain.repository.ClubRepository
import com.weeth.domain.club.fixture.ClubTestFixture
import com.weeth.domain.session.domain.entity.Session
import com.weeth.domain.session.domain.entity.SessionGroup
import com.weeth.domain.session.domain.enums.RecurrenceType
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import jakarta.persistence.EntityManager
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest
import org.springframework.context.annotation.Import
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

private const val MIGRATION_PATH = "src/main/resources/db/migration/V29__fix_recurring_session_end.sql"

@DataJpaTest
@Import(TestContainersConfig::class)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class RecurringSessionEndMigrationTest(
    private val sessionRepository: SessionRepository,
    private val sessionGroupRepository: SessionGroupRepository,
    private val clubRepository: ClubRepository,
    private val entityManager: EntityManager,
) : DescribeSpec({

        fun save(
            club: Club,
            start: LocalDateTime,
            end: LocalDateTime,
            group: SessionGroup?,
        ): Long =
            sessionRepository
                .save(
                    Session.create(
                        club = club,
                        title = "정기모임",
                        content = null,
                        location = null,
                        cardinal = 1,
                        start = start,
                        end = end,
                        user = null,
                        calendarId = 1L,
                        sessionGroup = group,
                    ),
                ).id

        fun saveGroup(type: RecurrenceType): SessionGroup =
            sessionGroupRepository.save(
                SessionGroup(
                    title = "정기모임",
                    recurrenceType = type,
                    recurrenceEndDate = LocalDate.of(2027, 1, 15),
                    cardinal = 1,
                    startTime = LocalTime.of(14, 0),
                    endTime = LocalTime.of(16, 0),
                ),
            )

        describe("V29 반복 회차 종료 보정") {
            it("기간이 반복 주기 이상인 회차만 시작 이후 처음 돌아오는 종료 시각으로 바꾼다") {
                val club = clubRepository.save(ClubTestFixture.createClub())
                val weekly = saveGroup(RecurrenceType.WEEKLY)
                val daily = saveGroup(RecurrenceType.DAILY)
                val monthly = saveGroup(RecurrenceType.MONTHLY)
                val first = LocalDateTime.of(2026, 12, 18, 14, 0)
                val broken = save(club, first, LocalDateTime.of(2027, 1, 15, 16, 0), weekly)
                val brokenOvernight = save(club, first.plusDays(7), LocalDateTime.of(2027, 1, 22, 2, 0), weekly)
                val brokenSameTime = save(club, first.plusDays(14), first.plusDays(42), weekly)
                val normal = save(club, first.plusDays(21), first.plusDays(21).plusHours(2), weekly)
                val normalOvernight = save(club, first.plusDays(28), first.plusDays(28).plusHours(12), weekly)
                val weeklyTwoDays = save(club, first.plusDays(35), first.plusDays(36).plusHours(2), weekly)
                val dailyTwoDays = save(club, first, first.plusDays(1).plusHours(2), daily)
                val monthlyThreeWeeks = save(club, first, first.plusWeeks(3), monthly)
                // 2/15~3/15 요청의 28일 2시간이 회차마다 더해진 경우. 3월 회차는 다음 달 시작 전에 끝나도 보정 대상
                val february = LocalDateTime.of(2027, 2, 15, 14, 0)
                val brokenFebruary = save(club, february, february.plusDays(28).plusHours(2), monthly)
                val brokenMarch =
                    save(club, february.plusMonths(1), february.plusMonths(1).plusDays(28).plusHours(2), monthly)
                val healthyDaily = saveGroup(RecurrenceType.DAILY)
                save(club, first, first.plusHours(2), healthyDaily)
                val editedAlone = save(club, first.plusDays(1), first.plusDays(2).plusHours(2), healthyDaily)
                val singleMultiDay = save(club, first, first.plusDays(3), null)
                entityManager.flush()

                val sql = Files.readString(Path.of(MIGRATION_PATH))
                entityManager.createNativeQuery(sql).executeUpdate()
                entityManager.clear()

                fun endOf(id: Long): LocalDateTime = sessionRepository.getById(id).end

                endOf(broken) shouldBe LocalDateTime.of(2026, 12, 18, 16, 0)
                endOf(brokenOvernight) shouldBe LocalDateTime.of(2026, 12, 26, 2, 0)
                endOf(brokenSameTime) shouldBe first.plusDays(15)
                endOf(normal) shouldBe first.plusDays(21).plusHours(2)
                endOf(normalOvernight) shouldBe first.plusDays(28).plusHours(12)
                endOf(weeklyTwoDays) shouldBe first.plusDays(36).plusHours(2)
                endOf(dailyTwoDays) shouldBe first.plusHours(2)
                endOf(monthlyThreeWeeks) shouldBe first.plusWeeks(3)
                endOf(brokenFebruary) shouldBe february.plusHours(2)
                endOf(brokenMarch) shouldBe february.plusMonths(1).plusHours(2)
                endOf(editedAlone) shouldBe first.plusDays(2).plusHours(2)
                endOf(singleMultiDay) shouldBe first.plusDays(3)
            }
        }
    })
