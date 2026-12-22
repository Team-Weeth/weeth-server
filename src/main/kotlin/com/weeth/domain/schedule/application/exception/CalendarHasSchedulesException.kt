package com.weeth.domain.schedule.application.exception

import com.weeth.domain.schedule.application.dto.response.CalendarScheduleCountResponse
import com.weeth.global.common.exception.BaseException

class CalendarHasSchedulesException(
    scheduleCount: Long,
) : BaseException(
        errorCode = EventErrorCode.CALENDAR_HAS_SCHEDULES,
        data = CalendarScheduleCountResponse(scheduleCount),
    )
