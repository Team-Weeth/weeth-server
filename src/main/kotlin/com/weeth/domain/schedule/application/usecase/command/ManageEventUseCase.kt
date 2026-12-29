package com.weeth.domain.schedule.application.usecase.command

import com.weeth.domain.cardinal.application.exception.CardinalNotFoundException
import com.weeth.domain.cardinal.domain.repository.CardinalReader
import com.weeth.domain.club.domain.repository.ClubReader
import com.weeth.domain.club.domain.service.ClubPermissionPolicy
import com.weeth.domain.schedule.application.dto.request.ScheduleSaveRequest
import com.weeth.domain.schedule.application.dto.request.ScheduleUpdateRequest
import com.weeth.domain.schedule.application.event.EventCreatedEvent
import com.weeth.domain.schedule.application.exception.CalendarNotFoundException
import com.weeth.domain.schedule.application.exception.EventNotFoundException
import com.weeth.domain.schedule.application.exception.SessionCalendarNotAssignableException
import com.weeth.domain.schedule.application.mapper.EventMapper
import com.weeth.domain.schedule.domain.entity.ScheduleCalendar
import com.weeth.domain.schedule.domain.enums.CalendarType
import com.weeth.domain.schedule.domain.repository.EventRepository
import com.weeth.domain.schedule.domain.repository.ScheduleCalendarRepository
import com.weeth.domain.user.domain.repository.UserReader
import org.springframework.context.ApplicationEventPublisher
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class ManageEventUseCase(
    private val eventRepository: EventRepository,
    private val scheduleCalendarRepository: ScheduleCalendarRepository,
    private val userReader: UserReader,
    private val cardinalReader: CardinalReader,
    private val eventMapper: EventMapper,
    private val clubReader: ClubReader,
    private val clubPermissionPolicy: ClubPermissionPolicy,
    private val eventPublisher: ApplicationEventPublisher,
) {
    @Transactional
    fun create(
        clubId: Long,
        request: ScheduleSaveRequest,
        userId: Long,
    ) {
        clubPermissionPolicy.requireAdmin(clubId, userId)
        val club = clubReader.getClubById(clubId)
        val user = userReader.getById(userId)
        cardinalReader.findByClubIdAndCardinalNumber(clubId, request.cardinal)
            ?: throw CardinalNotFoundException()
        val calendar = request.calendarId?.let { getAssignableCalendar(clubId, it) } ?: getDefaultCalendar(clubId)
        val event = eventRepository.save(eventMapper.toEntity(club, request, user, calendar))
        eventPublisher.publishEvent(
            EventCreatedEvent(club.id, event.id, event.cardinal, event.title, event.start, user.id),
        )
    }

    @Transactional
    fun update(
        clubId: Long,
        eventId: Long,
        request: ScheduleUpdateRequest,
        userId: Long,
    ) {
        clubPermissionPolicy.requireAdmin(clubId, userId)
        val user = userReader.getById(userId)
        val event = eventRepository.findByIdOrNull(eventId) ?: throw EventNotFoundException()
        if (event.club.id != clubId) throw EventNotFoundException()
        event.update(
            title = request.title ?: event.title,
            content = request.content ?: event.content,
            location = request.location ?: event.location,
            start = request.start ?: event.start,
            end = request.end ?: event.end,
            user = user,
        )
        request.calendarId?.let { event.moveTo(getAssignableCalendar(clubId, it)) }
    }

    @Transactional
    fun delete(
        clubId: Long,
        eventId: Long,
        userId: Long,
    ) {
        clubPermissionPolicy.requireAdmin(clubId, userId)
        val event = eventRepository.findByIdOrNull(eventId) ?: throw EventNotFoundException()
        if (event.club.id != clubId) throw EventNotFoundException()
        eventRepository.delete(event)
    }

    private fun getAssignableCalendar(
        clubId: Long,
        calendarId: Long,
    ): ScheduleCalendar {
        val calendar = scheduleCalendarRepository.findByIdOrNull(calendarId) ?: throw CalendarNotFoundException()
        if (calendar.club.id != clubId) throw CalendarNotFoundException()
        if (!calendar.acceptsEvent) throw SessionCalendarNotAssignableException()
        return calendar
    }

    // 모든 동아리는 생성 시(또는 V27·V28에서) 기본 캘린더를 갖는다
    private fun getDefaultCalendar(clubId: Long): ScheduleCalendar =
        checkNotNull(scheduleCalendarRepository.findByClubIdAndType(clubId, CalendarType.DEFAULT)) {
            "기본 캘린더가 없는 동아리입니다. clubId=$clubId"
        }
}
