package com.weeth.domain.session.application.usecase.query

import com.weeth.domain.cardinal.application.exception.CardinalNotFoundException
import com.weeth.domain.cardinal.domain.repository.CardinalReader
import com.weeth.domain.cardinal.fixture.CardinalTestFixture
import com.weeth.domain.club.domain.repository.ClubMemberReader
import com.weeth.domain.club.domain.service.ClubMemberPolicy
import com.weeth.domain.club.domain.service.ClubPermissionPolicy
import com.weeth.domain.club.fixture.ClubMemberTestFixture
import com.weeth.domain.session.application.dto.response.SessionInfosResponse
import com.weeth.domain.session.application.dto.response.SessionResponse
import com.weeth.domain.session.application.exception.EndBeforeStartException
import com.weeth.domain.session.application.exception.SessionNotFoundException
import com.weeth.domain.session.application.exception.SessionPeriodIncompleteException
import com.weeth.domain.session.application.mapper.SessionMapper
import com.weeth.domain.session.domain.repository.SessionRepository
import com.weeth.domain.session.fixture.SessionTestFixture
import com.weeth.domain.user.fixture.UserTestFixture
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.TemporalAdjusters

class GetSessionQueryServiceTest :
    DescribeSpec({
        val sessionRepository = mockk<SessionRepository>()
        val cardinalReader = mockk<CardinalReader>()
        val clubMemberReader = mockk<ClubMemberReader>()
        val clubMemberPolicy = mockk<ClubMemberPolicy>(relaxed = true)
        val clubPermissionPolicy = mockk<ClubPermissionPolicy>(relaxed = true)
        val sessionMapper = mockk<SessionMapper>()
        val queryService =
            GetSessionQueryService(
                sessionRepository,
                cardinalReader,
                clubMemberReader,
                clubMemberPolicy,
                clubPermissionPolicy,
                sessionMapper,
            )

        val clubId = 1L
        val userId = 10L

        beforeTest {
            clearMocks(
                sessionRepository,
                cardinalReader,
                clubMemberReader,
                clubMemberPolicy,
                clubPermissionPolicy,
                sessionMapper,
            )
        }

        describe("findSession") {
            it("존재하지 않는 세션이면 예외를 던진다") {
                every { sessionRepository.findByIdAndClubId(99L, clubId) } returns null

                shouldThrow<SessionNotFoundException> {
                    queryService.findSession(clubId, userId, 99L)
                }
            }

            it("어드민/리드는 admin 응답을 반환한다") {
                val session = SessionTestFixture.createSession()
                val adminMember = ClubMemberTestFixture.createAdminMember()
                val response = mockk<SessionResponse>()

                every { clubMemberPolicy.getActiveMember(clubId, userId) } returns adminMember
                every { sessionRepository.findByIdAndClubId(1L, clubId) } returns session
                every { sessionMapper.toAdminResponse(session) } returns response

                val result = queryService.findSession(clubId, userId, 1L)

                result shouldBe response
                verify(exactly = 0) { sessionMapper.toResponse(any(), any()) }
            }

            it("일반 멤버는 작성자의 멤버 기록으로 만든 일반 응답을 반환한다") {
                val creator = UserTestFixture.createActiveUser1(id = 20L)
                val creatorMember = ClubMemberTestFixture.createActiveMember(id = 5L, user = creator)
                val session = SessionTestFixture.createSession(user = creator)
                val member = ClubMemberTestFixture.createActiveMember()
                val response = mockk<SessionResponse>()

                every { clubMemberPolicy.getActiveMember(clubId, userId) } returns member
                every { sessionRepository.findByIdAndClubId(1L, clubId) } returns session
                every { clubMemberReader.findByClubIdAndUserId(clubId, 20L) } returns creatorMember
                every { sessionMapper.toResponse(session, creatorMember) } returns response

                val result = queryService.findSession(clubId, userId, 1L)

                result shouldBe response
                verify(exactly = 0) { sessionMapper.toAdminResponse(any()) }
            }
        }

        describe("findSessionInfos") {
            it("cardinal이 null이면 클럽 전체 세션을 반환한다") {
                val sessions = listOf(SessionTestFixture.createSession())
                val response = mockk<SessionInfosResponse>()

                every { sessionRepository.findAllByClubIdOrderByStartDesc(clubId) } returns sessions
                every { sessionMapper.toSingleGroupResponse(any()) } returns mockk(relaxed = true)
                every { sessionMapper.toInfos(any(), any()) } returns response

                val result = queryService.findSessionInfos(clubId, userId, null)

                result shouldBe response
                verify(exactly = 0) { cardinalReader.findByClubIdAndCardinalNumber(any(), any()) }
            }

            it("cardinal이 지정되면 해당 기수의 세션만 반환한다") {
                val cardinal = CardinalTestFixture.createCardinal(cardinalNumber = 3)
                val sessions = listOf(SessionTestFixture.createSession(cardinal = 3))
                val response = mockk<SessionInfosResponse>()

                every { cardinalReader.findByClubIdAndCardinalNumber(clubId, 3) } returns cardinal
                every { sessionRepository.findAllByClubIdAndCardinalOrderByStartDesc(clubId, 3) } returns sessions
                every { sessionMapper.toSingleGroupResponse(any()) } returns mockk(relaxed = true)
                every { sessionMapper.toInfos(any(), any()) } returns response

                val result = queryService.findSessionInfos(clubId, userId, 3)

                result shouldBe response
            }

            it("존재하지 않는 기수를 요청하면 예외를 던진다") {
                every { cardinalReader.findByClubIdAndCardinalNumber(clubId, 99) } returns null

                shouldThrow<CardinalNotFoundException> {
                    queryService.findSessionInfos(clubId, userId, 99)
                }
                verify(exactly = 0) { sessionRepository.findAllByClubIdAndCardinalOrderByStartDesc(any(), any()) }
            }

            context("기간(start/end)이 주어졌을 때") {
                val start = LocalDateTime.of(2026, 4, 1, 0, 0)
                val end = LocalDateTime.of(2026, 4, 30, 23, 59, 59)

                it("start만 전달하면 SessionPeriodIncompleteException을 던진다") {
                    shouldThrow<SessionPeriodIncompleteException> {
                        queryService.findSessionInfos(clubId, userId, null, start, null)
                    }
                }

                it("end만 전달하면 SessionPeriodIncompleteException을 던진다") {
                    shouldThrow<SessionPeriodIncompleteException> {
                        queryService.findSessionInfos(clubId, userId, null, null, end)
                    }
                }

                it("start가 end보다 늦으면 EndBeforeStartException을 던진다") {
                    shouldThrow<EndBeforeStartException> {
                        queryService.findSessionInfos(clubId, userId, null, end, start)
                    }
                    verify(
                        exactly = 0,
                    ) { sessionRepository.findAllByClubIdAndPeriodOrderByStartDesc(any(), any(), any()) }
                }

                it("기간에 걸친 반복 그룹은 그룹 전체 세션으로 집계하고, 단일 세션은 그대로 포함한다") {
                    val group = SessionTestFixture.createSessionGroup(id = 5L)
                    val inPeriod =
                        SessionTestFixture.createSession(
                            id = 1L,
                            sessionGroup = group,
                            start = LocalDateTime.of(2026, 4, 7, 10, 0),
                            end = LocalDateTime.of(2026, 4, 7, 12, 0),
                        )
                    val outOfPeriod =
                        SessionTestFixture.createSession(
                            id = 2L,
                            sessionGroup = group,
                            start = LocalDateTime.of(2026, 5, 5, 10, 0),
                            end = LocalDateTime.of(2026, 5, 5, 12, 0),
                        )
                    val single =
                        SessionTestFixture.createSession(
                            id = 3L,
                            start = LocalDateTime.of(2026, 4, 10, 10, 0),
                            end = LocalDateTime.of(2026, 4, 10, 12, 0),
                        )
                    val response = mockk<SessionInfosResponse>()

                    every { sessionRepository.findAllByClubIdAndPeriodOrderByStartDesc(clubId, start, end) } returns
                        listOf(single, inPeriod)
                    every { sessionRepository.findAllBySessionGroupIdInOrderByStartDesc(listOf(5L)) } returns
                        listOf(outOfPeriod, inPeriod)
                    every {
                        sessionRepository.findAllByClubIdAndPeriodOrderByStartDesc(
                            clubId,
                            neq(start),
                            neq(end),
                        )
                    } returns
                        emptyList()
                    every { sessionMapper.toGroupResponse(any(), any()) } returns mockk(relaxed = true)
                    every { sessionMapper.toSingleGroupResponse(any()) } returns mockk(relaxed = true)
                    every { sessionMapper.toInfos(any(), any()) } returns response

                    queryService.findSessionInfos(clubId, userId, null, start, end) shouldBe response

                    verify {
                        sessionMapper.toGroupResponse(
                            group,
                            match { it.size == 2 && it.toSet() == setOf(inPeriod, outOfPeriod) },
                        )
                    }
                    verify { sessionMapper.toSingleGroupResponse(single) }
                    verify(exactly = 0) { sessionRepository.findAllByClubIdOrderByStartDesc(any()) }
                }

                it("thisWeek는 조회 기간과 무관하게 이번 주 범위로 별도 조회한다") {
                    val weekStart =
                        LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).atStartOfDay()
                    val thisWeekSession =
                        SessionTestFixture.createSession(
                            id = 9L,
                            start = weekStart.plusHours(10),
                            end = weekStart.plusHours(12),
                        )
                    val response = mockk<SessionInfosResponse>()

                    every { sessionRepository.findAllByClubIdAndPeriodOrderByStartDesc(clubId, start, end) } returns
                        emptyList()
                    every {
                        sessionRepository.findAllByClubIdAndPeriodOrderByStartDesc(
                            clubId,
                            weekStart,
                            any(),
                        )
                    } returns
                        listOf(thisWeekSession)
                    every { sessionMapper.toInfos(any(), any()) } returns response

                    queryService.findSessionInfos(clubId, userId, null, start, end) shouldBe response

                    verify { sessionRepository.findAllByClubIdAndPeriodOrderByStartDesc(clubId, weekStart, any()) }
                    verify { sessionMapper.toInfos(listOf(thisWeekSession), emptyList()) }
                }

                it("cardinal과 함께 전달하면 기수+기간 조회를 사용한다") {
                    val cardinal = CardinalTestFixture.createCardinal(cardinalNumber = 3)

                    every { cardinalReader.findByClubIdAndCardinalNumber(clubId, 3) } returns cardinal
                    every {
                        sessionRepository.findAllByClubIdAndCardinalAndPeriodOrderByStartDesc(clubId, 3, any(), any())
                    } returns emptyList()
                    every { sessionMapper.toInfos(any(), any()) } returns mockk()

                    queryService.findSessionInfos(clubId, userId, 3, start, end)

                    verify {
                        sessionRepository.findAllByClubIdAndCardinalAndPeriodOrderByStartDesc(clubId, 3, start, end)
                    }
                    verify(
                        exactly = 0,
                    ) { sessionRepository.findAllByClubIdAndPeriodOrderByStartDesc(any(), any(), any()) }
                }
            }
        }
    })
