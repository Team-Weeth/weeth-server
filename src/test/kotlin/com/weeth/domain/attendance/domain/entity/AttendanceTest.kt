package com.weeth.domain.attendance.domain.entity

import com.weeth.domain.attendance.domain.enums.AttendanceStatus
import com.weeth.domain.attendance.fixture.AttendanceTestFixture.createActiveUser
import com.weeth.domain.attendance.fixture.AttendanceTestFixture.createAttendance
import com.weeth.domain.club.domain.entity.ClubMember
import com.weeth.domain.club.fixture.ClubMemberTestFixture
import com.weeth.domain.session.fixture.SessionTestFixture
import com.weeth.domain.session.fixture.SessionTestFixture.createOneDaySession
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.time.LocalDate
import java.time.LocalDateTime

class AttendanceTest :
    DescribeSpec({

        val session = createOneDaySession(LocalDate.now(), 1, 1234, "테스트")

        describe("attend") {
            it("상태를 ATTEND로 변경한다") {
                val user = createActiveUser("테스트유저")
                val attendance =
                    createAttendance(
                        session,
                        ClubMemberTestFixture.createActiveMember(club = session.club, user = user),
                    )

                attendance.attend()

                attendance.status shouldBe AttendanceStatus.ATTEND
            }
        }

        describe("close") {
            it("상태를 ABSENT로 변경한다") {
                val user = createActiveUser("테스트유저")
                val attendance =
                    createAttendance(
                        session,
                        ClubMemberTestFixture.createActiveMember(club = session.club, user = user),
                    )

                attendance.close()

                attendance.status shouldBe AttendanceStatus.ABSENT
            }
        }

        describe("isPending") {
            it("상태가 PENDING이면 true를 반환한다") {
                val user = createActiveUser("테스트유저")
                val attendance =
                    createAttendance(
                        session,
                        ClubMemberTestFixture.createActiveMember(club = session.club, user = user),
                    )

                attendance.isPending() shouldBe true
            }

            it("상태가 PENDING이 아니면 false를 반환한다") {
                val user = createActiveUser("테스트유저")
                val attendance =
                    createAttendance(
                        session,
                        ClubMemberTestFixture.createActiveMember(club = session.club, user = user),
                    )
                attendance.attend()

                attendance.isPending() shouldBe false
            }
        }

        describe("isWrong") {
            it("코드가 일치하지 않으면 true를 반환한다") {
                val user = createActiveUser("테스트유저")
                val attendance =
                    createAttendance(
                        session,
                        ClubMemberTestFixture.createActiveMember(club = session.club, user = user),
                    )

                attendance.isWrong(9999) shouldBe true
            }

            it("코드가 일치하면 false를 반환한다") {
                val user = createActiveUser("테스트유저")
                val attendance =
                    createAttendance(
                        session,
                        ClubMemberTestFixture.createActiveMember(club = session.club, user = user),
                    )

                attendance.isWrong(1234) shouldBe false
            }
        }
        describe("isShownAsAttendee") {
            val start = LocalDateTime.of(2026, 3, 1, 10, 0)
            val target = SessionTestFixture.createSession(start = start, end = start.plusHours(2))

            fun attendanceOf(apply: Attendance.() -> Unit = {}) =
                createAttendance(target, ClubMemberTestFixture.createActiveMember(club = target.club)).apply(apply)

            it("출석 체크 전에는 PENDING만 노출한다") {
                val before = start.minusMinutes(11)
                attendanceOf().isShownAsAttendee(before) shouldBe true
                attendanceOf { attend() }.isShownAsAttendee(before) shouldBe false
                attendanceOf { absent() }.isShownAsAttendee(before) shouldBe false
            }

            it("출석 체크 시작 이후에는 ATTEND만 노출한다") {
                val after = start.minusMinutes(10)
                attendanceOf().isShownAsAttendee(after) shouldBe false
                attendanceOf { attend() }.isShownAsAttendee(after) shouldBe true
                attendanceOf { absent() }.isShownAsAttendee(after) shouldBe false
            }
        }

        describe("rollbackMemberCount") {
            val target = SessionTestFixture.createSession()

            it("ATTEND면 멤버 출석 수를, ABSENT면 결석 수를 하나 되돌리고, PENDING이면 아무것도 바꾸지 않는다") {
                val member = mockk<ClubMember>(relaxed = true)
                every { member.club } returns target.club

                fun attendanceOf(apply: Attendance.() -> Unit = {}) = createAttendance(target, member).apply(apply)

                attendanceOf { attend() }.rollbackMemberCount()
                attendanceOf { absent() }.rollbackMemberCount()
                attendanceOf().rollbackMemberCount()

                verify(exactly = 1) { member.removeAttend() }
                verify(exactly = 1) { member.removeAbsent() }
            }
        }
    })
