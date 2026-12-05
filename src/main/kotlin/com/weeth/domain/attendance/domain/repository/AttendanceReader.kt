package com.weeth.domain.attendance.domain.repository

import com.weeth.domain.attendance.domain.entity.Attendance
import com.weeth.domain.attendance.domain.enums.AttendanceStatus
import com.weeth.domain.session.domain.entity.Session
import org.springframework.data.domain.Pageable
import org.springframework.data.domain.Slice

interface AttendanceReader {
    fun countByClubIdAndMemberIdsAndCardinal(
        clubId: Long,
        clubMemberIds: List<Long>,
        cardinalNumber: Int,
    ): List<MemberAttendanceCount>

    fun countByClubMemberIdsAndStatus(
        clubMemberIds: List<Long>,
        status: AttendanceStatus,
    ): Long

    fun findByUserIdAndClubIdAndStatus(
        userId: Long,
        clubId: Long,
        status: AttendanceStatus,
        pageable: Pageable,
    ): Slice<Attendance>

    fun findAllBySession(session: Session): List<Attendance>

    fun existsBySessionInAndStatusNot(
        sessions: Collection<Session>,
        status: AttendanceStatus,
    ): Boolean

    fun findBySessionAndUserId(
        session: Session,
        userId: Long,
    ): Attendance?
}
