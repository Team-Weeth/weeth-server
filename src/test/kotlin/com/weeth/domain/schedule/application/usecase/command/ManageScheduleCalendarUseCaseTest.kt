package com.weeth.domain.schedule.application.usecase.command

import com.weeth.domain.club.domain.repository.ClubReader
import com.weeth.domain.club.domain.service.ClubPermissionPolicy
import com.weeth.domain.club.fixture.ClubTestFixture
import com.weeth.domain.schedule.application.dto.request.ScheduleCalendarCreateRequest
import com.weeth.domain.schedule.application.dto.request.ScheduleCalendarUpdateRequest
import com.weeth.domain.schedule.application.dto.response.CalendarScheduleCountResponse
import com.weeth.domain.schedule.application.exception.CalendarColorDuplicatedException
import com.weeth.domain.schedule.application.exception.CalendarColorNotSelectableException
import com.weeth.domain.schedule.application.exception.CalendarHasSchedulesException
import com.weeth.domain.schedule.application.exception.CalendarLimitExceededException
import com.weeth.domain.schedule.application.exception.CalendarNameDuplicatedException
import com.weeth.domain.schedule.application.exception.CalendarNotFoundException
import com.weeth.domain.schedule.application.exception.SystemCalendarNotEditableException
import com.weeth.domain.schedule.application.mapper.ScheduleCalendarMapper
import com.weeth.domain.schedule.domain.entity.ScheduleCalendar
import com.weeth.domain.schedule.domain.enums.CalendarColor
import com.weeth.domain.schedule.domain.enums.CalendarType
import com.weeth.domain.schedule.domain.repository.EventRepository
import com.weeth.domain.schedule.domain.repository.ScheduleCalendarRepository
import com.weeth.domain.schedule.fixture.ScheduleCalendarTestFixture
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.mockk.Runs
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.data.repository.findByIdOrNull
import java.sql.SQLIntegrityConstraintViolationException

