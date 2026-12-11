package com.weeth.domain.session.application.usecase.command

import com.weeth.domain.attendance.domain.entity.Attendance
import com.weeth.domain.attendance.domain.enums.AttendanceStatus
import com.weeth.domain.attendance.domain.repository.AttendanceRepository
import com.weeth.domain.attendance.fixture.AttendanceTestFixture
import com.weeth.domain.cardinal.application.exception.CardinalNotFoundException
import com.weeth.domain.cardinal.domain.repository.CardinalReader
import com.weeth.domain.cardinal.fixture.CardinalTestFixture
import com.weeth.domain.club.domain.entity.ClubMember
import com.weeth.domain.club.domain.repository.ClubMemberCardinalReader
import com.weeth.domain.club.domain.service.ClubPermissionPolicy
import com.weeth.domain.club.fixture.ClubMemberCardinalTestFixture
import com.weeth.domain.club.fixture.ClubMemberTestFixture
import com.weeth.domain.club.fixture.ClubTestFixture
import com.weeth.domain.session.application.dto.request.SessionRecurrenceOption
import com.weeth.domain.session.application.dto.request.SessionUpdateRequest
import com.weeth.domain.session.application.exception.CardinalChangeNotAllowedException
import com.weeth.domain.session.application.exception.ClosedSessionIncludedException
import com.weeth.domain.session.application.exception.InProgressSessionDeleteException
import com.weeth.domain.session.application.exception.RecurrenceChangeNotAllowedException
import com.weeth.domain.session.application.exception.RecurrenceChangeScopeInvalidException
import com.weeth.domain.session.application.exception.RecurrenceEndDateExceedsMaxException
import com.weeth.domain.session.application.exception.RecurrenceEndDateRequiredException
import com.weeth.domain.session.application.exception.RecurrenceTypeChangeNotAllowedException
import com.weeth.domain.session.application.exception.RecurrenceTypeRequiredException
import com.weeth.domain.session.application.exception.SessionNotFoundException
import com.weeth.domain.session.application.mapper.SessionMapper
import com.weeth.domain.session.domain.entity.Session
import com.weeth.domain.session.domain.entity.SessionGroup
import com.weeth.domain.session.domain.enums.RecurrenceType
import com.weeth.domain.session.domain.enums.SessionStatus
import com.weeth.domain.session.domain.enums.UpdateScope
import com.weeth.domain.session.domain.repository.SessionGroupRepository
import com.weeth.domain.session.domain.repository.SessionRepository
import com.weeth.domain.session.domain.service.RecurringSessionPolicy
import com.weeth.domain.session.fixture.SessionTestFixture
import com.weeth.domain.user.domain.repository.UserReader
import com.weeth.domain.user.fixture.UserTestFixture
import io.kotest.assertions.throwables.shouldNotThrowAny
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.slot
import io.mockk.verify
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class UpdateSessionUseCaseTest :
    DescribeSpec({
        val sessionRepository = mockk<SessionRepository>()
        val userReader = mockk<UserReader>()
        val clubPermissionPolicy = mockk<ClubPermissionPolicy>(relaxed = true)

        val sessionGroupRepository = mockk<SessionGroupRepository>()
        val attendanceRepository = mockk<AttendanceRepository>()
        val cardinalReader = mockk<CardinalReader>()
        val clubMemberCardinalReader = mockk<ClubMemberCardinalReader>()

        val recurringSessionPolicy = RecurringSessionPolicy()
        val useCase =
            UpdateSessionUseCase(
                sessionRepository,
                sessionGroupRepository,
                attendanceRepository,
                userReader,
                cardinalReader,
                clubMemberCardinalReader,
                clubPermissionPolicy,
                recurringSessionPolicy,
                SessionMapper(recurringSessionPolicy),
            )

        val clubId = 1L
        val userId = 10L
        val club = ClubTestFixture.createClub(id = clubId)
        val user = UserTestFixture.createActiveUser1()

        val member = ClubMemberTestFixture.createActiveMember(id = 100L, club = club)
        val savedSessions = mutableListOf<Session>()
        val savedAttendances = mutableListOf<Attendance>()

        beforeTest {
            clearMocks(
                sessionRepository,
                userReader,
                clubPermissionPolicy,
                sessionGroupRepository,
                attendanceRepository,
                cardinalReader,
                clubMemberCardinalReader,
            )
            savedSessions.clear()
            savedAttendances.clear()
            every { userReader.getById(userId) } returns user
            every { sessionRepository.saveAll(any<Iterable<Session>>()) } answers {
                firstArg<Iterable<Session>>().toList().also { savedSessions += it }
            }
            every { sessionRepository.deleteAll(any<Iterable<Session>>()) } just runs
            every { sessionRepository.flush() } just runs
            every { sessionGroupRepository.save(any()) } answers { firstArg() }
            every { sessionGroupRepository.delete(any()) } just runs
            every { attendanceRepository.saveAll(any<Iterable<Attendance>>()) } answers {
                firstArg<Iterable<Attendance>>().toList().also { savedAttendances += it }
            }
            every { attendanceRepository.deleteAll(any<Iterable<Attendance>>()) } just runs
            every { attendanceRepository.flush() } just runs
            every { attendanceRepository.findAllBySessionIn(any()) } returns emptyList()
            every { attendanceRepository.findAllBySessionInWithLock(any()) } returns emptyList()
            every {
                attendanceRepository.findAllBySessionInAndClubMemberMemberStatusWithLock(any(), any())
            } returns emptyList()
            every { cardinalReader.findByClubIdAndCardinalNumber(clubId, any()) } answers {
                CardinalTestFixture.createCardinal(club = club, cardinalNumber = secondArg())
            }
            every { clubMemberCardinalReader.findAllByClubIdAndCardinalNumber(clubId, any(), any()) } answers {
                listOf(
                    ClubMemberCardinalTestFixture.create(
                        clubMember = member,
                        cardinal = CardinalTestFixture.createCardinal(club = club, cardinalNumber = secondArg()),
                    ),
                )
            }
        }

        // 출석 진행 중 판정에 걸리지 않도록 충분히 먼 미래 날짜를 쓴다 (2027-01-04는 월요일)
        fun at(
            month: Int,
            day: Int,
            year: Int = 2027,
            hour: Int = 10,
        ) = LocalDateTime.of(year, month, day, hour, 0)

        fun sessionAt(
            id: Long,
            start: LocalDateTime,
            group: SessionGroup? = null,
            status: SessionStatus = SessionStatus.OPEN,
            cardinal: Int = 1,
        ) = SessionTestFixture.createSession(
            id = id,
            club = club,
            cardinal = cardinal,
            status = status,
            start = start,
            end = start.plusHours(2),
            sessionGroup = group,
        )

        fun weeklyGroup(endDate: LocalDate) =
            SessionTestFixture.createSessionGroup(
                id = 1L,
                recurrenceType = RecurrenceType.WEEKLY,
                recurrenceEndDate = endDate,
            )

        fun request(
            cardinal: Int? = null,
            recurrenceType: SessionRecurrenceOption? = null,
            recurrenceEndDate: LocalDate? = null,
        ) = SessionUpdateRequest(
            title = null,
            content = null,
            location = null,
            start = null,
            end = null,
            cardinal = cardinal,
            recurrenceType = recurrenceType,
            recurrenceEndDate = recurrenceEndDate,
        )

        describe("update") {
            context("존재하지 않는 세션") {
                it("예외를 던진다") {
                    every { sessionRepository.findByIdWithLock(99L) } returns null
                    val request = SessionUpdateRequest("변경", null, null, null, null)

                    shouldThrow<SessionNotFoundException> {
                        useCase.update(clubId, 99L, request, userId)
                    }
                }
            }

            context("다른 클럽의 세션") {
                it("예외를 던진다") {
                    val otherClub = ClubTestFixture.createClub(id = 999L)
                    val session = SessionTestFixture.createSession(id = 1L, club = otherClub)
                    every { sessionRepository.findByIdWithLock(1L) } returns session

                    val request = SessionUpdateRequest("변경", null, null, null, null)

                    shouldThrow<SessionNotFoundException> {
                        useCase.update(clubId, 1L, request, userId)
                    }
                }
            }

            context("THIS_ONLY 수정") {
                it("단일 세션의 제목과 내용을 수정한다") {
                    val session = SessionTestFixture.createSession(id = 1L, club = club)
                    every { sessionRepository.findByIdWithLock(1L) } returns session

                    val request = SessionUpdateRequest("변경된 제목", "변경된 내용", null, null, null)

                    useCase.update(clubId, 1L, request, userId)

                    session.title shouldBe "변경된 제목"
                    session.content shouldBe "변경된 내용"
                }

                it("반복 세션이어도 THIS_ONLY이면 해당 세션만 수정한다") {
                    val group = SessionTestFixture.createSessionGroup(id = 1L)
                    val session = SessionTestFixture.createSession(id = 1L, club = club, sessionGroup = group)
                    every { sessionRepository.findByIdWithLock(1L) } returns session

                    val request = SessionUpdateRequest("개별 변경", null, null, null, null)

                    useCase.update(clubId, 1L, request, userId, scope = UpdateScope.THIS_ONLY)

                    session.title shouldBe "개별 변경"
                }
            }

            context("THIS_AND_FUTURE 수정") {
                it("이후 모든 세션의 시간 부분만 변경된다 (날짜는 유지)") {
                    val group = SessionTestFixture.createSessionGroup(id = 1L)
                    val session1 =
                        SessionTestFixture.createSession(
                            id = 1L,
                            club = club,
                            sessionGroup = group,
                            start = LocalDateTime.of(2026, 4, 1, 10, 0),
                            end = LocalDateTime.of(2026, 4, 1, 12, 0),
                        )
                    val session2 =
                        SessionTestFixture.createSession(
                            id = 2L,
                            club = club,
                            sessionGroup = group,
                            start = LocalDateTime.of(2026, 4, 8, 10, 0),
                            end = LocalDateTime.of(2026, 4, 8, 12, 0),
                        )

                    every { sessionRepository.findByIdWithLock(1L) } returns session1
                    every {
                        sessionRepository.findAllBySessionGroupAndStartGreaterThanEqualWithLock(group, session1.start)
                    } returns listOf(session1, session2)

                    val request =
                        SessionUpdateRequest(
                            title = "통합 수정",
                            content = null,
                            location = null,
                            start = LocalDateTime.of(2026, 4, 1, 14, 0), // 시간만 14시로 변경
                            end = LocalDateTime.of(2026, 4, 1, 16, 0),
                        )

                    useCase.update(clubId, 1L, request, userId, scope = UpdateScope.THIS_AND_FUTURE)

                    // 날짜는 각각 유지, 시간만 변경
                    session1.start shouldBe LocalDateTime.of(2026, 4, 1, 14, 0)
                    session1.end shouldBe LocalDateTime.of(2026, 4, 1, 16, 0)
                    session2.start shouldBe LocalDateTime.of(2026, 4, 8, 14, 0)
                    session2.end shouldBe LocalDateTime.of(2026, 4, 8, 16, 0)

                    // 제목도 일괄 변경
                    session1.title shouldBe "통합 수정"
                    session2.title shouldBe "통합 수정"
                }

                it("CLOSED 세션 포함 시 force=false이면 예외를 던진다") {
                    val group = SessionTestFixture.createSessionGroup(id = 1L)
                    val openSession =
                        SessionTestFixture.createSession(
                            id = 1L,
                            club = club,
                            sessionGroup = group,
                            start = LocalDateTime.of(2026, 4, 1, 10, 0),
                            end = LocalDateTime.of(2026, 4, 1, 12, 0),
                        )
                    val closedSession =
                        SessionTestFixture.createSession(
                            id = 2L,
                            club = club,
                            sessionGroup = group,
                            status = SessionStatus.CLOSED,
                            start = LocalDateTime.of(2026, 4, 8, 10, 0),
                            end = LocalDateTime.of(2026, 4, 8, 12, 0),
                        )

                    every { sessionRepository.findByIdWithLock(1L) } returns openSession
                    every {
                        sessionRepository.findAllBySessionGroupAndStartGreaterThanEqualWithLock(
                            group,
                            openSession.start,
                        )
                    } returns listOf(openSession, closedSession)

                    val request = SessionUpdateRequest("수정", null, null, null, null)

                    shouldThrow<ClosedSessionIncludedException> {
                        useCase.update(clubId, 1L, request, userId, scope = UpdateScope.THIS_AND_FUTURE, force = false)
                    }
                }

                it("CLOSED 세션 포함 시 force=true이면 정상 수정된다") {
                    val group = SessionTestFixture.createSessionGroup(id = 1L)
                    val openSession =
                        SessionTestFixture.createSession(
                            id = 1L,
                            club = club,
                            sessionGroup = group,
                            start = LocalDateTime.of(2026, 4, 1, 10, 0),
                            end = LocalDateTime.of(2026, 4, 1, 12, 0),
                        )
                    val closedSession =
                        SessionTestFixture.createSession(
                            id = 2L,
                            club = club,
                            sessionGroup = group,
                            status = SessionStatus.CLOSED,
                            start = LocalDateTime.of(2026, 4, 8, 10, 0),
                            end = LocalDateTime.of(2026, 4, 8, 12, 0),
                        )

                    every { sessionRepository.findByIdWithLock(1L) } returns openSession
                    every {
                        sessionRepository.findAllBySessionGroupAndStartGreaterThanEqualWithLock(
                            group,
                            openSession.start,
                        )
                    } returns listOf(openSession, closedSession)

                    val request = SessionUpdateRequest("강제 수정", null, null, null, null)

                    shouldNotThrowAny {
                        useCase.update(clubId, 1L, request, userId, scope = UpdateScope.THIS_AND_FUTURE, force = true)
                    }

                    openSession.title shouldBe "강제 수정"
                    closedSession.title shouldBe "강제 수정"
                }

                it("시간 변경이 null이면 각 세션의 기존 시간을 유지한다") {
                    val group = SessionTestFixture.createSessionGroup(id = 1L)
                    val session1 =
                        SessionTestFixture.createSession(
                            id = 1L,
                            club = club,
                            sessionGroup = group,
                            start = LocalDateTime.of(2026, 4, 1, 10, 0),
                            end = LocalDateTime.of(2026, 4, 1, 12, 0),
                        )
                    val session2 =
                        SessionTestFixture.createSession(
                            id = 2L,
                            club = club,
                            sessionGroup = group,
                            start = LocalDateTime.of(2026, 4, 8, 10, 0),
                            end = LocalDateTime.of(2026, 4, 8, 12, 0),
                        )

                    every { sessionRepository.findByIdWithLock(1L) } returns session1
                    every {
                        sessionRepository.findAllBySessionGroupAndStartGreaterThanEqualWithLock(group, session1.start)
                    } returns listOf(session1, session2)

                    // 시간은 null, 제목만 변경
                    val request = SessionUpdateRequest("제목만 변경", null, null, null, null)

                    useCase.update(clubId, 1L, request, userId, scope = UpdateScope.THIS_AND_FUTURE)

                    session1.start.toLocalTime() shouldBe LocalTime.of(10, 0)
                    session2.start.toLocalTime() shouldBe LocalTime.of(10, 0)
                }

                it("자정을 넘는 시간으로 변경하면 end 날짜가 다음날로 설정된다") {
                    val group = SessionTestFixture.createSessionGroup(id = 1L)
                    val session1 =
                        SessionTestFixture.createSession(
                            id = 1L,
                            club = club,
                            sessionGroup = group,
                            start = LocalDateTime.of(2026, 4, 1, 10, 0),
                            end = LocalDateTime.of(2026, 4, 1, 12, 0),
                        )
                    val session2 =
                        SessionTestFixture.createSession(
                            id = 2L,
                            club = club,
                            sessionGroup = group,
                            start = LocalDateTime.of(2026, 4, 8, 10, 0),
                            end = LocalDateTime.of(2026, 4, 8, 12, 0),
                        )

                    every { sessionRepository.findByIdWithLock(1L) } returns session1
                    every {
                        sessionRepository.findAllBySessionGroupAndStartGreaterThanEqualWithLock(group, session1.start)
                    } returns listOf(session1, session2)

                    // 22:00~02:00(다음날)로 변경
                    val request =
                        SessionUpdateRequest(
                            title = null,
                            content = null,
                            location = null,
                            start = LocalDateTime.of(2026, 4, 1, 22, 0),
                            end = LocalDateTime.of(2026, 4, 2, 2, 0),
                        )

                    useCase.update(clubId, 1L, request, userId, scope = UpdateScope.THIS_AND_FUTURE)

                    session1.start shouldBe LocalDateTime.of(2026, 4, 1, 22, 0)
                    session1.end shouldBe LocalDateTime.of(2026, 4, 2, 2, 0)
                    session2.start shouldBe LocalDateTime.of(2026, 4, 8, 22, 0)
                    session2.end shouldBe LocalDateTime.of(2026, 4, 9, 2, 0)
                }
            }
        }
        describe("기수 변경") {
            it("단일 세션이면 해당 세션의 기수를 바꾸고 출석을 새 기수 멤버로 다시 만든다") {
                val session = sessionAt(1L, at(1, 4))
                every { sessionRepository.findByIdWithLock(1L) } returns session

                useCase.update(clubId, 1L, request(cardinal = 2), userId)

                session.cardinal shouldBe 2
                verify(exactly = 1) { attendanceRepository.deleteAll(any<Iterable<Attendance>>()) }
                savedAttendances.map { it.session to it.clubMember } shouldContainExactly listOf(session to member)
                verify(exactly = 1) { clubMemberCardinalReader.findAllByClubIdAndCardinalNumber(clubId, 2, any()) }
            }

            it("반복 세션이면 THIS_ONLY여도 그룹 전체 세션과 그룹의 기수를 바꾼다") {
                val group = weeklyGroup(LocalDate.of(2027, 1, 11))
                val s1 = sessionAt(1L, at(1, 4), group)
                val s2 = sessionAt(2L, at(1, 11), group)
                every { sessionRepository.findByIdWithLock(1L) } returns s1
                every { sessionRepository.findAllBySessionGroupWithLock(group) } returns listOf(s1, s2)

                useCase.update(clubId, 1L, request(cardinal = 2), userId, scope = UpdateScope.THIS_ONLY)

                s1.cardinal shouldBe 2
                s2.cardinal shouldBe 2
                group.cardinal shouldBe 2
                savedAttendances.map { it.session } shouldContainExactly listOf(s1, s2)
            }

            it("현재와 같은 기수를 다시 보내면 출석을 건드리지 않는다") {
                val session = sessionAt(1L, at(1, 4), cardinal = 1)
                every { sessionRepository.findByIdWithLock(1L) } returns session

                useCase.update(clubId, 1L, request(cardinal = 1), userId)

                verify(exactly = 0) { attendanceRepository.deleteAll(any<Iterable<Attendance>>()) }
                verify(exactly = 0) { cardinalReader.findByClubIdAndCardinalNumber(any(), any()) }
            }

            it("처리된 출석이 하나라도 있으면 force=true여도 거부하고 아무것도 바꾸지 않는다") {
                val group = weeklyGroup(LocalDate.of(2027, 1, 11))
                val s1 = sessionAt(1L, at(1, 4), group)
                val s2 = sessionAt(2L, at(1, 11), group)
                every { sessionRepository.findByIdWithLock(2L) } returns s2
                every { sessionRepository.findAllBySessionGroupWithLock(group) } returns listOf(s1, s2)
                val processed = AttendanceTestFixture.createAttendance(s1, member).apply { attend() }
                every { attendanceRepository.findAllBySessionInWithLock(listOf(s1, s2)) } returns listOf(processed)

                shouldThrow<CardinalChangeNotAllowedException> {
                    useCase.update(clubId, 2L, request(cardinal = 2), userId, UpdateScope.THIS_AND_FUTURE, force = true)
                }
                s2.cardinal shouldBe 1
                group.cardinal shouldBe 1
                verify(exactly = 0) { attendanceRepository.deleteAll(any<Iterable<Attendance>>()) }
            }

            it("동아리에 없는 기수면 CardinalNotFoundException을 던진다") {
                val session = sessionAt(1L, at(1, 4))
                every { sessionRepository.findByIdWithLock(1L) } returns session
                every { cardinalReader.findByClubIdAndCardinalNumber(clubId, 9) } returns null

                shouldThrow<CardinalNotFoundException> { useCase.update(clubId, 1L, request(cardinal = 9), userId) }
                session.cardinal shouldBe 1
            }
        }

        describe("출석 처리 후 반복 규칙 변경 제한") {
            fun processedGroup(): Triple<SessionGroup, Session, Session> {
                val group = weeklyGroup(LocalDate.of(2027, 1, 18))
                val s1 = sessionAt(1L, at(1, 4), group)
                val s2 = sessionAt(2L, at(1, 11), group)
                every { sessionRepository.findByIdWithLock(2L) } returns s2
                every { sessionRepository.findAllBySessionGroupWithLock(group) } returns listOf(s1, s2)
                val processed = AttendanceTestFixture.createAttendance(s1, member).apply { attend() }
                every { attendanceRepository.findAllBySessionInWithLock(listOf(s1, s2)) } returns listOf(processed)
                return Triple(group, s1, s2)
            }

            it("처리된 출석이 있으면 반복 해제(NONE)를 거부한다") {
                val (group, _, s2) = processedGroup()

                shouldThrow<RecurrenceChangeNotAllowedException> {
                    useCase.update(
                        clubId,
                        2L,
                        request(recurrenceType = SessionRecurrenceOption.NONE),
                        userId,
                        UpdateScope.THIS_AND_FUTURE,
                        force = true,
                    )
                }
                s2.sessionGroup shouldBe group
                verify(exactly = 0) { sessionRepository.deleteAll(any<Iterable<Session>>()) }
            }

            it("처리된 출석이 있으면 반복 유형 변경을 거부한다") {
                val (group, s1, _) = processedGroup()
                every { sessionRepository.findByIdWithLock(1L) } returns s1

                shouldThrow<RecurrenceChangeNotAllowedException> {
                    useCase.update(
                        clubId,
                        1L,
                        request(recurrenceType = SessionRecurrenceOption.DAILY),
                        userId,
                        UpdateScope.THIS_AND_FUTURE,
                    )
                }
                group.recurrenceType shouldBe RecurrenceType.WEEKLY
            }

            it("처리된 출석이 있어도 종료일 변경은 허용한다") {
                val (group, _, _) = processedGroup()

                useCase.update(
                    clubId,
                    2L,
                    request(recurrenceEndDate = LocalDate.of(2027, 1, 25)),
                    userId,
                    UpdateScope.THIS_AND_FUTURE,
                )

                group.recurrenceEndDate shouldBe LocalDate.of(2027, 1, 25)
            }

            it("출석이 처리된 단일 세션은 반복으로 바꿀 수 없다") {
                val session = sessionAt(1L, at(1, 4))
                every { sessionRepository.findByIdWithLock(1L) } returns session
                every { attendanceRepository.findAllBySessionInWithLock(listOf(session)) } returns
                    listOf(AttendanceTestFixture.createAttendance(session, member).apply { attend() })

                shouldThrow<RecurrenceChangeNotAllowedException> {
                    useCase.update(
                        clubId,
                        1L,
                        request(
                            recurrenceType = SessionRecurrenceOption.WEEKLY,
                            recurrenceEndDate = LocalDate.of(2027, 1, 25),
                        ),
                        userId,
                    )
                }
                session.sessionGroup shouldBe null
                verify(exactly = 0) { sessionGroupRepository.save(any()) }
            }

            it("이전 회차가 없고 출석이 모두 PENDING이면 반복 유형을 바꿀 수 있다") {
                val (group, s1, s2) = processedGroup()
                every { sessionRepository.findByIdWithLock(1L) } returns s1
                every { attendanceRepository.findAllBySessionInWithLock(listOf(s1, s2)) } returns
                    listOf(AttendanceTestFixture.createAttendance(s1, member))

                useCase.update(
                    clubId,
                    1L,
                    request(recurrenceType = SessionRecurrenceOption.DAILY),
                    userId,
                    UpdateScope.THIS_AND_FUTURE,
                )

                group.recurrenceType shouldBe RecurrenceType.DAILY
            }
        }

        describe("반복 설정 변경") {
            it("반복 세션의 반복 설정을 THIS_ONLY로 바꾸려 하면 거부한다") {
                val group = weeklyGroup(LocalDate.of(2027, 1, 11))
                val session = sessionAt(1L, at(1, 4), group)
                every { sessionRepository.findByIdWithLock(1L) } returns session

                shouldThrow<RecurrenceChangeScopeInvalidException> {
                    useCase.update(
                        clubId,
                        1L,
                        request(recurrenceType = SessionRecurrenceOption.DAILY),
                        userId,
                        scope = UpdateScope.THIS_ONLY,
                    )
                }
            }

            it("현재와 같은 반복 설정을 다시 보내면 THIS_ONLY여도 변경으로 보지 않는다") {
                val group = weeklyGroup(LocalDate.of(2027, 1, 11))
                val session = sessionAt(1L, at(1, 4), group)
                every { sessionRepository.findByIdWithLock(1L) } returns session

                shouldNotThrowAny {
                    useCase.update(
                        clubId,
                        1L,
                        request(
                            recurrenceType = SessionRecurrenceOption.WEEKLY,
                            recurrenceEndDate = LocalDate.of(2027, 1, 11),
                        ),
                        userId,
                        scope = UpdateScope.THIS_ONLY,
                    )
                }
                verify(exactly = 0) { sessionRepository.deleteAll(any<Iterable<Session>>()) }
            }

            it("단일 → 반복: 이 세션을 첫 회차로 하는 새 그룹을 만들고 이후 회차와 출석을 생성한다") {
                val session = sessionAt(1L, at(1, 4))
                every { sessionRepository.findByIdWithLock(1L) } returns session

                useCase.update(
                    clubId,
                    1L,
                    request(
                        recurrenceType = SessionRecurrenceOption.WEEKLY,
                        recurrenceEndDate = LocalDate.of(2027, 1, 25),
                    ),
                    userId,
                )

                val group = slot<SessionGroup>()
                verify(exactly = 1) { sessionGroupRepository.save(capture(group)) }
                group.captured.recurrenceType shouldBe RecurrenceType.WEEKLY
                group.captured.recurrenceEndDate shouldBe LocalDate.of(2027, 1, 25)
                session.sessionGroup shouldBe group.captured
                savedSessions.map { it.start } shouldContainExactly listOf(at(1, 11), at(1, 18), at(1, 25))
                savedSessions.all { it.sessionGroup == group.captured } shouldBe true
                savedAttendances shouldHaveSize 3
            }

            it("단일 세션에 반복 유형 없이 종료일만 보내면 RecurrenceTypeRequiredException을 던진다") {
                val session = sessionAt(1L, at(1, 4))
                every { sessionRepository.findByIdWithLock(1L) } returns session

                shouldThrow<RecurrenceTypeRequiredException> {
                    useCase.update(clubId, 1L, request(recurrenceEndDate = LocalDate.of(2027, 1, 25)), userId)
                }
                session.sessionGroup shouldBe null
            }

            it("단일 → 반복에서 종료일이 없으면 RecurrenceEndDateRequiredException을 던진다") {
                val session = sessionAt(1L, at(1, 4))
                every { sessionRepository.findByIdWithLock(1L) } returns session

                shouldThrow<RecurrenceEndDateRequiredException> {
                    useCase.update(clubId, 1L, request(recurrenceType = SessionRecurrenceOption.WEEKLY), userId)
                }
            }

            it("종료일이 시작일 기준 1년을 넘으면 RecurrenceEndDateExceedsMaxException을 던지고 아무것도 지우지 않는다") {
                val group = weeklyGroup(LocalDate.of(2027, 1, 11))
                val s1 = sessionAt(1L, at(1, 4), group)
                every { sessionRepository.findByIdWithLock(1L) } returns s1

                shouldThrow<RecurrenceEndDateExceedsMaxException> {
                    useCase.update(
                        clubId,
                        1L,
                        request(recurrenceEndDate = LocalDate.of(2028, 1, 5)),
                        userId,
                        UpdateScope.THIS_AND_FUTURE,
                    )
                }
                verify(exactly = 0) { sessionRepository.deleteAll(any<Iterable<Session>>()) }
            }

            it("반복 → 단일: 이 세션을 그룹에서 떼고 이후 회차를 지우며, 그룹 종료일을 이전 마지막 회차로 앞당긴다") {
                val group = weeklyGroup(LocalDate.of(2027, 1, 11))
                val prev = sessionAt(10L, at(12, 28, year = 2026), group)
                val s1 = sessionAt(1L, at(1, 4), group)
                val s2 = sessionAt(2L, at(1, 11), group)
                every { sessionRepository.findByIdWithLock(1L) } returns s1
                every { sessionRepository.findAllBySessionGroupWithLock(group) } returns listOf(prev, s1, s2)

                useCase.update(
                    clubId,
                    1L,
                    request(recurrenceType = SessionRecurrenceOption.NONE),
                    userId,
                    UpdateScope.THIS_AND_FUTURE,
                )

                s1.sessionGroup shouldBe null
                prev.sessionGroup shouldBe group
                group.recurrenceEndDate shouldBe LocalDate.of(2026, 12, 28)
                verify(exactly = 1) { sessionRepository.deleteAll(listOf(s2)) }
                verify(exactly = 1) { sessionRepository.flush() }
                verify(exactly = 0) { sessionGroupRepository.delete(any()) }
                savedSessions shouldHaveSize 0
            }

            it("기수 변경은 대상 출석 행을 쓰기 잠금으로 읽어 검사한다 (체크인과 같은 행에서 순서를 정한다)") {
                val session = sessionAt(1L, at(1, 4))
                every { sessionRepository.findByIdWithLock(1L) } returns session

                useCase.update(clubId, 1L, request(cardinal = 2), userId)

                verify(exactly = 1) { attendanceRepository.findAllBySessionInWithLock(listOf(session)) }
            }

            it("시작을 이후 회차 자리로 옮기며 반복을 바꾸면, 이후 회차를 지워 반영한 뒤에 이 세션의 시작을 바꾼다") {
                val group = weeklyGroup(LocalDate.of(2027, 1, 18))
                val s1 = sessionAt(1L, at(1, 4), group)
                val s2 = sessionAt(2L, at(1, 11), group)
                val s3 = sessionAt(3L, at(1, 18), group)
                every { sessionRepository.findByIdWithLock(1L) } returns s1
                every { sessionRepository.findAllBySessionGroupWithLock(group) } returns listOf(s1, s2, s3)
                var startWhenFlushed: LocalDateTime? = null
                every { sessionRepository.flush() } answers { startWhenFlushed = s1.start }

                useCase.update(
                    clubId,
                    1L,
                    SessionUpdateRequest(
                        title = null,
                        content = null,
                        location = null,
                        start = at(1, 11),
                        end = at(1, 11).plusHours(2),
                        recurrenceEndDate = LocalDate.of(2027, 1, 25),
                    ),
                    userId,
                    UpdateScope.THIS_AND_FUTURE,
                )

                startWhenFlushed shouldBe at(1, 4)
                verify(exactly = 1) { sessionRepository.deleteAll(listOf(s2, s3)) }
                s1.start shouldBe at(1, 11)
                savedSessions.map { it.start } shouldContainExactly listOf(at(1, 18), at(1, 25))
            }

            it("첫 회차의 시작을 앞당기며 반복을 해제해도 자기 자신을 이전 회차로 보지 않고 그룹을 삭제한다") {
                val group = weeklyGroup(LocalDate.of(2027, 1, 11))
                val s1 = sessionAt(1L, at(1, 4), group)
                val s2 = sessionAt(2L, at(1, 11), group)
                every { sessionRepository.findByIdWithLock(1L) } returns s1
                every { sessionRepository.findAllBySessionGroupWithLock(group) } returns listOf(s1, s2)

                useCase.update(
                    clubId,
                    1L,
                    SessionUpdateRequest(
                        title = null,
                        content = null,
                        location = null,
                        start = at(1, 3),
                        end = at(1, 3).plusHours(2),
                        recurrenceType = SessionRecurrenceOption.NONE,
                    ),
                    userId,
                    UpdateScope.THIS_AND_FUTURE,
                )

                s1.start shouldBe at(1, 3)
                s1.sessionGroup shouldBe null
                verify(exactly = 1) { sessionGroupRepository.delete(group) }
            }

            it("THIS_ONLY로 반복 회차를 그룹 종료일 이후로 옮기면 그룹 종료일을 그 날짜까지 늘린다") {
                val group = weeklyGroup(LocalDate.of(2027, 1, 31))
                val s1 = sessionAt(1L, at(1, 4), group)
                every { sessionRepository.findByIdWithLock(1L) } returns s1

                useCase.update(
                    clubId,
                    1L,
                    SessionUpdateRequest(null, null, null, at(2, 7), at(2, 7).plusHours(2)),
                    userId,
                    UpdateScope.THIS_ONLY,
                )

                group.recurrenceEndDate shouldBe LocalDate.of(2027, 2, 7)
            }

            it("종료일을 넘겨 옮겨진 회차가 남은 기존 데이터에서도 반복 해제가 실패하지 않는다") {
                // 리뷰 시나리오: 종료일 1/31 그룹에서 개별 이동으로 2/7·2/14 회차가 생긴 뒤 2/14에서 반복 해제
                val group = weeklyGroup(LocalDate.of(2027, 1, 31))
                val movedA = sessionAt(10L, at(2, 7), group)
                val movedB = sessionAt(11L, at(2, 14), group)
                every { sessionRepository.findByIdWithLock(11L) } returns movedB
                every { sessionRepository.findAllBySessionGroupWithLock(group) } returns listOf(movedA, movedB)

                useCase.update(
                    clubId,
                    11L,
                    request(recurrenceType = SessionRecurrenceOption.NONE),
                    userId,
                    UpdateScope.THIS_AND_FUTURE,
                )

                movedB.sessionGroup shouldBe null
                group.recurrenceEndDate shouldBe LocalDate.of(2027, 2, 7)
            }

            it("반복 → 단일에서 이전 회차가 없으면 그룹을 삭제한다") {
                val group = weeklyGroup(LocalDate.of(2027, 1, 11))
                val s1 = sessionAt(1L, at(1, 4), group)
                val s2 = sessionAt(2L, at(1, 11), group)
                every { sessionRepository.findByIdWithLock(1L) } returns s1
                every { sessionRepository.findAllBySessionGroupWithLock(group) } returns listOf(s1, s2)

                useCase.update(
                    clubId,
                    1L,
                    request(recurrenceType = SessionRecurrenceOption.NONE),
                    userId,
                    UpdateScope.THIS_AND_FUTURE,
                )

                s1.sessionGroup shouldBe null
                verify(exactly = 1) { sessionGroupRepository.delete(group) }
            }

            it("이전 회차가 있으면 출석이 모두 PENDING이어도 반복 유형 변경을 거부한다") {
                val group = weeklyGroup(LocalDate.of(2027, 1, 11))
                val prev = sessionAt(10L, at(12, 28, year = 2026), group)
                val s1 = sessionAt(1L, at(1, 4), group)
                every { sessionRepository.findByIdWithLock(1L) } returns s1
                every { sessionRepository.findAllBySessionGroupWithLock(group) } returns listOf(prev, s1)

                shouldThrow<RecurrenceTypeChangeNotAllowedException> {
                    useCase.update(
                        clubId,
                        1L,
                        request(recurrenceType = SessionRecurrenceOption.DAILY),
                        userId,
                        UpdateScope.THIS_AND_FUTURE,
                    )
                }
                group.recurrenceType shouldBe RecurrenceType.WEEKLY
                verify(exactly = 0) { sessionRepository.deleteAll(any<Iterable<Session>>()) }
            }

            it("이전 회차가 있어도 종료일 변경은 기존 그룹을 갱신하고 이후 회차를 다시 만든다") {
                val group = weeklyGroup(LocalDate.of(2027, 1, 11))
                val prev = sessionAt(10L, at(12, 28, year = 2026), group)
                val s1 = sessionAt(1L, at(1, 4), group)
                val s2 = sessionAt(2L, at(1, 11), group)
                every { sessionRepository.findByIdWithLock(1L) } returns s1
                every { sessionRepository.findAllBySessionGroupWithLock(group) } returns listOf(prev, s1, s2)

                useCase.update(
                    clubId,
                    1L,
                    request(
                        recurrenceEndDate = LocalDate.of(2027, 1, 25),
                    ),
                    userId,
                    UpdateScope.THIS_AND_FUTURE,
                )

                s1.sessionGroup shouldBe group
                prev.sessionGroup shouldBe group
                group.recurrenceType shouldBe RecurrenceType.WEEKLY
                group.recurrenceEndDate shouldBe LocalDate.of(2027, 1, 25)
                verify(exactly = 0) { sessionGroupRepository.save(any()) }
                verify(exactly = 1) { sessionRepository.deleteAll(listOf(s2)) }
                savedSessions.map { it.start } shouldContainExactly listOf(at(1, 11), at(1, 18), at(1, 25))
                savedSessions.all { it.sessionGroup == group } shouldBe true
            }

            it("종료일만 변경: 기존 그룹을 유지한 채 이후 회차를 지우고 새 종료일까지 다시 만든다") {
                val group = weeklyGroup(LocalDate.of(2027, 1, 11))
                val prev = sessionAt(10L, at(12, 28, year = 2026), group)
                val s1 = sessionAt(1L, at(1, 4), group)
                val s2 = sessionAt(2L, at(1, 11), group)
                every { sessionRepository.findByIdWithLock(1L) } returns s1
                every { sessionRepository.findAllBySessionGroupWithLock(group) } returns listOf(prev, s1, s2)

                useCase.update(
                    clubId,
                    1L,
                    request(recurrenceEndDate = LocalDate.of(2027, 1, 25)),
                    userId,
                    UpdateScope.THIS_AND_FUTURE,
                )

                s1.sessionGroup shouldBe group
                group.recurrenceEndDate shouldBe LocalDate.of(2027, 1, 25)
                verify(exactly = 0) { sessionGroupRepository.save(any()) }
                verify(exactly = 1) { sessionRepository.deleteAll(listOf(s2)) }
                savedSessions.map { it.start } shouldContainExactly listOf(at(1, 11), at(1, 18), at(1, 25))
            }

            it("반복 변경과 기수 변경을 함께 하면 남은 회차와 새 회차 모두 새 기수가 된다") {
                val group = weeklyGroup(LocalDate.of(2027, 1, 11))
                val s1 = sessionAt(1L, at(1, 4), group)
                val s2 = sessionAt(2L, at(1, 11), group)
                every { sessionRepository.findByIdWithLock(1L) } returns s1
                every { sessionRepository.findAllBySessionGroupWithLock(group) } returns listOf(s1, s2)

                useCase.update(
                    clubId,
                    1L,
                    request(cardinal = 2, recurrenceEndDate = LocalDate.of(2027, 1, 18)),
                    userId,
                    UpdateScope.THIS_AND_FUTURE,
                )

                s1.cardinal shouldBe 2
                group.cardinal shouldBe 2
                savedSessions.all { it.cardinal == 2 } shouldBe true
                // 삭제된 s2는 기수 변경 대상에서 빠진다
                verify(exactly = 1) { attendanceRepository.findAllBySessionIn(listOf(s1)) }
            }

            it("지워질 이후 회차에 마감된 회차가 있으면 force=false일 때 20305로 거부한다") {
                val group = weeklyGroup(LocalDate.of(2027, 1, 11))
                val s1 = sessionAt(1L, at(1, 4), group)
                val closed = sessionAt(2L, at(1, 11), group, status = SessionStatus.CLOSED)
                every { sessionRepository.findByIdWithLock(1L) } returns s1
                every { sessionRepository.findAllBySessionGroupWithLock(group) } returns listOf(s1, closed)

                shouldThrow<ClosedSessionIncludedException> {
                    useCase.update(
                        clubId,
                        1L,
                        request(recurrenceType = SessionRecurrenceOption.NONE),
                        userId,
                        UpdateScope.THIS_AND_FUTURE,
                    )
                }
                verify(exactly = 0) { sessionRepository.deleteAll(any<Iterable<Session>>()) }
            }

            it("마감된 회차가 있어도 force=true면 진행한다") {
                val group = weeklyGroup(LocalDate.of(2027, 1, 11))
                val s1 = sessionAt(1L, at(1, 4), group)
                val closed = sessionAt(2L, at(1, 11), group, status = SessionStatus.CLOSED)
                every { sessionRepository.findByIdWithLock(1L) } returns s1
                every { sessionRepository.findAllBySessionGroupWithLock(group) } returns listOf(s1, closed)

                useCase.update(
                    clubId,
                    1L,
                    request(recurrenceType = SessionRecurrenceOption.NONE),
                    userId,
                    UpdateScope.THIS_AND_FUTURE,
                    force = true,
                )

                verify(exactly = 1) { sessionRepository.deleteAll(listOf(closed)) }
            }

            it("지워질 회차가 출석 진행 중이면 force=true여도 20310으로 거부한다") {
                val now = LocalDateTime.now()
                val group = weeklyGroup(now.toLocalDate().plusDays(7))
                val s1 = sessionAt(1L, now.minusDays(1), group)
                val inProgress = sessionAt(2L, now.minusMinutes(5), group)
                every { sessionRepository.findByIdWithLock(1L) } returns s1
                every { sessionRepository.findAllBySessionGroupWithLock(group) } returns listOf(s1, inProgress)

                shouldThrow<InProgressSessionDeleteException> {
                    useCase.update(
                        clubId,
                        1L,
                        request(recurrenceType = SessionRecurrenceOption.NONE),
                        userId,
                        UpdateScope.THIS_AND_FUTURE,
                        force = true,
                    )
                }
            }

            it("지워지는 회차의 처리된 출석은 멤버 출석·결석 카운트를 되돌린 뒤 삭제한다") {
                val group = weeklyGroup(LocalDate.of(2027, 1, 11))
                val s1 = sessionAt(1L, at(1, 4), group)
                val s2 = sessionAt(2L, at(1, 11), group, status = SessionStatus.CLOSED)
                val attended = mockk<Attendance>(relaxed = true)
                val absent = mockk<Attendance>(relaxed = true)
                every { sessionRepository.findByIdWithLock(1L) } returns s1
                every { sessionRepository.findAllBySessionGroupWithLock(group) } returns listOf(s1, s2)
                every {
                    attendanceRepository.findAllBySessionInAndClubMemberMemberStatusWithLock(listOf(s2), any())
                } returns listOf(attended, absent)

                useCase.update(
                    clubId,
                    1L,
                    request(recurrenceType = SessionRecurrenceOption.NONE),
                    userId,
                    UpdateScope.THIS_AND_FUTURE,
                    force = true,
                )

                verify(exactly = 1) { attended.rollbackMemberCount() }
                verify(exactly = 1) { absent.rollbackMemberCount() }
                verify(exactly = 1) { attendanceRepository.findAllBySessionIn(listOf(s2)) }
            }
        }
    })
