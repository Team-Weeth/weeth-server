package com.weeth.domain.session.domain.entity

import com.weeth.domain.session.domain.enums.RecurrenceType
import com.weeth.global.common.entity.BaseEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.LocalDate
import java.time.LocalTime

@Entity
@Table(name = "session_group")
class SessionGroup(
    title: String,
    recurrenceType: RecurrenceType,
    recurrenceEndDate: LocalDate,
    cardinal: Int,
    startTime: LocalTime,
    endTime: LocalTime,
) : BaseEntity() {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long = 0L
        private set

    var title: String = title
        private set

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    var recurrenceType: RecurrenceType = recurrenceType
        private set

    var recurrenceEndDate: LocalDate = recurrenceEndDate
        private set

    var cardinal: Int = cardinal
        private set

    // 반복 기준 시작 시각
    var startTime: LocalTime = startTime
        private set

    // 반복 기준 종료 시각
    var endTime: LocalTime = endTime
        private set

    fun changeCardinal(cardinal: Int) {
        require(cardinal > 0) { "기수는 1 이상이어야 합니다" }
        this.cardinal = cardinal
    }

    fun changeRecurrence(
        recurrenceType: RecurrenceType,
        recurrenceEndDate: LocalDate,
    ) {
        this.recurrenceType = recurrenceType
        this.recurrenceEndDate = recurrenceEndDate
    }

    /**
     * 이후 회차가 분리·삭제된 뒤, 그룹에 남은 마지막 회차 날짜를 반복 종료일로 삼는다.
     * 회차를 개별 이동(THIS_ONLY)해 종료일을 넘긴 기존 데이터가 있을 수 있어, 앞당기는 경우로 제한하지 않는다.
     */
    fun endAt(lastDate: LocalDate) {
        this.recurrenceEndDate = lastDate
    }

    // 회차를 개별 이동해 종료일 이후로 옮기면, 그룹 종료일이 소속 회차를 모두 포함하도록 늘린다
    fun extendEndDateToInclude(date: LocalDate) {
        if (date.isAfter(recurrenceEndDate)) this.recurrenceEndDate = date
    }

    fun updateMetadata(
        title: String,
        startTime: LocalTime,
        endTime: LocalTime,
    ) {
        this.title = title
        this.startTime = startTime
        this.endTime = endTime
    }
}
