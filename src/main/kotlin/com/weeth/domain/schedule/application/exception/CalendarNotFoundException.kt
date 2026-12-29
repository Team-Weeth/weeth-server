package com.weeth.domain.schedule.application.exception

import com.weeth.global.common.exception.BaseException

class CalendarNotFoundException : BaseException(EventErrorCode.CALENDAR_NOT_FOUND)
