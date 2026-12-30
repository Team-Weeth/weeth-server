package com.weeth.domain.schedule.application.mapper

import com.weeth.domain.club.domain.entity.Club
import com.weeth.domain.club.domain.entity.ClubMember
import com.weeth.domain.schedule.application.dto.request.ScheduleSaveRequest
import com.weeth.domain.schedule.application.dto.response.EventResponse
import com.weeth.domain.schedule.domain.entity.Event
import com.weeth.domain.schedule.domain.entity.ScheduleCalendar
import com.weeth.domain.schedule.domain.enums.Type
import com.weeth.domain.user.application.dto.response.UserInfo
import com.weeth.domain.user.domain.entity.User
import org.springframework.stereotype.Component

@Component
class EventMapper {
    fun toResponse(
        event: Event,
        creatorMember: ClubMember?,
    ): EventResponse =
        EventResponse(
            id = event.id,
            title = event.title,
            content = event.content,
            location = event.location,
            name = event.user?.let { UserInfo.publicCreatorName(it, creatorMember) },
            cardinal = event.cardinal,
            type = Type.EVENT,
            calendarId = event.calendar.id,
            start = event.start,
            end = event.end,
            createdAt = event.createdAt,
            modifiedAt = event.modifiedAt,
        )

    fun toAdminResponse(event: Event): EventResponse =
        EventResponse(
            id = event.id,
            title = event.title,
            content = event.content,
            location = event.location,
            name = event.user?.name,
            cardinal = event.cardinal,
            type = Type.EVENT,
            calendarId = event.calendar.id,
            start = event.start,
            end = event.end,
            createdAt = event.createdAt,
            modifiedAt = event.modifiedAt,
        )

    fun toEntity(
        club: Club,
        request: ScheduleSaveRequest,
        user: User,
        calendar: ScheduleCalendar,
    ): Event =
        Event.create(
            club = club,
            title = request.title,
            content = request.content,
            location = request.location,
            cardinal = request.cardinal,
            start = request.start,
            end = request.end,
            user = user,
            calendar = calendar,
        )
}
