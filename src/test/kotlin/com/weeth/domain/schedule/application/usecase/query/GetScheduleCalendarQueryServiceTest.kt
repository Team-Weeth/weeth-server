package com.weeth.domain.schedule.application.usecase.query

import com.weeth.domain.club.domain.service.ClubMemberPolicy
import com.weeth.domain.club.fixture.ClubTestFixture
import com.weeth.domain.schedule.application.mapper.ScheduleCalendarMapper
import com.weeth.domain.schedule.domain.enums.CalendarColor
import com.weeth.domain.schedule.domain.repository.CalendarEventCount
import com.weeth.domain.schedule.domain.repository.EventRepository
import com.weeth.domain.schedule.domain.repository.ScheduleCalendarRepository
import com.weeth.domain.schedule.fixture.ScheduleCalendarTestFixture
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk

class GetScheduleCalendarQueryServiceTest :
    DescribeSpec({
        val scheduleCalendarRepository = mockk<ScheduleCalendarRepository>()
        val eventRepository = mockk<EventRepository>()
        val clubMemberPolicy = mockk<ClubMemberPolicy>(relaxed = true)
        val queryService =
            GetScheduleCalendarQueryService(
                scheduleCalendarRepository = scheduleCalendarRepository,
                eventRepository = eventRepository,
                clubMemberPolicy = clubMemberPolicy,
                scheduleCalendarMapper = ScheduleCalendarMapper(),
            )

        val clubId = 1L
        val club = ClubTestFixture.createClub(id = clubId)

        describe("findAll") {
            it("캘린더 → 세션 → 커스텀(만든 순서)으로 정렬하고 일정 수는 커스텀에만 채운다") {
                every { scheduleCalendarRepository.findAllByClubId(clubId) } returns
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
                every { eventRepository.countByClubIdGroupByCalendar(clubId) } returns
                    listOf(CalendarEventCount(101L, 8L), CalendarEventCount(115L, 12L))

                val result = queryService.findAll(clubId, userId = 10L)

                result.map { it.id } shouldBe listOf(101L, 102L, 115L, 116L)
                result.map { it.scheduleCount } shouldBe listOf(null, null, 12L, 0L)
            }
        }
    })
