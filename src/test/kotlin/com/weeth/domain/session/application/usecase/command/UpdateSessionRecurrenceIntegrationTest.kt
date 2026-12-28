package com.weeth.domain.session.application.usecase.command

import com.ninjasquad.springmockk.MockkBean
import com.weeth.config.TestContainersConfig
import com.weeth.domain.attendance.domain.repository.AttendanceRepository
import com.weeth.domain.cardinal.domain.entity.Cardinal
import com.weeth.domain.cardinal.domain.repository.CardinalRepository
import com.weeth.domain.club.domain.entity.Club
import com.weeth.domain.club.domain.entity.ClubMember
import com.weeth.domain.club.domain.entity.ClubMemberCardinal
import com.weeth.domain.club.domain.enums.MemberRole
import com.weeth.domain.club.domain.enums.MemberStatus
import com.weeth.domain.club.domain.repository.ClubMemberCardinalRepository
import com.weeth.domain.club.domain.repository.ClubMemberRepository
import com.weeth.domain.club.domain.repository.ClubRepository
import com.weeth.domain.club.fixture.ClubTestFixture
import com.weeth.domain.file.domain.port.FileAccessUrlPort
import com.weeth.domain.schedule.application.usecase.query.GetScheduleQueryService
import com.weeth.domain.schedule.domain.enums.Type
import com.weeth.domain.session.application.dto.request.SessionCreateRequest
import com.weeth.domain.session.application.dto.request.SessionRecurrenceOption
import com.weeth.domain.session.application.dto.request.SessionUpdateRequest
import com.weeth.domain.session.domain.entity.Session
import com.weeth.domain.session.domain.enums.RecurrenceType
import com.weeth.domain.session.domain.enums.UpdateScope
import com.weeth.domain.session.domain.repository.SessionGroupRepository
import com.weeth.domain.session.domain.repository.SessionRepository
import com.weeth.domain.user.domain.entity.User
import com.weeth.domain.user.domain.enums.Status
import com.weeth.domain.user.domain.repository.UserRepository
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.test.context.ActiveProfiles
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * 정기모임 수정의 반복 회차 재생성이 실제 DB 제약(uk_session_group_start, FK) 안에서 커밋되는지 검증한다.
 * 테스트 트랜잭션 없이 UseCase 트랜잭션을 그대로 커밋해 flush 순서 문제를 드러낸다.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestContainersConfig::class)
