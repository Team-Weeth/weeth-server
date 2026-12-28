package com.weeth.domain.schedule.application.usecase.command

import com.weeth.domain.cardinal.domain.repository.CardinalReader
import com.weeth.domain.cardinal.fixture.CardinalTestFixture
import com.weeth.domain.club.domain.repository.ClubReader
import com.weeth.domain.club.domain.service.ClubPermissionPolicy
import com.weeth.domain.club.fixture.ClubTestFixture
import com.weeth.domain.schedule.application.dto.request.ScheduleSaveRequest
import com.weeth.domain.schedule.application.mapper.EventMapper
import com.weeth.domain.schedule.domain.entity.Event
import com.weeth.domain.schedule.domain.enums.CalendarType
import com.weeth.domain.schedule.domain.repository.EventRepository
import com.weeth.domain.schedule.domain.repository.ScheduleCalendarRepository
import com.weeth.domain.schedule.fixture.ScheduleCalendarTestFixture
import com.weeth.domain.user.domain.repository.UserReader
import com.weeth.domain.user.fixture.UserTestFixture
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import java.time.LocalDateTime

class ManageEventUseCaseTest :
    DescribeSpec({
        val eventRepository = mockk<EventRepository>()
        val scheduleCalendarRepository = mockk<ScheduleCalendarRepository>()
        val userReader = mockk<UserReader>()
        val cardinalReader = mockk<CardinalReader>()
        val clubReader = mockk<ClubReader>()
        val clubPermissionPolicy = mockk<ClubPermissionPolicy>(relaxed = true)

        val useCase =
            ManageEventUseCase(
                eventRepository = eventRepository,
                scheduleCalendarRepository = scheduleCalendarRepository,
                userReader = userReader,
                cardinalReader = cardinalReader,
                eventMapper = EventMapper(),
                clubReader = clubReader,
                clubPermissionPolicy = clubPermissionPolicy,
            )

        val clubId = 1L
        val userId = 10L
        val club = ClubTestFixture.createClub(id = clubId)
        val defaultCalendar = ScheduleCalendarTestFixture.createDefaultCalendar(id = 101L, club = club)
        val request =
            ScheduleSaveRequest(
                title = "MT",
                cardinal = 1,
                start = LocalDateTime.of(2026, 3, 25, 10, 0),
                end = LocalDateTime.of(2026, 3, 25, 12, 0),
            )

        beforeTest {
            clearMocks(eventRepository, scheduleCalendarRepository, userReader, cardinalReader, clubReader)
            every { clubReader.getClubById(clubId) } returns club
            every { userReader.getById(userId) } returns UserTestFixture.createActiveUser1()
            every { cardinalReader.findByClubIdAndCardinalNumber(clubId, 1) } returns
                CardinalTestFixture.createCardinal(cardinalNumber = 1, club = club)
            every { scheduleCalendarRepository.findByClubIdAndType(clubId, CalendarType.DEFAULT) } returns
                defaultCalendar
        }

        describe("create") {
            it("일정을 동아리의 기본 캘린더에 넣는다") {
                val eventSlot = slot<Event>()
                every { eventRepository.save(capture(eventSlot)) } answers { firstArg() }

                useCase.create(clubId, request, userId)

                eventSlot.captured.calendar shouldBe defaultCalendar
            }

            it("기본 캘린더가 없는 동아리면 캘린더를 비워 둔다") {
                val eventSlot = slot<Event>()
                every { scheduleCalendarRepository.findByClubIdAndType(clubId, CalendarType.DEFAULT) } returns null
                every { eventRepository.save(capture(eventSlot)) } answers { firstArg() }

                useCase.create(clubId, request, userId)

                eventSlot.captured.calendar shouldBe null
            }
        }
    })
