package com.weeth.domain.schedule.application.exception

import com.weeth.global.common.exception.BaseException

class CalendarNameDuplicatedException : BaseException(EventErrorCode.CALENDAR_NAME_DUPLICATED)