class UpdateSessionRecurrenceIntegrationTest(
    private val createSessionUseCase: CreateSessionUseCase,
    private val updateSessionUseCase: UpdateSessionUseCase,
    private val getScheduleQueryService: GetScheduleQueryService,
    private val sessionRepository: SessionRepository,
    private val sessionGroupRepository: SessionGroupRepository,
    private val attendanceRepository: AttendanceRepository,
    private val clubRepository: ClubRepository,
    private val clubMemberRepository: ClubMemberRepository,
    private val clubMemberCardinalRepository: ClubMemberCardinalRepository,
    private val cardinalRepository: CardinalRepository,
    private val userRepository: UserRepository,
    @MockkBean(relaxed = true) private val fileAccessUrlPort: FileAccessUrlPort,
) : DescribeSpec() {
    // 출석 진행 중 판정에 걸리지 않도록 먼 미래의 월요일을 기준으로 한다
    private val firstStart = LocalDateTime.of(2027, 1, 4, 10, 0)

    init {
        describe("반복 정기모임 수정 (실제 DB)") {
            it("종료일 변경: 같은 그룹·같은 시작 시각의 이후 회차를 지우고 다시 만들어도 유니크 제약을 위반하지 않는다") {
                val ctx = createContext("END")
                ctx.createWeekly(endDate = LocalDate.of(2027, 1, 18)) // 1/4, 1/11, 1/18
                val first = ctx.sessions().first()
                val originalIds = ctx.sessions().map { it.id }

                updateSessionUseCase.update(
                    ctx.club.id,
                    first.id,
                    update(recurrenceEndDate = LocalDate.of(2027, 2, 1)),
                    ctx.admin.id,
                    UpdateScope.THIS_AND_FUTURE,
                )

                val sessions = ctx.sessions()
                sessions.map { it.start } shouldContainExactly
                    (0L..4L).map { firstStart.plusWeeks(it) } // 1/4 ~ 2/1
                // 첫 회차는 유지되고, 1/11·1/18은 같은 시작 시각으로 새로 만들어졌다
                sessions.first().id shouldBe first.id
                sessions.drop(1).none { it.id in originalIds.drop(1) } shouldBe true
                sessions.map { it.sessionGroup?.id }.distinct() shouldHaveSize 1
                sessionGroupRepository
                    .findById(checkNotNull(sessions.first().sessionGroup).id)
                    .orElseThrow()
                    .recurrenceEndDate shouldBe LocalDate.of(2027, 2, 1)
                sessions.forEach { ctx.attendanceMemberIds(it) shouldBe ctx.memberIds(1) }
            }

            it("시작을 이후 회차 자리로 옮기며 종료일을 바꿔도 유니크 제약을 위반하지 않는다") {
                val ctx = createContext("MOVE")
                ctx.createWeekly(endDate = LocalDate.of(2027, 1, 18)) // 1/4, 1/11, 1/18
                val first = ctx.sessions().first()
                val moved = firstStart.plusWeeks(1) // 1/11 = 두 번째 회차 자리

                updateSessionUseCase.update(
                    ctx.club.id,
                    first.id,
                    SessionUpdateRequest(
                        title = null,
                        content = null,
                        location = null,
                        start = moved,
                        end = moved.plusHours(2),
                        recurrenceEndDate = LocalDate.of(2027, 1, 25),
                    ),
                    ctx.admin.id,
                    UpdateScope.THIS_AND_FUTURE,
                )

                val sessions = ctx.sessions()
                sessions.map { it.start } shouldContainExactly (1L..3L).map { firstStart.plusWeeks(it) } // 1/11 ~ 1/25
                sessions.first().id shouldBe first.id
                sessions.forEach { ctx.attendanceMemberIds(it) shouldBe ctx.memberIds(1) }
            }

            it("반복 해제: 이전 회차가 없으면 세션의 그룹 참조를 끊고 그룹을 삭제해도 FK를 위반하지 않는다") {
                val ctx = createContext("NONE")
                ctx.createWeekly(endDate = LocalDate.of(2027, 1, 18))
                val first = ctx.sessions().first()
                val groupId = checkNotNull(first.sessionGroup).id

                updateSessionUseCase.update(
                    ctx.club.id,
                    first.id,
                    update(recurrenceType = SessionRecurrenceOption.NONE),
                    ctx.admin.id,
                    UpdateScope.THIS_AND_FUTURE,
                )

                val sessions = ctx.sessions()
                sessions.map { it.id } shouldContainExactly listOf(first.id)
                sessions.single().sessionGroup.shouldBeNull()
                sessionGroupRepository.findById(groupId).isPresent shouldBe false
                ctx.attendanceMemberIds(sessions.single()) shouldBe ctx.memberIds(1)
            }

            it("반복 해제: 이전 회차가 있으면 그룹을 남기고 종료일을 이전 마지막 회차로 앞당긴다") {
                val ctx = createContext("TRUNC")
                ctx.createWeekly(endDate = LocalDate.of(2027, 1, 18))
                val second = ctx.sessions()[1]
                val groupId = checkNotNull(second.sessionGroup).id

                updateSessionUseCase.update(
                    ctx.club.id,
                    second.id,
                    update(recurrenceType = SessionRecurrenceOption.NONE),
                    ctx.admin.id,
                    UpdateScope.THIS_AND_FUTURE,
                )

                val sessions = ctx.sessions()
                sessions.map { it.start } shouldContainExactly listOf(firstStart, firstStart.plusWeeks(1))
                sessions[0].sessionGroup?.id shouldBe groupId
                sessions[1].sessionGroup.shouldBeNull()
                sessionGroupRepository.findById(groupId).orElseThrow().recurrenceEndDate shouldBe
                    LocalDate.of(2027, 1, 4)
            }

            it("어드민 상세의 변경 가능 여부: 출석 처리 전에는 첫 회차만 반복 유형을 바꿀 수 있다") {
                val ctx = createContext("CHG")
                ctx.createWeekly(endDate = LocalDate.of(2027, 1, 18))
                val (first, second) = ctx.sessions()

                val firstDetail =
                    getScheduleQueryService.findDetailByAdmin(
                        ctx.club.id,
                        ctx.admin.id,
                        first.id,
                        Type.SESSION,
                    )
                val secondDetail =
                    getScheduleQueryService.findDetailByAdmin(ctx.club.id, ctx.admin.id, second.id, Type.SESSION)

                firstDetail.cardinalChangeable shouldBe true
                firstDetail.recurrenceChangeable shouldBe true
                firstDetail.recurrenceTypeChangeable shouldBe true
                secondDetail.recurrenceChangeable shouldBe true
                secondDetail.recurrenceTypeChangeable shouldBe false
            }

            it("반복 유형 변경과 기수 변경을 함께 해도 출석(session, member) 유니크 제약을 위반하지 않는다") {
                val ctx = createContext("TYPE")
                ctx.createWeekly(endDate = LocalDate.of(2027, 1, 18))
                val first = ctx.sessions().first()

                updateSessionUseCase.update(
                    ctx.club.id,
                    first.id,
                    update(
                        cardinal = 2,
                        recurrenceType = SessionRecurrenceOption.DAILY,
                        recurrenceEndDate = LocalDate.of(2027, 1, 6),
                    ),
                    ctx.admin.id,
                    UpdateScope.THIS_AND_FUTURE,
                )

                val sessions = ctx.sessions()
                sessions.map { it.start } shouldContainExactly
                    (0L..2L).map { firstStart.plusDays(it) } // 1/4 ~ 1/6
                sessions.all { it.cardinal == 2 } shouldBe true
                val group =
                    sessionGroupRepository
                        .findById(
                            checkNotNull(sessions.first().sessionGroup).id,
                        ).orElseThrow()
                group.recurrenceType shouldBe RecurrenceType.DAILY
                group.cardinal shouldBe 2
                sessions.forEach { ctx.attendanceMemberIds(it) shouldBe ctx.memberIds(2) }
            }
        }
    }

    private inner class Context(
        val club: Club,
        val admin: User,
        val membersByCardinal: Map<Int, List<ClubMember>>,
    ) {
        fun createWeekly(endDate: LocalDate) {
            createSessionUseCase.create(
                club.id,
                SessionCreateRequest(
                    title = "주간 정기모임",
                    content = null,
                    location = null,
                    cardinal = 1,
                    start = firstStart,
                    end = firstStart.plusHours(2),
                    recurrenceType = RecurrenceType.WEEKLY,
                    recurrenceEndDate = endDate,
                ),
                admin.id,
            )
        }

        // sessionGroup을 fetch join으로 함께 읽어 트랜잭션 밖에서도 그룹 ID를 확인한다
        fun sessions(): List<Session> = sessionRepository.findAllByClubIdOrderByStartDesc(club.id).sortedBy { it.start }

        fun attendanceMemberIds(session: Session): Set<Long> =
            attendanceRepository.findAllBySessionIn(listOf(session)).map { it.clubMember.id }.toSet()

        fun memberIds(cardinal: Int): Set<Long> = membersByCardinal.getValue(cardinal).map { it.id }.toSet()
    }

    private fun createContext(key: String): Context {
        val suffix = "$key-${System.nanoTime()}"
        val club = clubRepository.save(ClubTestFixture.createClub(name = "정기모임 수정 $suffix", code = "SES-$suffix"))
        val admin = saveUser("관리자-$suffix", "admin-$suffix@test.com")
        clubMemberRepository.save(ClubMember(club, admin, MemberStatus.ACTIVE, MemberRole.ADMIN))

        val membersByCardinal =
            listOf(1, 2).associateWith { number ->
                val cardinal = cardinalRepository.save(Cardinal.create(club, cardinalNumber = number))
                (1..2).map { index ->
                    val user = saveUser("회원$number-$index-$key", "member-$suffix-$number-$index@test.com")
                    clubMemberRepository
                        .save(ClubMember(club, user, MemberStatus.ACTIVE, MemberRole.USER))
                        .also { clubMemberCardinalRepository.save(ClubMemberCardinal.create(it, cardinal)) }
                }
            }
        return Context(club, admin, membersByCardinal)
    }

    private fun saveUser(
        name: String,
        email: String,
    ): User = userRepository.save(User.create(name = name, email = email, status = Status.ACTIVE))

    private fun update(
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
}
