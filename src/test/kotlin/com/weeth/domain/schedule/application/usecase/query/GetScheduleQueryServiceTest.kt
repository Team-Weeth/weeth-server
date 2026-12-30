package com.weeth.domain.schedule.application.usecase.query

import com.weeth.domain.attendance.domain.repository.AttendanceReader
import com.weeth.domain.attendance.fixture.AttendanceTestFixture
import com.weeth.domain.club.application.exception.NotClubAdminException
import com.weeth.domain.club.domain.repository.ClubMemberReader
import com.weeth.domain.club.domain.service.ClubMemberPolicy
import com.weeth.domain.club.domain.service.ClubPermissionPolicy
import com.weeth.domain.club.fixture.ClubMemberTestFixture
import com.weeth.domain.club.fixture.ClubTestFixture
import com.weeth.domain.schedule.application.dto.response.AdminScheduleDetailResponse
import com.weeth.domain.schedule.application.dto.response.EventResponse
import com.weeth.domain.schedule.application.dto.response.ScheduleAttendanceStatus
import com.weeth.domain.schedule.application.dto.response.ScheduleDetailResponse
import com.weeth.domain.schedule.application.dto.response.ScheduleResponse
import com.weeth.domain.schedule.application.exception.EventNotFoundException
import com.weeth.domain.schedule.application.mapper.EventMapper
import com.weeth.domain.schedule.application.mapper.ScheduleMapper
import com.weeth.domain.schedule.domain.enums.Type
import com.weeth.domain.schedule.domain.repository.EventRepository
import com.weeth.domain.schedule.fixture.ScheduleTestFixture
import com.weeth.domain.session.application.exception.EndBeforeStartException
import com.weeth.domain.session.application.exception.SessionNotFoundException
import com.weeth.domain.session.domain.enums.SessionStatus
import com.weeth.domain.session.domain.repository.SessionReader
import com.weeth.domain.session.fixture.SessionTestFixture
import com.weeth.domain.user.fixture.UserTestFixture
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.springframework.data.repository.findByIdOrNull
import java.time.LocalDateTime

