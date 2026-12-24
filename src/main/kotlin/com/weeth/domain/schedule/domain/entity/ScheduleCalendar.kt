package com.weeth.domain.schedule.domain.entity

import com.weeth.domain.club.domain.entity.Club
import com.weeth.domain.schedule.domain.enums.CalendarColor
import com.weeth.domain.schedule.domain.enums.CalendarType
import com.weeth.global.common.entity.BaseEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint

/**
 * 일정을 묶는 캘린더. 동아리마다 기본 캘린더(캘린더·세션) 2개를 두고, 운영진이 부서별 커스텀 캘린더를 추가한다.
 * 동아리 안에서 이름과 색은 겹칠 수 없다.
 */
@Entity
@Table(
    name = "schedule_calendar",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_schedule_calendar_name", columnNames = ["club_id", "name"]),
        UniqueConstraint(name = "uk_schedule_calendar_color", columnNames = ["club_id", "color"]),
    ],
)
class ScheduleCalendar(
    club: Club,
    name: String,
    color: CalendarColor,
    type: CalendarType,
) : BaseEntity() {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "schedule_calendar_id")
    var id: Long = 0L
        private set

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "club_id", nullable = false)
    var club: Club = club
        private set

    @Column(nullable = false, length = MAX_NAME_LENGTH)
    var name: String = name
        private set

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    var color: CalendarColor = color
        private set

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    var type: CalendarType = type
        private set

    /** 일반 일정을 넣을 수 있는지. 세션 캘린더에는 세션만 들어간다. */
    val acceptsEvent: Boolean
        get() = type != CalendarType.SESSION

    companion object {
        const val MAX_NAME_LENGTH = 20
        const val DEFAULT_CALENDAR_NAME = "캘린더"
        const val SESSION_CALENDAR_NAME = "세션"

        fun defaultsFor(club: Club): List<ScheduleCalendar> =
            listOf(
                ScheduleCalendar(club, DEFAULT_CALENDAR_NAME, CalendarColor.SECONDARY, CalendarType.DEFAULT),
                ScheduleCalendar(club, SESSION_CALENDAR_NAME, CalendarColor.PRIMARY, CalendarType.SESSION),
            )
    }
}
