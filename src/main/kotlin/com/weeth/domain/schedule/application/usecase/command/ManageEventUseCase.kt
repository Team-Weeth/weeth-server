package com.weeth.domain.schedule.application.usecase.command

import com.weeth.domain.cardinal.application.exception.CardinalNotFoundException
import com.weeth.domain.cardinal.domain.repository.CardinalReader
import com.weeth.domain.club.domain.repository.ClubReader
import com.weeth.domain.club.domain.service.ClubPermissionPolicy
import com.weeth.domain.schedule.application.dto.request.ScheduleSaveRequest
import com.weeth.domain.schedule.application.dto.request.ScheduleUpdateRequest
import com.weeth.domain.schedule.application.exception.EventNotFoundException
import com.weeth.domain.schedule.application.mapper.EventMapper
import com.weeth.domain.schedule.domain.enums.CalendarType
import com.weeth.domain.schedule.domain.repository.EventRepository
import com.weeth.domain.schedule.domain.repository.ScheduleCalendarRepository
import com.weeth.domain.user.domain.repository.UserReader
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
        // 기본 캘린더가 없는 동아리(배포 중 옛 코드가 만든 동아리)는 null로 두고 V32에서 채운다
        val calendar = scheduleCalendarRepository.findByClubIdAndType(clubId, CalendarType.DEFAULT)
        eventRepository.save(eventMapper.toEntity(club, request, user, calendar))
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
}
