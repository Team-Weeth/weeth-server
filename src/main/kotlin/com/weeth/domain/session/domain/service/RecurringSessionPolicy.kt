package com.weeth.domain.session.domain.service

import com.weeth.domain.session.domain.enums.RecurrenceType
import org.springframework.stereotype.Service
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Service
class RecurringSessionPolicy {
    /**
     * 회차의 날짜는 유지하고 시작/종료 시각만 바꾼다.
     * 생성 화면에서 종료일을 반복 종료일로 넣기도 한다. 기간이 반복 주기 이상이면 다음 회차와 겹치므로
     * 종료일은 무시하고, 시작 이후 처음 돌아오는 종료 시각까지를 한 회차로 본다.
     */
    fun adjustTime(
        originalStart: LocalDateTime,
        newStart: LocalDateTime,
        newEnd: LocalDateTime,
        recurrenceType: RecurrenceType,
    ): Pair<LocalDateTime, LocalDateTime> {
        val startTime = newStart.toLocalTime()
        val duration = occurrenceDuration(newStart, newEnd, recurrenceType)
        val start = LocalDateTime.of(originalStart.toLocalDate(), startTime)

        return start to start.plus(duration)
    }

    private fun occurrenceDuration(
        start: LocalDateTime,
        end: LocalDateTime,
        recurrenceType: RecurrenceType,
    ): Duration {
        val duration = Duration.between(start, end)
        val shortestPeriodDays =
            when (recurrenceType) {
                // 한 회차 길이를 모든 달에 똑같이 쓰므로 가장 짧은 달(28일)을 기준으로 한다
                RecurrenceType.MONTHLY -> 28L

                RecurrenceType.WEEKLY -> 7L

                RecurrenceType.DAILY -> 1L
            }
        if (duration < Duration.ofDays(shortestPeriodDays)) return duration

        val remainder = duration.minusDays(duration.toDays())
        return if (remainder.isZero) ONE_DAY else remainder
    }

    /**
     * 반복 세션의 시작/종료 시각 쌍을 계산한다.
     */
    fun calculateSchedules(
        startDateTime: LocalDateTime,
        endDateTime: LocalDateTime,
        recurrenceType: RecurrenceType,
        recurrenceEndDate: LocalDate,
    ): List<Pair<LocalDateTime, LocalDateTime>> {
        val startDate = startDateTime.toLocalDate()
        val schedules = mutableListOf<Pair<LocalDateTime, LocalDateTime>>()
        var index = 0

        while (true) {
            val currentDate =
                when (recurrenceType) {
                    // startDate.plusMonths(n) 방식으로 1/31 → 2/28 → 3/31 대응
                    RecurrenceType.MONTHLY -> startDate.plusMonths(index.toLong())

                    RecurrenceType.WEEKLY -> startDate.plusWeeks(index.toLong())

                    RecurrenceType.DAILY -> startDate.plusDays(index.toLong())
                }
            if (currentDate.isAfter(recurrenceEndDate)) break

            val base = LocalDateTime.of(currentDate, startDateTime.toLocalTime())
            val (start, end) = adjustTime(base, startDateTime, endDateTime, recurrenceType)
            schedules.add(start to end)
            index++
        }

        return schedules
    }

    /**
     * 반복 유형과 기준 날짜로 사람이 읽을 수 있는 설명 문자열을 생성한다.
     * ex) "매일 14시", "매주 수요일 14시", "매월 15일 14시"
     */
    fun buildRecurrenceDescription(
        recurrenceType: RecurrenceType,
        startTime: LocalTime,
        baseDate: LocalDate,
    ): String {
        val timeStr =
            if (startTime.minute == 0) {
                startTime.format(DateTimeFormatter.ofPattern("H시"))
            } else {
                startTime.format(DateTimeFormatter.ofPattern("H시 m분"))
            }
        return when (recurrenceType) {
            RecurrenceType.DAILY -> {
                "매일 $timeStr"
            }

            RecurrenceType.WEEKLY -> {
                val dayOfWeek =
                    when (baseDate.dayOfWeek.value) {
                        1 -> "월요일"
                        2 -> "화요일"
                        3 -> "수요일"
                        4 -> "목요일"
                        5 -> "금요일"
                        6 -> "토요일"
                        else -> "일요일"
                    }
                "매주 $dayOfWeek $timeStr"
            }

            RecurrenceType.MONTHLY -> {
                "매월 ${baseDate.dayOfMonth}일 $timeStr"
            }
        }
    }

    companion object {
        private val ONE_DAY: Duration = Duration.ofDays(1)
    }
}
