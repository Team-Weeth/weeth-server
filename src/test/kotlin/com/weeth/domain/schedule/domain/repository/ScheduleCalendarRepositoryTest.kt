package com.weeth.domain.schedule.domain.repository

import com.weeth.config.TestContainersConfig
import com.weeth.domain.club.domain.repository.ClubRepository
import com.weeth.domain.club.fixture.ClubTestFixture
import com.weeth.domain.schedule.domain.entity.ScheduleCalendar
import com.weeth.domain.schedule.domain.enums.CalendarColor
import com.weeth.domain.schedule.fixture.ScheduleTestFixture
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest
import org.springframework.context.annotation.Import
import org.springframework.dao.DataIntegrityViolationException

@DataJpaTest
@Import(TestContainersConfig::class)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class ScheduleCalendarRepositoryTest(
    private val scheduleCalendarRepository: ScheduleCalendarRepository,
    private val eventRepository: EventRepository,
    private val clubRepository: ClubRepository,
) : StringSpec({

        "캘린더별 일반 일정 수를 동아리 단위로 센다" {
            val club = clubRepository.save(ClubTestFixture.createClub(name = "캘린더 테스트 1", code = "CAL001"))
            val (defaultCalendar, _) = scheduleCalendarRepository.saveAll(ScheduleCalendar.defaultsFor(club))
            val promotion =
                scheduleCalendarRepository.save(ScheduleCalendar.createCustom(club, "홍보부", CalendarColor.PINK, 0))
            eventRepository.saveAll(
                listOf(
                    ScheduleTestFixture.createEvent(club = club, calendar = defaultCalendar),
                    ScheduleTestFixture.createEvent(club = club, calendar = promotion, cardinal = 1),
                    ScheduleTestFixture.createEvent(club = club, calendar = promotion, cardinal = 2),
                    ScheduleTestFixture.createEvent(club = club, calendar = null),
                ),
            )

            val counts = eventRepository.countByClubIdGroupByCalendar(club.id)

            counts shouldContainExactlyInAnyOrder
                listOf(CalendarEventCount(defaultCalendar.id, 1L), CalendarEventCount(promotion.id, 2L))
            eventRepository.countByCalendarId(promotion.id) shouldBe 2L
        }

        "캘린더의 일정만 골라서 지운다" {
            val club = clubRepository.save(ClubTestFixture.createClub(name = "캘린더 테스트 2", code = "CAL002"))
            val (defaultCalendar, _) = scheduleCalendarRepository.saveAll(ScheduleCalendar.defaultsFor(club))
            val promotion =
                scheduleCalendarRepository.save(ScheduleCalendar.createCustom(club, "홍보부", CalendarColor.PINK, 0))
            eventRepository.saveAll(
                listOf(
                    ScheduleTestFixture.createEvent(club = club, calendar = defaultCalendar),
                    ScheduleTestFixture.createEvent(club = club, calendar = promotion),
                ),
            )

            eventRepository.deleteAllByCalendarId(promotion.id)

            eventRepository.countByCalendarId(promotion.id) shouldBe 0L
            eventRepository.countByCalendarId(defaultCalendar.id) shouldBe 1L
        }

        "같은 동아리에 같은 색 캘린더는 저장할 수 없다" {
            val club = clubRepository.save(ClubTestFixture.createClub(name = "캘린더 테스트 3", code = "CAL003"))
            scheduleCalendarRepository.saveAndFlush(ScheduleCalendar.createCustom(club, "홍보부", CalendarColor.PINK, 0))

            val exception =
                shouldThrow<DataIntegrityViolationException> {
                    scheduleCalendarRepository.saveAndFlush(
                        ScheduleCalendar.createCustom(club, "기획부", CalendarColor.PINK, 1),
                    )
                }

            // UseCase가 제약 이름으로 이름·색 중복을 구분하므로 MySQL 메시지에 제약 이름이 들어 있어야 한다
            exception.mostSpecificCause.message.orEmpty() shouldContain "uk_schedule_calendar_color"
        }
    })
