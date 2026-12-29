package com.weeth.domain.schedule.application.usecase.command

import com.weeth.domain.club.domain.repository.ClubReader
import com.weeth.domain.club.domain.service.ClubPermissionPolicy
import com.weeth.domain.schedule.application.dto.request.ScheduleCalendarCreateRequest
import com.weeth.domain.schedule.application.dto.request.ScheduleCalendarUpdateRequest
import com.weeth.domain.schedule.application.dto.response.AdminScheduleCalendarResponse
import com.weeth.domain.schedule.application.exception.CalendarColorDuplicatedException
import com.weeth.domain.schedule.application.exception.CalendarColorNotSelectableException
import com.weeth.domain.schedule.application.exception.CalendarHasSchedulesException
import com.weeth.domain.schedule.application.exception.CalendarLimitExceededException
import com.weeth.domain.schedule.application.exception.CalendarNameDuplicatedException
import com.weeth.domain.schedule.application.exception.CalendarNotFoundException
import com.weeth.domain.schedule.application.exception.SystemCalendarNotEditableException
import com.weeth.domain.schedule.application.mapper.ScheduleCalendarMapper
import com.weeth.domain.schedule.domain.entity.ScheduleCalendar
import com.weeth.domain.schedule.domain.enums.CalendarColor
import com.weeth.domain.schedule.domain.enums.CalendarType
import com.weeth.domain.schedule.domain.repository.EventRepository
import com.weeth.domain.schedule.domain.repository.ScheduleCalendarRepository
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * 운영진의 커스텀 캘린더 추가·수정·삭제.
 * 이름·색 중복은 먼저 조회해서 막고, 그 사이 다른 요청이 먼저 저장한 경우는 DB 유니크 제약 위반을 같은 에러로 바꾼다.
 */
@Service
class ManageScheduleCalendarUseCase(
    private val scheduleCalendarRepository: ScheduleCalendarRepository,
    private val eventRepository: EventRepository,
    private val clubReader: ClubReader,
    private val clubPermissionPolicy: ClubPermissionPolicy,
    private val scheduleCalendarMapper: ScheduleCalendarMapper,
) {
    @Transactional
    fun create(
        clubId: Long,
        request: ScheduleCalendarCreateRequest,
        userId: Long,
    ): AdminScheduleCalendarResponse {
        clubPermissionPolicy.requireAdmin(clubId, userId)
        val name = request.name.trim()
        validateCustomColor(request.color)

        val customCount = scheduleCalendarRepository.countByClubIdAndType(clubId, CalendarType.CUSTOM)
        if (customCount >= ScheduleCalendar.MAX_CUSTOM_COUNT) throw CalendarLimitExceededException()
        if (scheduleCalendarRepository.existsByClubIdAndName(clubId, name)) throw CalendarNameDuplicatedException()
        if (scheduleCalendarRepository.existsByClubIdAndColor(
                clubId,
                request.color,
            )
        ) {
            throw CalendarColorDuplicatedException()
        }

        val calendar =
            ScheduleCalendar.createCustom(
                club = clubReader.getClubById(clubId),
                name = name,
                color = request.color,
                currentCustomCount = customCount,
            )
        saveTranslatingDuplicates { scheduleCalendarRepository.saveAndFlush(calendar) }
        return scheduleCalendarMapper.toAdminResponse(calendar, scheduleCount = 0L)
    }

    @Transactional
    fun update(
        clubId: Long,
        calendarId: Long,
        request: ScheduleCalendarUpdateRequest,
        userId: Long,
    ): AdminScheduleCalendarResponse {
        clubPermissionPolicy.requireAdmin(clubId, userId)
        val calendar = getCustomCalendar(clubId, calendarId)
        val name = request.name?.trim()
        request.color?.let { validateCustomColor(it) }

        if (name != null && scheduleCalendarRepository.existsByClubIdAndNameAndIdNot(clubId, name, calendarId)) {
            throw CalendarNameDuplicatedException()
        }
        if (request.color != null &&
            scheduleCalendarRepository.existsByClubIdAndColorAndIdNot(clubId, request.color, calendarId)
        ) {
            throw CalendarColorDuplicatedException()
        }

        calendar.update(name = name, color = request.color)
        saveTranslatingDuplicates { scheduleCalendarRepository.flush() }
        return scheduleCalendarMapper.toAdminResponse(calendar, eventRepository.countByCalendarId(calendarId))
    }

    /**
     * 일정이 남아 있으면 deleteSchedules=true일 때만 일정까지 지운다.
     * 일정은 실제 삭제라 되돌릴 수 없으므로 FE가 개수를 보여 주고 확인을 받은 뒤에 보낸다.
     */
    @Transactional
    fun delete(
        clubId: Long,
        calendarId: Long,
        deleteSchedules: Boolean,
        userId: Long,
    ) {
        clubPermissionPolicy.requireAdmin(clubId, userId)
        val calendar = getCustomCalendar(clubId, calendarId)

        val scheduleCount = eventRepository.countByCalendarId(calendarId)
        if (scheduleCount > 0) {
            if (!deleteSchedules) throw CalendarHasSchedulesException(scheduleCount)
            eventRepository.deleteAllByCalendarId(calendarId)
        }
        scheduleCalendarRepository.delete(calendar)
    }

    private fun getCustomCalendar(
        clubId: Long,
        calendarId: Long,
    ): ScheduleCalendar {
        val calendar = scheduleCalendarRepository.findByIdOrNull(calendarId) ?: throw CalendarNotFoundException()
        if (calendar.club.id != clubId) throw CalendarNotFoundException()
        if (!calendar.isCustom) throw SystemCalendarNotEditableException()
        return calendar
    }

    private fun validateCustomColor(color: CalendarColor) {
        if (!color.isCustomSelectable) throw CalendarColorNotSelectableException()
    }

    // 동시 저장으로 유니크 제약에 막히면 500 대신 중복 에러(409)로 응답한다
    private fun saveTranslatingDuplicates(save: () -> Unit) {
        try {
            save()
        } catch (e: DataIntegrityViolationException) {
            val message = e.mostSpecificCause.message.orEmpty()
            when {
                message.contains(COLOR_UNIQUE_CONSTRAINT) -> throw CalendarColorDuplicatedException()
                message.contains(NAME_UNIQUE_CONSTRAINT) -> throw CalendarNameDuplicatedException()
                else -> throw e
            }
        }
    }

    companion object {
        private const val NAME_UNIQUE_CONSTRAINT = "uk_schedule_calendar_name"
        private const val COLOR_UNIQUE_CONSTRAINT = "uk_schedule_calendar_color"
    }
}
