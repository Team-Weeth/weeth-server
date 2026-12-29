package com.weeth.domain.schedule.domain.repository

import com.weeth.domain.schedule.domain.entity.Event
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.LocalDateTime

interface EventRepository :
    JpaRepository<Event, Long>,
    EventReader {
    fun findByStartLessThanEqualAndEndGreaterThanEqualOrderByStartAsc(
        end: LocalDateTime,
        start: LocalDateTime,
    ): List<Event>

    override fun findByDateRange(
        start: LocalDateTime,
        end: LocalDateTime,
    ): List<Event> = findByStartLessThanEqualAndEndGreaterThanEqualOrderByStartAsc(end, start)

    override fun findByClubIdAndDateRange(
        clubId: Long,
        start: LocalDateTime,
        end: LocalDateTime,
    ): List<Event> = findByClubIdAndStartLessThanEqualAndEndGreaterThanEqualOrderByStartAsc(clubId, end, start)

    override fun findAllByCardinal(cardinal: Int): List<Event>

    fun countByCalendarId(calendarId: Long): Long

    // 기수와 무관하게 센다. 캘린더를 지우면 모든 기수의 일정이 함께 지워지기 때문이다
    @Query(
        """
        SELECT new com.weeth.domain.schedule.domain.repository.CalendarEventCount(e.calendar.id, COUNT(e))
        FROM Event e
        WHERE e.club.id = :clubId
          AND e.calendar IS NOT NULL
        GROUP BY e.calendar.id
        """,
    )
    fun countByClubIdGroupByCalendar(
        @Param("clubId") clubId: Long,
    ): List<CalendarEventCount>

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM Event e WHERE e.calendar.id = :calendarId")
    fun deleteAllByCalendarId(
        @Param("calendarId") calendarId: Long,
    )

    fun findAllByClubIdAndCardinal(
        clubId: Long,
        cardinal: Int,
    ): List<Event>

    @Query(
        "SELECT e FROM Event e WHERE e.club.id = :clubId AND e.start <= :end AND e.end >= :start ORDER BY e.start ASC",
    )
    fun findByClubIdAndStartLessThanEqualAndEndGreaterThanEqualOrderByStartAsc(
        @Param("clubId") clubId: Long,
        @Param("end") end: LocalDateTime,
        @Param("start") start: LocalDateTime,
    ): List<Event>

    @Query(
        "SELECT e FROM Event e WHERE e.club.id = :clubId AND e.cardinal = :cardinal AND e.start <= :end AND e.end >= :start ORDER BY e.start ASC",
    )
    fun findByClubIdAndCardinalAndStartLessThanEqualAndEndGreaterThanEqualOrderByStartAsc(
        @Param("clubId") clubId: Long,
        @Param("cardinal") cardinal: Int,
        @Param("end") end: LocalDateTime,
        @Param("start") start: LocalDateTime,
    ): List<Event>

    override fun findByClubIdAndCardinalAndDateRange(
        clubId: Long,
        cardinal: Int,
        start: LocalDateTime,
        end: LocalDateTime,
    ): List<Event> =
        findByClubIdAndCardinalAndStartLessThanEqualAndEndGreaterThanEqualOrderByStartAsc(clubId, cardinal, end, start)
}
