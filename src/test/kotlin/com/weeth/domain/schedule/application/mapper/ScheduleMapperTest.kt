package com.weeth.domain.schedule.application.mapper

import com.weeth.domain.attendance.fixture.AttendanceTestFixture
import com.weeth.domain.club.domain.entity.ClubMember
import com.weeth.domain.club.fixture.ClubMemberTestFixture
import com.weeth.domain.club.fixture.ClubTestFixture
import com.weeth.domain.file.domain.port.FileAccessUrlPort
import com.weeth.domain.schedule.application.dto.response.ScheduleAttendanceStatus
import com.weeth.domain.schedule.fixture.ScheduleCalendarTestFixture
import com.weeth.domain.schedule.fixture.ScheduleTestFixture
import com.weeth.domain.session.domain.enums.SessionStatus
import com.weeth.domain.session.fixture.SessionTestFixture
import com.weeth.domain.user.application.dto.response.UserInfo
import com.weeth.domain.user.domain.entity.UserProfile
import com.weeth.domain.user.fixture.UserTestFixture
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import java.time.LocalDateTime

class ScheduleMapperTest :
    StringSpec({
        val fileAccessUrlPort = mockk<FileAccessUrlPort>()
        every { fileAccessUrlPort.resolve(any()) } answers { "https://cdn/${firstArg<String>()}" }
        val mapper = ScheduleMapper(fileAccessUrlPort)

        val club = ClubTestFixture.createClub(id = 1L)

        fun createMember(
            legacyImage: String? = null,
            profileImage: String? = null,
            hasProfile: Boolean = true,
            studentInfoPublic: Boolean = true,
        ): ClubMember {
            val user =
                UserTestFixture.createActiveUser1(id = 10L).apply {
                    update(department = "컴퓨터공학과")
                    updatePrivacy(studentInfoPublic = studentInfoPublic)
                }
            return ClubMemberTestFixture.createActiveMember(id = 5L, club = club, user = user).apply {
                updateProfileImageUrl(legacyImage)
                if (hasProfile) {
                    assignProfile(UserProfile.create(user = user, name = "프로필", profileImageStorageKey = profileImage))
                }
            }
        }

        "정기모임 일정 응답에는 세션 상태가 담긴다" {
            val session = SessionTestFixture.createSession(status = SessionStatus.CLOSED)

            mapper.toResponse(session).sessionStatus shouldBe SessionStatus.CLOSED
        }

        "일반 일정 응답의 세션 상태는 null이다" {
            mapper.toResponse(ScheduleTestFixture.createEvent()).sessionStatus shouldBe null
        }

        "일반 일정 응답에는 일정이 속한 캘린더 ID가 담긴다" {
            val event =
                ScheduleTestFixture.createEvent(
                    calendar = ScheduleCalendarTestFixture.createCalendar(id = 115L),
                )

            mapper.toResponse(event).calendarId shouldBe 115L
            mapper.toDetailResponse(event, null).calendarId shouldBe 115L
            mapper.toAdminDetailResponse(event, null).calendarId shouldBe 115L
        }

        "정기모임 일정 응답에는 세션 캘린더 ID가 담긴다" {
            val session = SessionTestFixture.createSession(calendarId = 102L)

            mapper.toResponse(session).calendarId shouldBe 102L
            mapper.toAdminDetailResponse(session, null, emptyList()).calendarId shouldBe 102L
        }

        "주최자의 멤버 ID와 프로필 사진이 일반 일정·정기모임 상세에 담긴다" {
            val member = createMember(profileImage = "profile.png")
            val event = ScheduleTestFixture.createEvent(user = member.user)
            val session = SessionTestFixture.createSession(user = member.user)

            val details =
                listOf(
                    mapper.toDetailResponse(event, member),
                    mapper.toDetailResponse(session, member, emptyList(), ScheduleAttendanceStatus.UPCOMING, null),
                )
            val adminDetails =
                listOf(
                    mapper.toAdminDetailResponse(event, member),
                    mapper.toAdminDetailResponse(session, member, emptyList()),
                )

            details.map { it.creatorProfileImageUrl }.distinct() shouldBe listOf("https://cdn/profile.png")
            details.map { it.creatorClubMemberId }.distinct() shouldBe listOf(5L)
            adminDetails.map { it.creatorProfileImageUrl }.distinct() shouldBe listOf("https://cdn/profile.png")
            adminDetails.map { it.creatorClubMemberId }.distinct() shouldBe listOf(5L)
        }

        "주최자의 멤버 기록이 없으면 어드민은 실명, 유저는 탈퇴한 사용자로 담고 멤버 ID와 사진은 null이다" {
            val event = ScheduleTestFixture.createEvent(user = UserTestFixture.createActiveUser1(id = 10L))

            val response = mapper.toAdminDetailResponse(event, null)

            response.creatorName shouldBe "적순"
            response.creatorClubMemberId shouldBe null
            response.creatorProfileImageUrl shouldBe null
            mapper.toDetailResponse(event, null).creatorName shouldBe UserInfo.ANONYMOUS_USER_NAME
            mapper.toDetailResponse(event, null).creatorProfileImageUrl shouldBe null
        }

        "주최자 정보가 없는 일정의 주최자 이름은 null이다" {
            val event = ScheduleTestFixture.createEvent(user = null)

            mapper.toDetailResponse(event, null).creatorName shouldBe null
            mapper.toAdminDetailResponse(event, null).creatorName shouldBe null
        }

        "탈퇴한 주최자는 멤버 ID만 담고 사진은 null이다" {
            val member = createMember(profileImage = "profile.png").apply { leave(LocalDateTime.now()) }

            val response = mapper.toAdminDetailResponse(ScheduleTestFixture.createEvent(user = member.user), member)

            response.creatorClubMemberId shouldBe 5L
            response.creatorProfileImageUrl shouldBe null
        }

        "활동 중이 아닌 멤버의 ID는 유저 응답에서 null이고 어드민 응답에는 담긴다" {
            val left = createMember().apply { leave(LocalDateTime.now()) }
            val banned = createMember().apply { ban() }
            val session = SessionTestFixture.createSession(club = club, user = left.user)

            listOf(left, banned).forEach { member ->
                val event = ScheduleTestFixture.createEvent(user = member.user)
                val attendances = listOf(AttendanceTestFixture.createAttendance(session, member))
                val detail =
                    mapper.toDetailResponse(session, member, attendances, ScheduleAttendanceStatus.UPCOMING, null)
                val adminDetail = mapper.toAdminDetailResponse(session, member, attendances)

                mapper.toDetailResponse(event, member).creatorClubMemberId shouldBe null
                detail.creatorClubMemberId shouldBe null
                detail.attendees?.map { it.clubMemberId } shouldBe listOf(null)
                adminDetail.creatorClubMemberId shouldBe 5L
                adminDetail.attendees?.map { it.clubMemberId } shouldBe listOf(5L)
            }
        }

        "탈퇴한 멤버의 이름은 유저 응답에서 탈퇴한 사용자이고 어드민 응답에서는 실명이다" {
            val left = createMember().apply { leave(LocalDateTime.now()) }
            val event = ScheduleTestFixture.createEvent(user = left.user)
            val session = SessionTestFixture.createSession(club = club, user = left.user)
            val attendances = listOf(AttendanceTestFixture.createAttendance(session, left))

            val detail = mapper.toDetailResponse(session, left, attendances, ScheduleAttendanceStatus.UPCOMING, null)
            val adminDetail = mapper.toAdminDetailResponse(session, left, attendances)

            mapper.toDetailResponse(event, left).creatorName shouldBe UserInfo.ANONYMOUS_USER_NAME
            detail.creatorName shouldBe UserInfo.ANONYMOUS_USER_NAME
            detail.attendees?.map { it.name to it.department } shouldBe listOf(UserInfo.ANONYMOUS_USER_NAME to null)
            mapper.toAdminDetailResponse(event, left).creatorName shouldBe "적순"
            adminDetail.creatorName shouldBe "적순"
            adminDetail.attendees?.map { it.name to it.department } shouldBe listOf("적순" to "컴퓨터공학과")
        }

        "학과는 유저 응답에서 학적 정보를 공개한 멤버만 담기고 어드민 응답에는 항상 담긴다" {
            val session = SessionTestFixture.createSession(club = club)
            val members = listOf(createMember(), createMember(studentInfoPublic = false))
            val attendances = members.map { AttendanceTestFixture.createAttendance(session, it) }

            val detail = mapper.toDetailResponse(session, null, attendances, ScheduleAttendanceStatus.UPCOMING, null)
            val adminDetail = mapper.toAdminDetailResponse(session, null, attendances)

            detail.attendees?.map { it.department } shouldBe listOf("컴퓨터공학과", null)
            adminDetail.attendees?.map { it.department } shouldBe listOf("컴퓨터공학과", "컴퓨터공학과")
        }

        "활동 중인 참석자의 멤버 ID는 유저 응답에 담긴다" {
            val session = SessionTestFixture.createSession(club = club)
            val attendances = listOf(AttendanceTestFixture.createAttendance(session, createMember()))

            mapper
                .toDetailResponse(session, null, attendances, ScheduleAttendanceStatus.UPCOMING, null)
                .attendees
                ?.map { it.clubMemberId } shouldBe listOf(5L)
        }

        "참석자 사진은 멀티프로필 사진이고, 프로필이 없는 멤버만 기존 멤버 사진을 쓴다" {
            val session = SessionTestFixture.createSession(club = club)
            val attendances =
                listOf(
                    createMember(legacyImage = "legacy.png", profileImage = "profile.png"),
                    createMember(legacyImage = "legacy.png", hasProfile = false),
                    // 프로필 사진을 지운 멤버
                    createMember(legacyImage = "legacy.png", profileImage = null),
                ).map { AttendanceTestFixture.createAttendance(session, it) }

            val attendees = mapper.toAdminDetailResponse(session, null, attendances).attendees.orEmpty()

            attendees.map { it.profileImageUrl } shouldBe
                listOf("https://cdn/profile.png", "https://cdn/legacy.png", null)
            attendees.map { it.clubMemberId } shouldBe listOf(5L, 5L, 5L)
        }
    })
