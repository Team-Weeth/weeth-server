package com.weeth.domain.session.fixture

import com.weeth.domain.club.domain.entity.Club
import com.weeth.domain.club.fixture.ClubTestFixture
import com.weeth.domain.session.domain.entity.Session
import com.weeth.domain.session.domain.entity.SessionGroup
import com.weeth.domain.session.domain.enums.RecurrenceType
import com.weeth.domain.session.domain.enums.SessionStatus
import com.weeth.domain.user.domain.entity.User
import org.springframework.test.util.ReflectionTestUtils
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

object SessionTestFixture {
    const val SESSION_CALENDAR_ID = 102L

    fun createSession(
        id: Long = 0L,
        club: Club = ClubTestFixture.createClub(),
        title: String = "Test Session",
        content: String = "Test Content",
        location: String = "Test Location",
        cardinal: Int = 1,
        code: Int = 123456,
        status: SessionStatus = SessionStatus.OPEN,
        start: LocalDateTime = LocalDateTime.of(2026, 3, 1, 10, 0),
        end: LocalDateTime = LocalDateTime.of(2026, 3, 1, 12, 0),
        sessionGroup: SessionGroup? = null,
        calendarId: Long = SESSION_CALENDAR_ID,
        user: User? = null,
    ): Session {
        val session =
            Session(
                club = club,
                title = title,
                content = content,
                location = location,
                cardinal = cardinal,
                code = code,
                status = status,
                start = start,
                end = end,
                sessionGroup = sessionGroup,
                calendarId = calendarId,
                user = user,
            )
        if (id != 0L) ReflectionTestUtils.setField(session, "id", id)
        return session
    }

    fun createSessionGroup(
        id: Long = 0L,
        title: String = "반복 세션",
        recurrenceType: RecurrenceType = RecurrenceType.WEEKLY,
        recurrenceEndDate: LocalDate = LocalDate.of(2026, 6, 30),
        cardinal: Int = 1,
        startTime: LocalTime = LocalTime.of(10, 0),
        endTime: LocalTime = LocalTime.of(12, 0),
    ): SessionGroup {
        val group =
            SessionGroup(
                title = title,
                recurrenceType = recurrenceType,
                recurrenceEndDate = recurrenceEndDate,
                cardinal = cardinal,
                startTime = startTime,
                endTime = endTime,
            )
        if (id != 0L) ReflectionTestUtils.setField(group, "id", id)
        return group
    }

    fun createOneDaySession(
        date: LocalDate,
        cardinal: Int,
        code: Int,
        title: String,
        club: Club = ClubTestFixture.createClub(),
    ): Session =
        Session(
            club = club,
            title = title,
            location = "Test Location",
            start = date.atTime(10, 0),
            end = date.atTime(12, 0),
            code = code,
            cardinal = cardinal,
            calendarId = SESSION_CALENDAR_ID,
        )

    fun createInProgressSession(
        cardinal: Int,
        code: Int,
        title: String,
        club: Club = ClubTestFixture.createClub(),
    ): Session =
        Session(
            club = club,
            title = title,
            location = "Test Location",
            start = LocalDateTime.now().minusMinutes(5),
            end = LocalDateTime.now().plusMinutes(5),
            code = code,
            cardinal = cardinal,
            calendarId = SESSION_CALENDAR_ID,
        )
}
