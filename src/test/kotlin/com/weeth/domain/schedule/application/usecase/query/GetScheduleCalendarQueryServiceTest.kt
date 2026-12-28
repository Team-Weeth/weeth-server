package com.weeth.domain.schedule.application.usecase.query

import com.weeth.domain.club.application.exception.NotClubAdminException
import com.weeth.domain.club.domain.service.ClubMemberPolicy
import com.weeth.domain.club.domain.service.ClubPermissionPolicy
import com.weeth.domain.club.fixture.ClubTestFixture
import com.weeth.domain.schedule.application.mapper.ScheduleCalendarMapper
import com.weeth.domain.schedule.domain.enums.CalendarColor
import com.weeth.domain.schedule.domain.repository.CalendarEventCount
import com.weeth.domain.schedule.domain.repository.EventRepository
import com.weeth.domain.schedule.domain.repository.ScheduleCalendarRepository
import com.weeth.domain.schedule.fixture.ScheduleCalendarTestFixture
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify

class GetScheduleCalendarQueryServiceTest :
    DescribeSpec({
        val scheduleCalendarRepository = mockk<ScheduleCalendarRepository>()
        val eventRepository = mockk<EventRepository>()
        val clubMemberPolicy = mockk<ClubMemberPolicy>(relaxed = true)
        val clubPermissionPolicy = mockk<ClubPermissionPolicy>()
        val queryService =
            GetScheduleCalendarQueryService(
                scheduleCalendarRepository = scheduleCalendarRepository,
                eventRepository = eventRepository,
                clubMemberPolicy = clubMemberPolicy,
                clubPermissionPolicy = clubPermissionPolicy,
                scheduleCalendarMapper = ScheduleCalendarMapper(),
            )

        val clubId = 1L
        val club = ClubTestFixture.createClub(id = clubId)

        val calendars =
            listOf(
                ScheduleCalendarTestFixture.createCalendar(
                    id = 116L,
                    club = club,
                    name = "기획부",
                    color = CalendarColor.GREEN,
                ),
                ScheduleCalendarTestFixture.createSessionCalendar(id = 102L, club = club),
                ScheduleCalendarTestFixture.createCalendar(
                    id = 115L,
                    club = club,
                    name = "홍보부",
                    color = CalendarColor.PINK,
                ),
                ScheduleCalendarTestFixture.createDefaultCalendar(id = 101L, club = club),
            )

        beforeTest {
            clearMocks(scheduleCalendarRepository, eventRepository, clubPermissionPolicy)
            every { scheduleCalendarRepository.findAllByClubId(clubId) } returns calendars
        }

        describe("findAll") {
            it("캘린더 → 세션 → 커스텀(만든 순서)으로 정렬하고 일정 수는 세지 않는다") {
                val result = queryService.findAll(clubId, userId = 10L)

                result.map { it.id } shouldBe listOf(101L, 102L, 115L, 116L)
                verify(exactly = 0) { eventRepository.countByClubIdGroupByCalendar(any()) }
            }
        }

        describe("findAllByAdmin") {
            it("같은 순서로 정렬하고 일정 수는 커스텀에만 채운다") {
                every { clubPermissionPolicy.requireAdmin(clubId, 10L) } returns mockk()
                every { eventRepository.countByClubIdGroupByCalendar(clubId) } returns
                    listOf(CalendarEventCount(101L, 8L), CalendarEventCount(115L, 12L))

                val result = queryService.findAllByAdmin(clubId, userId = 10L)

                result.map { it.id } shouldBe listOf(101L, 102L, 115L, 116L)
                result.map { it.scheduleCount } shouldBe listOf(null, null, 12L, 0L)
            }

            it("운영진이 아니면 조회할 수 없다") {
                every { clubPermissionPolicy.requireAdmin(clubId, 20L) } throws NotClubAdminException()

                shouldThrow<NotClubAdminException> { queryService.findAllByAdmin(clubId, userId = 20L) }
                verify(exactly = 0) { eventRepository.countByClubIdGroupByCalendar(any()) }
            }
        }
    })
