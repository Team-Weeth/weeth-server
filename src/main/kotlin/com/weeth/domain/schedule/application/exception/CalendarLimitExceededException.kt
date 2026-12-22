package com.weeth.domain.schedule.application.exception

import com.weeth.global.common.exception.BaseException

class CalendarLimitExceededException : BaseException(EventErrorCode.CALENDAR_LIMIT_EXCEEDED)
