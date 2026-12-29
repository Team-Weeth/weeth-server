package com.weeth.domain.schedule.application.usecase.command

import com.weeth.domain.cardinal.domain.repository.CardinalReader
import com.weeth.domain.cardinal.fixture.CardinalTestFixture
import com.weeth.domain.club.domain.repository.ClubReader
import com.weeth.domain.club.domain.service.ClubPermissionPolicy
import com.weeth.domain.club.fixture.ClubTestFixture
import com.weeth.domain.schedule.application.dto.request.ScheduleSaveRequest
import com.weeth.domain.schedule.application.dto.request.ScheduleUpdateRequest
import com.weeth.domain.schedule.application.event.EventCreatedEvent
import com.weeth.domain.schedule.application.exception.CalendarNotFoundException
import com.weeth.domain.schedule.application.exception.SessionCalendarNotAssignableException
import com.weeth.domain.schedule.application.mapper.EventMapper
import com.weeth.domain.schedule.domain.entity.Event
import com.weeth.domain.schedule.domain.enums.CalendarType
import com.weeth.domain.schedule.domain.repository.EventRepository
import com.weeth.domain.schedule.domain.repository.ScheduleCalendarRepository
import com.weeth.domain.schedule.fixture.ScheduleCalendarTestFixture
import com.weeth.domain.schedule.fixture.ScheduleTestFixture
import com.weeth.domain.user.domain.repository.UserReader
import com.weeth.domain.user.fixture.UserTestFixture
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.springframework.context.ApplicationEventPublisher
import org.springframework.data.repository.findByIdOrNull
import java.time.LocalDateTime

class ManageEventUseCaseTest :
    DescribeSpec({
        val eventRepository = mockk<EventRepository>()
        val scheduleCalendarRepository = mockk<ScheduleCalendarRepository>()
        val userReader = mockk<UserReader>()
        val cardinalReader = mockk<CardinalReader>()
        val clubReader = mockk<ClubReader>()
        val clubPermissionPolicy = mockk<ClubPermissionPolicy>(relaxed = true)
        val eventPublisher = mockk<ApplicationEventPublisher>(relaxed = true)

        val useCase =
            ManageEventUseCase(
                eventRepository = eventRepository,
                scheduleCalendarRepository = scheduleCalendarRepository,
                userReader = userReader,
                cardinalReader = cardinalReader,
                eventMapper = EventMapper(),
                clubReader = clubReader,
                clubPermissionPolicy = clubPermissionPolicy,
                eventPublisher = eventPublisher,
            )

        val clubId = 1L
        val userId = 10L
        val club = ClubTestFixture.createClub(id = clubId)
        val defaultCalendar = ScheduleCalendarTestFixture.createDefaultCalendar(id = 101L, club = club)
        val promotionCalendar = ScheduleCalendarTestFixture.createCalendar(id = 115L, club = club)
        val request =
            ScheduleSaveRequest(
                title = "MT",
                cardinal = 1,
                start = LocalDateTime.of(2026, 3, 25, 10, 0),
                end = LocalDateTime.of(2026, 3, 25, 12, 0),
            )

        beforeTest {
            clearMocks(
                eventRepository,
                scheduleCalendarRepository,
                userReader,
                cardinalReader,
                clubReader,
                eventPublisher,
            )
            every { clubReader.getClubById(clubId) } returns club
            every { userReader.getById(userId) } returns UserTestFixture.createActiveUser1()
            every { cardinalReader.findByClubIdAndCardinalNumber(clubId, 1) } returns
                CardinalTestFixture.createCardinal(cardinalNumber = 1, club = club)
            every { scheduleCalendarRepository.findByClubIdAndType(clubId, CalendarType.DEFAULT) } returns
                defaultCalendar
        }

        describe("create") {
            it("캘린더를 지정하지 않으면 동아리의 기본 캘린더에 넣는다") {
                val eventSlot = slot<Event>()
                every { eventRepository.save(capture(eventSlot)) } answers { firstArg() }

                useCase.create(clubId, request, userId)

                eventSlot.captured.calendar shouldBe defaultCalendar
                verify(exactly = 1) {
                    eventPublisher.publishEvent(match<EventCreatedEvent> { it.eventId == eventSlot.captured.id })
                }
            }

            it("지정한 캘린더에 넣는다") {
                val eventSlot = slot<Event>()
                every { scheduleCalendarRepository.findByIdOrNull(115L) } returns promotionCalendar
                every { eventRepository.save(capture(eventSlot)) } answers { firstArg() }

                useCase.create(clubId, request.copy(calendarId = 115L), userId)

                eventSlot.captured.calendar shouldBe promotionCalendar
                verify(exactly = 1) {
                    eventPublisher.publishEvent(match<EventCreatedEvent> { it.eventId == eventSlot.captured.id })
                }
            }

            it("세션 캘린더는 지정할 수 없다") {
                every { scheduleCalendarRepository.findByIdOrNull(102L) } returns
                    ScheduleCalendarTestFixture.createSessionCalendar(id = 102L, club = club)

                shouldThrow<SessionCalendarNotAssignableException> {
                    useCase.create(clubId, request.copy(calendarId = 102L), userId)
                }
                verify(exactly = 0) { eventPublisher.publishEvent(any<EventCreatedEvent>()) }
            }

            it("다른 동아리의 캘린더는 찾을 수 없다고 응답한다") {
                every { scheduleCalendarRepository.findByIdOrNull(200L) } returns
                    ScheduleCalendarTestFixture.createCalendar(id = 200L, club = ClubTestFixture.createClub(id = 2L))

                shouldThrow<CalendarNotFoundException> {
                    useCase.create(clubId, request.copy(calendarId = 200L), userId)
                }
                verify(exactly = 0) { eventPublisher.publishEvent(any<EventCreatedEvent>()) }
            }
        }

        describe("update") {
            val updateRequest =
                ScheduleUpdateRequest(title = null, content = null, location = null, start = null, end = null)

            it("calendarId를 보내면 그 캘린더로 옮긴다") {
                val event = ScheduleTestFixture.createEvent(id = 31L, club = club, calendar = defaultCalendar)
                every { eventRepository.findByIdOrNull(31L) } returns event
                every { scheduleCalendarRepository.findByIdOrNull(115L) } returns promotionCalendar

                useCase.update(clubId, 31L, updateRequest.copy(calendarId = 115L), userId)

                event.calendar shouldBe promotionCalendar
            }

            it("calendarId를 보내지 않으면 캘린더를 그대로 둔다") {
                val event = ScheduleTestFixture.createEvent(id = 31L, club = club, calendar = promotionCalendar)
                every { eventRepository.findByIdOrNull(31L) } returns event

                useCase.update(clubId, 31L, updateRequest.copy(title = "MT 2차"), userId)

                event.calendar shouldBe promotionCalendar
                event.title shouldBe "MT 2차"
            }
        }
    })
