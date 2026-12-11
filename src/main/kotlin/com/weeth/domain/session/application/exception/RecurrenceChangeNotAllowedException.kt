package com.weeth.domain.session.application.exception

import com.weeth.global.common.exception.BaseException

class RecurrenceChangeNotAllowedException : BaseException(SessionErrorCode.RECURRENCE_CHANGE_NOT_ALLOWED)