class ManageScheduleCalendarUseCaseTest :
    DescribeSpec({
        val scheduleCalendarRepository = mockk<ScheduleCalendarRepository>()
        val eventRepository = mockk<EventRepository>()
        val clubReader = mockk<ClubReader>()
        val clubPermissionPolicy = mockk<ClubPermissionPolicy>(relaxed = true)

        val useCase =
            ManageScheduleCalendarUseCase(
                scheduleCalendarRepository = scheduleCalendarRepository,
                eventRepository = eventRepository,
                clubReader = clubReader,
                clubPermissionPolicy = clubPermissionPolicy,
                scheduleCalendarMapper = ScheduleCalendarMapper(),
            )

        val clubId = 1L
        val userId = 10L
        val club = ClubTestFixture.createClub(id = clubId)

        beforeTest {
            clearMocks(scheduleCalendarRepository, eventRepository, clubReader)
            every { clubReader.getClubById(clubId) } returns club
            every { scheduleCalendarRepository.countByClubIdAndType(clubId, CalendarType.CUSTOM) } returns 2L
            every { scheduleCalendarRepository.existsByClubIdAndName(clubId, any()) } returns false
            every { scheduleCalendarRepository.existsByClubIdAndColor(clubId, any()) } returns false
            every { scheduleCalendarRepository.existsByClubIdAndNameAndIdNot(clubId, any(), any()) } returns false
            every { scheduleCalendarRepository.existsByClubIdAndColorAndIdNot(clubId, any(), any()) } returns false
            every { scheduleCalendarRepository.saveAndFlush(any()) } answers { firstArg() }
            every { scheduleCalendarRepository.flush() } just Runs
            every { scheduleCalendarRepository.delete(any()) } just Runs
            every { eventRepository.deleteAllByCalendarId(any()) } just Runs
        }

        describe("create") {
            it("이름 앞뒤 공백을 지우고 커스텀 캘린더를 만든다") {
                val saved = slot<ScheduleCalendar>()
                every { scheduleCalendarRepository.saveAndFlush(capture(saved)) } answers { firstArg() }

                val response =
                    useCase.create(
                        clubId,
                        ScheduleCalendarCreateRequest(" 홍보부 ", CalendarColor.PINK),
                        userId,
                    )

                saved.captured.name shouldBe "홍보부"
                saved.captured.type shouldBe CalendarType.CUSTOM
                response.scheduleCount shouldBe 0L
            }

            it("커스텀 캘린더가 이미 6개면 만들 수 없다") {
                every { scheduleCalendarRepository.countByClubIdAndType(clubId, CalendarType.CUSTOM) } returns 6L

                shouldThrow<CalendarLimitExceededException> {
                    useCase.create(clubId, ScheduleCalendarCreateRequest("학술부", CalendarColor.PINK), userId)
                }
            }

            it("같은 이름의 캘린더가 있으면 만들 수 없다") {
                every { scheduleCalendarRepository.existsByClubIdAndName(clubId, "홍보부") } returns true

                shouldThrow<CalendarNameDuplicatedException> {
                    useCase.create(clubId, ScheduleCalendarCreateRequest("홍보부", CalendarColor.PINK), userId)
                }
            }

            it("다른 캘린더가 쓰는 색이면 만들 수 없다") {
                every { scheduleCalendarRepository.existsByClubIdAndColor(clubId, CalendarColor.PINK) } returns true

                shouldThrow<CalendarColorDuplicatedException> {
                    useCase.create(clubId, ScheduleCalendarCreateRequest("홍보부", CalendarColor.PINK), userId)
                }
            }

            it("기본 캘린더 전용 색은 고를 수 없다") {
                shouldThrow<CalendarColorNotSelectableException> {
                    useCase.create(clubId, ScheduleCalendarCreateRequest("홍보부", CalendarColor.PRIMARY), userId)
                }
            }

            it("동시에 같은 색이 먼저 저장되면 유니크 제약 위반을 색 중복 에러로 바꾼다") {
                every { scheduleCalendarRepository.saveAndFlush(any()) } throws
                    DataIntegrityViolationException(
                        "duplicate",
                        SQLIntegrityConstraintViolationException(
                            "Duplicate entry '1-PINK' for key 'schedule_calendar.uk_schedule_calendar_color'",
                        ),
                    )

                shouldThrow<CalendarColorDuplicatedException> {
                    useCase.create(clubId, ScheduleCalendarCreateRequest("홍보부", CalendarColor.PINK), userId)
                }
            }
        }

        describe("update") {
            it("보낸 값만 바꾸고 일정 수와 함께 돌려준다") {
                val calendar = ScheduleCalendarTestFixture.createCalendar(id = 115L, club = club, name = "홍보부")
                every { scheduleCalendarRepository.findByIdOrNull(115L) } returns calendar
                every { eventRepository.countByCalendarId(115L) } returns 12L

                val response = useCase.update(clubId, 115L, ScheduleCalendarUpdateRequest(name = "홍보·SNS부"), userId)

                response.name shouldBe "홍보·SNS부"
                response.color shouldBe CalendarColor.PINK
                response.scheduleCount shouldBe 12L
            }

            it("기본 캘린더는 수정할 수 없다") {
                every { scheduleCalendarRepository.findByIdOrNull(101L) } returns
                    ScheduleCalendarTestFixture.createDefaultCalendar(id = 101L, club = club)

                shouldThrow<SystemCalendarNotEditableException> {
                    useCase.update(clubId, 101L, ScheduleCalendarUpdateRequest(name = "전체"), userId)
                }
            }

            it("다른 동아리의 캘린더면 찾을 수 없다고 응답한다") {
                val otherClub = ClubTestFixture.createClub(id = 2L)
                every { scheduleCalendarRepository.findByIdOrNull(200L) } returns
                    ScheduleCalendarTestFixture.createCalendar(id = 200L, club = otherClub)

                shouldThrow<CalendarNotFoundException> {
                    useCase.update(clubId, 200L, ScheduleCalendarUpdateRequest(name = "홍보부"), userId)
                }
            }

            it("다른 캘린더가 쓰는 색으로는 바꿀 수 없다") {
                every { scheduleCalendarRepository.findByIdOrNull(115L) } returns
                    ScheduleCalendarTestFixture.createCalendar(id = 115L, club = club)
                every {
                    scheduleCalendarRepository.existsByClubIdAndColorAndIdNot(
                        clubId,
                        CalendarColor.GREEN,
                        115L,
                    )
                } returns
                    true

                shouldThrow<CalendarColorDuplicatedException> {
                    useCase.update(clubId, 115L, ScheduleCalendarUpdateRequest(color = CalendarColor.GREEN), userId)
                }
            }
        }

        describe("delete") {
            val calendar = ScheduleCalendarTestFixture.createCalendar(id = 115L, club = club)

            beforeTest { every { scheduleCalendarRepository.findByIdOrNull(115L) } returns calendar }

            it("일정이 없으면 바로 삭제한다") {
                every { eventRepository.countByCalendarId(115L) } returns 0L

                useCase.delete(clubId, 115L, deleteSchedules = false, userId = userId)

                verify(exactly = 0) { eventRepository.deleteAllByCalendarId(any()) }
                verify(exactly = 1) { scheduleCalendarRepository.delete(calendar) }
            }

            it("일정이 남아 있는데 deleteSchedules가 없으면 남은 일정 수와 함께 거부한다") {
                every { eventRepository.countByCalendarId(115L) } returns 12L

                val exception =
                    shouldThrow<CalendarHasSchedulesException> {
                        useCase.delete(clubId, 115L, deleteSchedules = false, userId = userId)
                    }

                exception.data shouldBe CalendarScheduleCountResponse(12L)
                verify(exactly = 0) { scheduleCalendarRepository.delete(any()) }
            }

            it("deleteSchedules=true면 일정까지 지운다") {
                every { eventRepository.countByCalendarId(115L) } returns 12L

                useCase.delete(clubId, 115L, deleteSchedules = true, userId = userId)

                verify(exactly = 1) { eventRepository.deleteAllByCalendarId(115L) }
                verify(exactly = 1) { scheduleCalendarRepository.delete(calendar) }
            }

            it("세션 캘린더는 삭제할 수 없다") {
                every { scheduleCalendarRepository.findByIdOrNull(102L) } returns
                    ScheduleCalendarTestFixture.createSessionCalendar(id = 102L, club = club)

                shouldThrow<SystemCalendarNotEditableException> {
                    useCase.delete(clubId, 102L, deleteSchedules = true, userId = userId)
                }
            }
        }
    })
