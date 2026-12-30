package com.weeth.domain.club.domain.entity

import com.weeth.domain.club.domain.enums.MemberRole
import com.weeth.domain.club.domain.enums.MemberStatus
import com.weeth.domain.club.domain.enums.PositionColor
import com.weeth.domain.club.domain.enums.PrimaryContact
import com.weeth.domain.club.domain.vo.ClubContact
import com.weeth.domain.user.domain.entity.UserProfile
import com.weeth.domain.user.fixture.UserTestFixture
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.time.LocalDateTime

class ClubMemberTest :
    StringSpec({
        val club =
            Club.create(
                name = "리츠",
                code = "LEETS001",
                schoolName = "가천대학교",
                clubContact =
                    ClubContact.from(
                        email = "leets@test.com",
                        phoneNumber = "01000000000",
                        primaryContact = PrimaryContact.PHONE,
                    ),
            )
        val user = UserTestFixture.createActiveUser1()

        "ClubMember 생성 — 기본 상태는 WAITING, 역할은 USER, 패널티 횟수는 0" {
            val member = ClubMember(club = club, user = user)

            member.memberStatus shouldBe MemberStatus.WAITING
            member.memberRole shouldBe MemberRole.USER
            member.penaltyCount shouldBe 0
        }

        "accept — 상태를 ACTIVE로 전환한다" {
            val member = ClubMember(club = club, user = user)

            member.accept()

            member.memberStatus shouldBe MemberStatus.ACTIVE
        }

        "currentProfileImageStorageKey — 프로필 사진을 쓰고, 프로필이 없으면 이전 멤버 사진 대신 null을 반환한다" {
            val member = ClubMember(club = club, user = user).apply { updateProfileImageUrl("legacy.png") }

            member.currentProfileImageStorageKey() shouldBe null

            val profile = UserProfile.create(user = user, name = "프로필", profileImageStorageKey = "profile.png")
            member.assignProfile(profile)
            member.currentProfileImageStorageKey() shouldBe "profile.png"
        }

        "currentProfileImageStorageKey — 프로필 사진을 지우면 이전 멤버 사진으로 돌아가지 않는다" {
            val profile = UserProfile.create(user = user, name = "프로필", profileImageStorageKey = "profile.png")
            val member =
                ClubMember(club = club, user = user).apply {
                    updateProfileImageUrl("legacy.png")
                    assignProfile(profile)
                }

            profile.removeProfileImage()

            member.currentProfileImageStorageKey() shouldBe null
        }

        "ban — 상태를 BANNED로 전환한다" {
            val member = ClubMember(club = club, user = user)

            member.ban()

            member.memberStatus shouldBe MemberStatus.BANNED
        }

        "leave — ACTIVE 상태에서 LEFT로 전환하고 leftAt, hardDeleteAfter를 설정한다" {
            val member = ClubMember(club = club, user = user)
            member.accept()
            val now = LocalDateTime.of(2026, 5, 19, 12, 0)

            member.leave(now)

            member.memberStatus shouldBe MemberStatus.LEFT
            member.leftAt shouldBe now
            member.hardDeleteAfter shouldBe now.plusDays(30)
        }

        "isActive — ACTIVE 상태일 때 true" {
            val member = ClubMember(club = club, user = user)
            member.accept()

            member.isActive() shouldBe true
        }

        "isActive — WAITING 상태일 때 false" {
            val member = ClubMember(club = club, user = user)

            member.isActive() shouldBe false
        }

        "updateRole — 역할을 ADMIN으로 변경한다" {
            val member = ClubMember(club = club, user = user)

            member.updateRole(MemberRole.ADMIN)

            member.memberRole shouldBe MemberRole.ADMIN
            member.isAdminOrLead() shouldBe true
        }

        "isAdmin — USER 역할일 때 false" {
            val member = ClubMember(club = club, user = user)

            member.isAdminOrLead() shouldBe false
        }

        "attend/absent — 출석 통계를 올바르게 계산한다" {
            val member = ClubMember(club = club, user = user)
            member.attend()
            member.attend()
            member.absent()

            member.attendanceStats.attendanceCount shouldBe 2
            member.attendanceStats.absenceCount shouldBe 1
            member.attendanceStats.attendanceRate shouldBe (2 * 100 / 3)
        }

        "removeAttend — 출석 카운트를 감소시킨다" {
            val member = ClubMember(club = club, user = user)
            member.attend()
            member.attend()

            member.removeAttend()

            member.attendanceStats.attendanceCount shouldBe 1
        }

        "removeAbsent — 결석 카운트를 감소시킨다" {
            val member = ClubMember(club = club, user = user)
            member.absent()

            member.removeAbsent()

            member.attendanceStats.absenceCount shouldBe 0
        }

        "resetAttendanceStats — 출석 통계를 초기화한다" {
            val member = ClubMember(club = club, user = user)
            member.attend()
            member.attend()
            member.absent()

            member.resetAttendanceStats()

            member.attendanceStats.attendanceCount shouldBe 0
            member.attendanceStats.absenceCount shouldBe 0
            member.attendanceStats.attendanceRate shouldBe 0
        }

        "incrementWarningCount — 경고 threshold 누적 시 패널티 1회로 자동 전환되고 경고는 초기화된다" {
            val member = ClubMember(club = club, user = user)
            val threshold = ClubMember.WARNING_TO_PENALTY_THRESHOLD

            repeat(threshold) { member.incrementWarningCount() }

            member.warningCount shouldBe 0
            member.penaltyCount shouldBe 1
        }

        "incrementWarningCount — 경고 threshold 미만은 전환 없이 warningCount만 증가한다" {
            val member = ClubMember(club = club, user = user)
            val threshold = ClubMember.WARNING_TO_PENALTY_THRESHOLD

            repeat(threshold - 1) { member.incrementWarningCount() }

            member.warningCount shouldBe threshold - 1
            member.penaltyCount shouldBe 0
        }

        "incrementWarningCount — 경고 threshold 초과 누적 시 패널티 1회 전환 후 나머지 경고가 남는다" {
            val member = ClubMember(club = club, user = user)
            val threshold = ClubMember.WARNING_TO_PENALTY_THRESHOLD

            repeat(threshold + 1) { member.incrementWarningCount() }

            member.warningCount shouldBe 1
            member.penaltyCount shouldBe 1
        }

        "incrementPenaltyCount — 패널티를 증가시킨다" {
            val member = ClubMember(club = club, user = user)

            member.incrementPenaltyCount()
            member.incrementPenaltyCount()

            member.penaltyCount shouldBe 2
        }

        "decrementPenaltyCount — 패널티를 감소시킨다" {
            val member = ClubMember(club = club, user = user)
            member.incrementPenaltyCount()

            member.decrementPenaltyCount()

            member.penaltyCount shouldBe 0
        }

        "decrementPenaltyCount — 0일 때 감소해도 0을 유지한다" {
            val member = ClubMember(club = club, user = user)

            member.decrementPenaltyCount()

            member.penaltyCount shouldBe 0
        }

        "accept — WAITING이 아닌 상태에서 호출 시 예외가 발생한다" {
            val member = ClubMember(club = club, user = user)
            member.accept()

            shouldThrow<IllegalStateException> {
                member.accept()
            }
        }

        "ban — 이미 BANNED 상태에서 호출 시 예외가 발생한다" {
            val member = ClubMember(club = club, user = user)
            member.ban()

            shouldThrow<IllegalStateException> {
                member.ban()
            }
        }

        "ban — LEFT 상태에서 호출 시 예외가 발생한다" {
            val member = ClubMember(club = club, user = user)
            member.accept()
            member.leave(LocalDateTime.now())

            shouldThrow<IllegalStateException> {
                member.ban()
            }
        }

        "leave — ACTIVE가 아닌 상태에서 호출 시 예외가 발생한다" {
            val member = ClubMember(club = club, user = user)

            shouldThrow<IllegalStateException> {
                member.leave(LocalDateTime.now())
            }
        }

        "leave — LEFT 상태에서 재호출 시 예외가 발생하고 탈퇴 메타데이터를 유지한다" {
            val member = ClubMember(club = club, user = user)
            member.accept()
            val leftAt = LocalDateTime.of(2026, 5, 19, 12, 0)
            member.leave(leftAt)

            shouldThrow<IllegalStateException> {
                member.leave(leftAt.plusDays(1))
            }

            member.memberStatus shouldBe MemberStatus.LEFT
            member.leftAt shouldBe leftAt
            member.hardDeleteAfter shouldBe leftAt.plusDays(30)
        }

        "releaseLead — LEAD 멤버를 ADMIN으로 변경한다" {
            val member = ClubMember(club = club, user = user, memberRole = MemberRole.LEAD)

            member.releaseLead()

            member.memberRole shouldBe MemberRole.ADMIN
        }

        "releaseLead — LEAD가 아닌 멤버가 호출하면 예외가 발생한다" {
            val member = ClubMember(club = club, user = user, memberRole = MemberRole.ADMIN)

            shouldThrow<IllegalStateException> {
                member.releaseLead()
            }
        }

        "assignLead — 멤버를 LEAD로 변경한다" {
            val member = ClubMember(club = club, user = user)
            member.accept()

            member.assignLead()

            member.memberRole shouldBe MemberRole.LEAD
        }

        "updateRole — LEAD로 직접 변경 시도하면 예외가 발생한다" {
            val member = ClubMember(club = club, user = user)

            shouldThrow<IllegalStateException> {
                member.updateRole(MemberRole.LEAD)
            }
        }

        "updateRole — LEAD 멤버의 역할을 직접 변경 시도하면 예외가 발생한다" {
            val member = ClubMember(club = club, user = user, memberRole = MemberRole.LEAD)

            shouldThrow<IllegalStateException> {
                member.updateRole(MemberRole.ADMIN)
            }
        }

        "assignPosition — 같은 동아리의 포지션 옵션을 지정한다" {
            val member = ClubMember(club = club, user = user)
            val option =
                ClubPositionOption.create(
                    club = club,
                    name = "백엔드",
                    color = PositionColor.PRIMARY,
                    displayOrder = 0,
                )

            member.assignPosition(option)

            member.positionOption shouldBe option
        }

        "assignPosition — 다른 동아리의 포지션 옵션을 지정하면 예외가 발생한다" {
            val member = ClubMember(club = club, user = user)
            val otherClub =
                Club.create(
                    name = "다른 동아리",
                    code = "OTHER001",
                    schoolName = "가천대학교",
                    clubContact =
                        ClubContact.from(
                            email = "other@test.com",
                            phoneNumber = "01000000001",
                            primaryContact = PrimaryContact.PHONE,
                        ),
                )
            val otherClubOption =
                ClubPositionOption.create(
                    club = otherClub,
                    name = "프론트엔드",
                    color = PositionColor.SECONDARY,
                    displayOrder = 0,
                )

            shouldThrow<IllegalStateException> {
                member.assignPosition(otherClubOption)
            }
            member.positionOption shouldBe null
        }

        "assignPosition — null을 전달하면 포지션을 해제한다" {
            val member = ClubMember(club = club, user = user)
            val option =
                ClubPositionOption.create(
                    club = club,
                    name = "백엔드",
                    color = PositionColor.PRIMARY,
                    displayOrder = 0,
                )
            member.assignPosition(option)

            member.assignPosition(null)

            member.positionOption shouldBe null
        }
    })