class GetScheduleQueryServiceTest :
    DescribeSpec({
        val eventRepository = mockk<EventRepository>()
        val sessionReader = mockk<SessionReader>()
        val attendanceReader = mockk<AttendanceReader>()
        val clubMemberReader = mockk<ClubMemberReader>()
        val clubMemberPolicy = mockk<ClubMemberPolicy>(relaxed = true)
        val clubPermissionPolicy = mockk<ClubPermissionPolicy>(relaxed = true)
        val scheduleMapper = mockk<ScheduleMapper>()
        val eventMapper = mockk<EventMapper>()
        val queryService =
            GetScheduleQueryService(
                eventRepository,
                sessionReader,
                attendanceReader,
                clubMemberReader,
                clubMemberPolicy,
                clubPermissionPolicy,
                scheduleMapper,
                eventMapper,
            )

        val clubId = 1L
        val userId = 10L
        val cardinal = 7
        val start = LocalDateTime.of(2026, 12, 1, 0, 0)
        val end = LocalDateTime.of(2026, 12, 31, 23, 59, 59)

        beforeTest {
            clearMocks(eventRepository, sessionReader, attendanceReader, clubMemberReader, scheduleMapper)
        }

        describe("findMonthly") {
            it("이벤트와 세션을 시작 시간 순으로 합쳐서 반환한다") {
                val event =
                    ScheduleTestFixture.createEvent(
                        id = 1L,
                        cardinal = cardinal,
                        start = LocalDateTime.of(2026, 12, 10, 10, 0),
                        end = LocalDateTime.of(2026, 12, 10, 12, 0),
                    )
                val session =
                    SessionTestFixture.createSession(
                        id = 2L,
                        cardinal = cardinal,
                        start = LocalDateTime.of(2026, 12, 5, 14, 0),
                        end = LocalDateTime.of(2026, 12, 5, 16, 0),
                    )
                val eventResponse =
                    ScheduleResponse(
                        id = 1L,
                        title = "Test Event",
                        start = event.start,
                        end = event.end,
                        type = Type.EVENT,
                        calendarId = 1L,
                        location = "Test Location",
                        cardinal = cardinal,
                    )
                val sessionResponse =
                    ScheduleResponse(
                        id = 2L,
                        title = "Test Session",
                        start = session.start,
                        end = session.end,
                        type = Type.SESSION,
                        calendarId = 1L,
                        location = "Test Location",
                        cardinal = cardinal,
                    )

                every { eventRepository.findByClubIdAndCardinalAndDateRange(clubId, cardinal, start, end) } returns
                    listOf(event)
                every { sessionReader.findAllByClubIdAndCardinalAndStartBetween(clubId, cardinal, start, end) } returns
                    listOf(session)
                every { scheduleMapper.toResponse(event) } returns eventResponse
                every { scheduleMapper.toResponse(session) } returns sessionResponse

                // 세션(12/5)이 이벤트(12/10)보다 앞에 와야 함
                queryService.findMonthly(clubId, userId, cardinal, start, end) shouldBe
                    listOf(sessionResponse, eventResponse)
            }

            it("이벤트만 있으면 이벤트만 반환한다") {
                val event = ScheduleTestFixture.createEvent(id = 1L, cardinal = cardinal)
                val eventResponse =
                    ScheduleResponse(
                        id = 1L,
                        title = "Test Event",
                        start = event.start,
                        end = event.end,
                        type = Type.EVENT,
                        calendarId = 1L,
                        location = "Test Location",
                        cardinal = cardinal,
                    )

                every { eventRepository.findByClubIdAndCardinalAndDateRange(clubId, cardinal, start, end) } returns
                    listOf(event)
                every { sessionReader.findAllByClubIdAndCardinalAndStartBetween(clubId, cardinal, start, end) } returns
                    emptyList()
                every { scheduleMapper.toResponse(event) } returns eventResponse

                queryService.findMonthly(clubId, userId, cardinal, start, end) shouldBe listOf(eventResponse)
            }

            it("세션만 있으면 세션만 반환한다") {
                val session = SessionTestFixture.createSession(id = 1L, cardinal = cardinal)
                val sessionResponse =
                    ScheduleResponse(
                        id = 1L,
                        title = "Test Session",
                        start = session.start,
                        end = session.end,
                        type = Type.SESSION,
                        calendarId = 1L,
                        location = "Test Location",
                        cardinal = cardinal,
                    )

                every { eventRepository.findByClubIdAndCardinalAndDateRange(clubId, cardinal, start, end) } returns
                    emptyList()
                every { sessionReader.findAllByClubIdAndCardinalAndStartBetween(clubId, cardinal, start, end) } returns
                    listOf(session)
                every { scheduleMapper.toResponse(session) } returns sessionResponse

                queryService.findMonthly(clubId, userId, cardinal, start, end) shouldBe listOf(sessionResponse)
            }

            it("해당 기수의 일정이 없으면 빈 목록을 반환한다") {
                every { eventRepository.findByClubIdAndCardinalAndDateRange(clubId, cardinal, start, end) } returns
                    emptyList()
                every { sessionReader.findAllByClubIdAndCardinalAndStartBetween(clubId, cardinal, start, end) } returns
                    emptyList()

                queryService.findMonthly(clubId, userId, cardinal, start, end) shouldBe emptyList()
            }
        }

        describe("findEvent") {
            it("해당 동아리의 작성자 멤버 기록을 매퍼에 전달한다") {
                val club = ClubTestFixture.createClub(id = clubId)
                val creator = UserTestFixture.createActiveUser1(id = 20L)
                val creatorMember = ClubMemberTestFixture.createActiveMember(id = 5L, club = club, user = creator)
                val event = ScheduleTestFixture.createEvent(id = 1L, club = club, user = creator)
                val response = mockk<EventResponse>()
                every { eventRepository.findByIdOrNull(1L) } returns event
                every { clubMemberReader.findByClubIdAndUserId(clubId, 20L) } returns creatorMember
                every { eventMapper.toResponse(event, creatorMember) } returns response

                queryService.findEvent(clubId, userId, 1L) shouldBe response
            }
        }

        describe("findEventsByAdmin") {
            it("cardinal이 있으면 해당 기수 이벤트만 반환한다") {
                val event = ScheduleTestFixture.createEvent(id = 1L, cardinal = cardinal)
                val eventResponse = mockk<EventResponse>()

                every { eventRepository.findByClubIdAndCardinalAndDateRange(clubId, cardinal, start, end) } returns
                    listOf(event)
                every { eventMapper.toAdminResponse(event) } returns eventResponse

                queryService.findEventsByAdmin(clubId, userId, cardinal, start, end) shouldBe listOf(eventResponse)
            }

            it("cardinal이 null이면 전체 기수 이벤트를 반환한다") {
                val event1 = ScheduleTestFixture.createEvent(id = 1L, cardinal = 6)
                val event2 = ScheduleTestFixture.createEvent(id = 2L, cardinal = 7)
                val response1 = mockk<EventResponse>()
                val response2 = mockk<EventResponse>()

                every { eventRepository.findByClubIdAndDateRange(clubId, start, end) } returns listOf(event1, event2)
                every { eventMapper.toAdminResponse(event1) } returns response1
                every { eventMapper.toAdminResponse(event2) } returns response2

                queryService.findEventsByAdmin(clubId, userId, null, start, end) shouldBe listOf(response1, response2)
            }

            it("일정이 없으면 빈 목록을 반환한다") {
                every { eventRepository.findByClubIdAndCardinalAndDateRange(clubId, cardinal, start, end) } returns
                    emptyList()

                queryService.findEventsByAdmin(clubId, userId, cardinal, start, end) shouldBe emptyList()
            }
        }

        describe("findMonthlyByAdmin") {
            fun responseOf(
                id: Long,
                type: Type,
                startAt: LocalDateTime,
            ) = ScheduleResponse(
                id = id,
                title = "t$id",
                start = startAt,
                end = startAt.plusHours(1),
                type = type,
                calendarId = 1L,
                location = null,
                cardinal = cardinal,
            )

            it("cardinal이 있으면 기수 조건으로 조회하고, 시작 시각순 통합 목록과 타입별 개수를 반환한다") {
                val event1 = ScheduleTestFixture.createEvent(id = 1L, cardinal = cardinal)
                val event2 = ScheduleTestFixture.createEvent(id = 2L, cardinal = cardinal)
                val session = SessionTestFixture.createSession(id = 3L, cardinal = cardinal)
                val e1 = responseOf(1L, Type.EVENT, LocalDateTime.of(2026, 12, 20, 10, 0))
                val e2 = responseOf(2L, Type.EVENT, LocalDateTime.of(2026, 12, 3, 10, 0))
                val s1 = responseOf(3L, Type.SESSION, LocalDateTime.of(2026, 12, 10, 10, 0))

                every { eventRepository.findByClubIdAndCardinalAndDateRange(clubId, cardinal, start, end) } returns
                    listOf(event1, event2)
                every { sessionReader.findAllByClubIdAndCardinalAndStartBetween(clubId, cardinal, start, end) } returns
                    listOf(session)
                every { scheduleMapper.toResponse(event1) } returns e1
                every { scheduleMapper.toResponse(event2) } returns e2
                every { scheduleMapper.toResponse(session) } returns s1

                val result = queryService.findMonthlyByAdmin(clubId, userId, cardinal, start, end)

                result.eventCount shouldBe 2
                result.sessionGroupCount shouldBe 1
                result.schedules shouldBe listOf(e2, s1, e1)
                verify(exactly = 0) { eventRepository.findByClubIdAndDateRange(any(), any(), any()) }
                verify(exactly = 0) { sessionReader.findAllByClubIdAndStartBetween(any(), any(), any()) }
            }

            it("정기모임 개수는 같은 반복 그룹의 회차를 1개로, 단발 정기모임은 각각 1개로 센다") {
                val group = SessionTestFixture.createSessionGroup(id = 10L)
                val sessions =
                    listOf(
                        SessionTestFixture.createSession(id = 1L, sessionGroup = group),
                        SessionTestFixture.createSession(id = 2L, sessionGroup = group),
                        SessionTestFixture.createSession(id = 3L),
                        SessionTestFixture.createSession(id = 4L),
                    )
                every { eventRepository.findByClubIdAndDateRange(clubId, start, end) } returns emptyList()
                every { sessionReader.findAllByClubIdAndStartBetween(clubId, start, end) } returns sessions
                sessions.forEach {
                    every { scheduleMapper.toResponse(it) } returns
                        responseOf(it.id, Type.SESSION, it.start)
                }

                val result = queryService.findMonthlyByAdmin(clubId, userId, null, start, end)

                result.sessionGroupCount shouldBe 3
                result.schedules.size shouldBe 4
            }

            it("cardinal이 없으면 전 기수 조건으로 조회한다") {
                every { eventRepository.findByClubIdAndDateRange(clubId, start, end) } returns emptyList()
                every { sessionReader.findAllByClubIdAndStartBetween(clubId, start, end) } returns emptyList()

                val result = queryService.findMonthlyByAdmin(clubId, userId, null, start, end)

                result.eventCount shouldBe 0
                result.sessionGroupCount shouldBe 0
                result.schedules shouldBe emptyList()
                verify(exactly = 0) { eventRepository.findByClubIdAndCardinalAndDateRange(any(), any(), any(), any()) }
            }

            it("start가 end보다 늦으면 정기모임 목록과 같은 EndBeforeStartException(20308)을 던지고 조회하지 않는다") {
                shouldThrow<EndBeforeStartException> {
                    queryService.findMonthlyByAdmin(clubId, userId, null, end, start)
                }
                verify(exactly = 0) { eventRepository.findByClubIdAndDateRange(any(), any(), any()) }
            }

            it("어드민 권한이 없으면 NotClubAdminException을 던지고 조회하지 않는다") {
                every { clubPermissionPolicy.requireAdmin(clubId, userId) } throws NotClubAdminException()

                shouldThrow<NotClubAdminException> {
                    queryService.findMonthlyByAdmin(clubId, userId, null, start, end)
                }
                verify(exactly = 0) { eventRepository.findByClubIdAndDateRange(any(), any(), any()) }

                clearMocks(clubPermissionPolicy)
            }
        }

        describe("findDetailByAdmin") {
            val club = ClubTestFixture.createClub(id = clubId)
            val member = ClubMemberTestFixture.createActiveMember(club = club)

            it("어드민 권한이 없으면 NotClubAdminException을 던지고 조회하지 않는다") {
                every { clubPermissionPolicy.requireAdmin(clubId, userId) } throws NotClubAdminException()

                shouldThrow<NotClubAdminException> {
                    queryService.findDetailByAdmin(clubId, userId, 1L, Type.EVENT)
                }
                verify(exactly = 0) { eventRepository.findByIdOrNull(any()) }

                clearMocks(clubPermissionPolicy)
            }

            it("EVENT 타입이면 이벤트 어드민 상세를 반환한다") {
                val event = ScheduleTestFixture.createEvent(id = 1L, club = club)
                val mockResponse = mockk<AdminScheduleDetailResponse>()

                every { eventRepository.findByIdOrNull(1L) } returns event
                every { scheduleMapper.toAdminDetailResponse(event, null) } returns mockResponse

                queryService.findDetailByAdmin(clubId, userId, 1L, Type.EVENT) shouldBe mockResponse
                verify { clubPermissionPolicy.requireAdmin(clubId, userId) }
            }

            it("이벤트가 다른 클럽 소속이면 EventNotFoundException을 던진다") {
                val event = ScheduleTestFixture.createEvent(id = 1L, club = ClubTestFixture.createClub(id = 999L))

                every { eventRepository.findByIdOrNull(1L) } returns event

                shouldThrow<EventNotFoundException> {
                    queryService.findDetailByAdmin(clubId, userId, 1L, Type.EVENT)
                }
            }

            it("SESSION 타입이면 출석(ATTEND)한 기록만 매퍼에 전달하고 결석·대기는 제외한다") {
                val session = SessionTestFixture.createSession(id = 1L, club = club)
                val attended = AttendanceTestFixture.createAttendance(session, member).apply { attend() }
                val absent =
                    AttendanceTestFixture
                        .createAttendance(session, ClubMemberTestFixture.createActiveMember(club = club))
                        .apply { absent() }
                val pending =
                    AttendanceTestFixture.createAttendance(
                        session,
                        ClubMemberTestFixture.createActiveMember(club = club),
                    )
                val mockResponse = mockk<AdminScheduleDetailResponse>()

                every { sessionReader.getById(1L) } returns session
                every { attendanceReader.findAllBySession(session) } returns listOf(attended, absent, pending)
                every { scheduleMapper.toAdminDetailResponse(session, null, listOf(attended)) } returns mockResponse

                queryService.findDetailByAdmin(clubId, userId, 1L, Type.SESSION) shouldBe mockResponse
                verify(exactly = 1) { scheduleMapper.toAdminDetailResponse(session, null, listOf(attended)) }
            }

            it("출석 체크 전(시작 10분 전 이전) 세션이면 참석 예정자(PENDING)만 매퍼에 전달하고 결석은 제외한다") {
                val session =
                    SessionTestFixture.createSession(
                        id = 1L,
                        club = club,
                        start = LocalDateTime.now().plusDays(1),
                        end = LocalDateTime.now().plusDays(1).plusHours(2),
                    )
                val pending = AttendanceTestFixture.createAttendance(session, member)
                val absent =
                    AttendanceTestFixture
                        .createAttendance(session, ClubMemberTestFixture.createActiveMember(club = club))
                        .apply { absent() }
                val mockResponse = mockk<AdminScheduleDetailResponse>()

                every { sessionReader.getById(1L) } returns session
                every { attendanceReader.findAllBySession(session) } returns listOf(pending, absent)
                every { scheduleMapper.toAdminDetailResponse(session, null, listOf(pending)) } returns mockResponse

                queryService.findDetailByAdmin(clubId, userId, 1L, Type.SESSION) shouldBe mockResponse
                verify(exactly = 1) { scheduleMapper.toAdminDetailResponse(session, null, listOf(pending)) }
            }

            it("정기모임이 다른 클럽 소속이면 SessionNotFoundException을 던진다") {
                val session = SessionTestFixture.createSession(id = 1L, club = ClubTestFixture.createClub(id = 999L))

                every { sessionReader.getById(1L) } returns session

                shouldThrow<SessionNotFoundException> {
                    queryService.findDetailByAdmin(clubId, userId, 1L, Type.SESSION)
                }
                verify(exactly = 0) { attendanceReader.findAllBySession(any()) }
            }
        }

        describe("주최자 멤버 조회") {
            val club = ClubTestFixture.createClub(id = clubId)
            val creator = UserTestFixture.createActiveUser1(id = 20L)
            val creatorMember = ClubMemberTestFixture.createActiveMember(id = 5L, club = club, user = creator)
            val event = ScheduleTestFixture.createEvent(id = 1L, club = club, user = creator)
            val session = SessionTestFixture.createSession(id = 1L, club = club, user = creator)

            it("EVENT는 해당 동아리의 주최자 멤버 기록을 매퍼에 전달한다") {
                val response = mockk<ScheduleDetailResponse>()
                val adminResponse = mockk<AdminScheduleDetailResponse>()
                every { eventRepository.findByIdOrNull(1L) } returns event
                every { clubMemberReader.findByClubIdAndUserId(clubId, 20L) } returns creatorMember
                every { scheduleMapper.toDetailResponse(event, creatorMember) } returns response
                every { scheduleMapper.toAdminDetailResponse(event, creatorMember) } returns adminResponse

                queryService.findDetail(clubId, userId, 1L, Type.EVENT) shouldBe response
                queryService.findDetailByAdmin(clubId, userId, 1L, Type.EVENT) shouldBe adminResponse
            }

            it("SESSION은 해당 동아리의 주최자 멤버 기록을 매퍼에 전달한다") {
                val response = mockk<ScheduleDetailResponse>()
                val adminResponse = mockk<AdminScheduleDetailResponse>()
                every { sessionReader.getById(1L) } returns session
                every { attendanceReader.findAllBySession(session) } returns emptyList()
                every { attendanceReader.findBySessionAndUserId(session, userId) } returns null
                every { clubMemberReader.findByClubIdAndUserId(clubId, 20L) } returns creatorMember
                every {
                    scheduleMapper.toDetailResponse(session, creatorMember, emptyList(), any(), any())
                } returns response
                every {
                    scheduleMapper.toAdminDetailResponse(session, creatorMember, emptyList())
                } returns adminResponse

                queryService.findDetail(clubId, userId, 1L, Type.SESSION) shouldBe response
                queryService.findDetailByAdmin(clubId, userId, 1L, Type.SESSION) shouldBe adminResponse
            }

            it("주최자의 멤버 기록이 없어도 조회에 성공한다") {
                val adminResponse = mockk<AdminScheduleDetailResponse>()
                every { eventRepository.findByIdOrNull(1L) } returns event
                every { clubMemberReader.findByClubIdAndUserId(clubId, 20L) } returns null
                every { scheduleMapper.toAdminDetailResponse(event, null) } returns adminResponse

                queryService.findDetailByAdmin(clubId, userId, 1L, Type.EVENT) shouldBe adminResponse
            }
        }

        describe("findDetail") {
            val club = ClubTestFixture.createClub(id = clubId)
            val member = ClubMemberTestFixture.createActiveMember(club = club)

            context("EVENT 타입일 때") {
                it("이벤트 상세를 반환한다") {
                    val event = ScheduleTestFixture.createEvent(id = 1L, club = club)
                    val mockResponse = mockk<ScheduleDetailResponse>()

                    every { eventRepository.findByIdOrNull(1L) } returns event
                    every { scheduleMapper.toDetailResponse(event, null) } returns mockResponse

                    queryService.findDetail(clubId, userId, 1L, Type.EVENT) shouldBe mockResponse
                }

                it("이벤트가 없으면 EventNotFoundException을 던진다") {
                    every { eventRepository.findByIdOrNull(99L) } returns null

                    shouldThrow<EventNotFoundException> {
                        queryService.findDetail(clubId, userId, 99L, Type.EVENT)
                    }
                }

                it("이벤트가 다른 클럽 소속이면 EventNotFoundException을 던진다") {
                    val otherClub = ClubTestFixture.createClub(id = 999L)
                    val event = ScheduleTestFixture.createEvent(id = 1L, club = otherClub)

                    every { eventRepository.findByIdOrNull(1L) } returns event

                    shouldThrow<EventNotFoundException> {
                        queryService.findDetail(clubId, userId, 1L, Type.EVENT)
                    }
                }
            }

            context("SESSION 타입일 때") {
                it("출석 완료(COMPLETED)이면 attendedAt과 함께 매퍼를 호출한다") {
                    val session = SessionTestFixture.createSession(id = 1L, club = club)
                    val attendance = AttendanceTestFixture.createAttendance(session, member)
                    attendance.attend()
                    val mockResponse = mockk<ScheduleDetailResponse>()

                    every { sessionReader.getById(1L) } returns session
                    every { attendanceReader.findAllBySession(session) } returns listOf(attendance)
                    every { attendanceReader.findBySessionAndUserId(session, userId) } returns attendance
                    every { scheduleMapper.toDetailResponse(session, null, listOf(attendance), any(), any()) } returns
                        mockResponse

                    queryService.findDetail(clubId, userId, 1L, Type.SESSION) shouldBe mockResponse
                    verify {
                        scheduleMapper.toDetailResponse(
                            session,
                            null,
                            listOf(attendance),
                            ScheduleAttendanceStatus.COMPLETED,
                            attendance.modifiedAt,
                        )
                    }
                }

                it("결석(ABSENT)이면 attendedAt 없이, 참석자 목록에서 제외해 매퍼를 호출한다") {
                    val session = SessionTestFixture.createSession(id = 1L, club = club)
                    val attendance = AttendanceTestFixture.createAttendance(session, member)
                    attendance.absent()

                    every { sessionReader.getById(1L) } returns session
                    every { attendanceReader.findAllBySession(session) } returns listOf(attendance)
                    every { attendanceReader.findBySessionAndUserId(session, userId) } returns attendance
                    every { scheduleMapper.toDetailResponse(session, null, emptyList(), any(), any()) } returns mockk()

                    queryService.findDetail(clubId, userId, 1L, Type.SESSION)
                    verify {
                        scheduleMapper.toDetailResponse(
                            session,
                            null,
                            emptyList(),
                            ScheduleAttendanceStatus.ABSENT,
                            null,
                        )
                    }
                }

                it("출석 예정(UPCOMING)이면 attendedAt 없이, 참석 예정자(PENDING)를 참석자 목록으로 매퍼를 호출한다") {
                    val session =
                        SessionTestFixture.createSession(
                            id = 1L,
                            club = club,
                            start = LocalDateTime.now().plusDays(1),
                            end = LocalDateTime.now().plusDays(1).plusHours(2),
                        )
                    val attendance = AttendanceTestFixture.createAttendance(session, member)

                    every { sessionReader.getById(1L) } returns session
                    every { attendanceReader.findAllBySession(session) } returns listOf(attendance)
                    every { attendanceReader.findBySessionAndUserId(session, userId) } returns attendance
                    every { scheduleMapper.toDetailResponse(session, null, listOf(attendance), any(), any()) } returns
                        mockk()

                    queryService.findDetail(clubId, userId, 1L, Type.SESSION)
                    verify {
                        scheduleMapper.toDetailResponse(
                            session,
                            null,
                            listOf(attendance),
                            ScheduleAttendanceStatus.UPCOMING,
                            null,
                        )
                    }
                }

                it("현재 출석 가능(OPEN) 시간이면 OPEN 상태로 매퍼를 호출한다") {
                    val session =
                        SessionTestFixture.createSession(
                            id = 1L,
                            club = club,
                            start = LocalDateTime.now().minusHours(1),
                            end = LocalDateTime.now().plusHours(1),
                            status = SessionStatus.OPEN,
                        )
                    val attendance = AttendanceTestFixture.createAttendance(session, member)

                    every { sessionReader.getById(1L) } returns session
                    every { attendanceReader.findAllBySession(session) } returns listOf(attendance)
                    every { attendanceReader.findBySessionAndUserId(session, userId) } returns attendance
                    every { scheduleMapper.toDetailResponse(session, null, emptyList(), any(), any()) } returns mockk()

                    queryService.findDetail(clubId, userId, 1L, Type.SESSION)
                    verify {
                        scheduleMapper.toDetailResponse(
                            session,
                            null,
                            emptyList(),
                            ScheduleAttendanceStatus.OPEN,
                            null,
                        )
                    }
                }

                it("세션이 없으면 SessionNotFoundException을 던진다") {
                    every { sessionReader.getById(99L) } throws SessionNotFoundException()

                    shouldThrow<SessionNotFoundException> {
                        queryService.findDetail(clubId, userId, 99L, Type.SESSION)
                    }
                }

                it("세션이 다른 클럽 소속이면 SessionNotFoundException을 던진다") {
                    val otherClub = ClubTestFixture.createClub(id = 999L)
                    val session = SessionTestFixture.createSession(id = 1L, club = otherClub)

                    every { sessionReader.getById(1L) } returns session

                    shouldThrow<SessionNotFoundException> {
                        queryService.findDetail(clubId, userId, 1L, Type.SESSION)
                    }
                }
            }
        }
    })
