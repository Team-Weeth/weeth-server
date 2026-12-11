package com.weeth.domain.session.application.usecase.command

import com.weeth.domain.attendance.domain.entity.Attendance
import com.weeth.domain.attendance.domain.repository.AttendanceRepository
import com.weeth.domain.cardinal.application.exception.CardinalNotFoundException
import com.weeth.domain.cardinal.domain.repository.CardinalReader
import com.weeth.domain.club.domain.entity.ClubMember
import com.weeth.domain.club.domain.enums.MemberStatus
import com.weeth.domain.club.domain.repository.ClubMemberCardinalReader
import com.weeth.domain.club.domain.service.ClubPermissionPolicy
import com.weeth.domain.session.application.dto.request.SessionUpdateRequest
import com.weeth.domain.session.application.exception.CardinalChangeNotAllowedException
import com.weeth.domain.session.application.exception.ClosedSessionIncludedException
import com.weeth.domain.session.application.exception.EndBeforeStartException
import com.weeth.domain.session.application.exception.InProgressSessionDeleteException
import com.weeth.domain.session.application.exception.RecurrenceChangeNotAllowedException
import com.weeth.domain.session.application.exception.RecurrenceChangeScopeInvalidException
import com.weeth.domain.session.application.exception.RecurrenceEndDateBeforeStartException
import com.weeth.domain.session.application.exception.RecurrenceEndDateExceedsMaxException
import com.weeth.domain.session.application.exception.RecurrenceEndDateRequiredException
import com.weeth.domain.session.application.exception.RecurrenceTypeChangeNotAllowedException
import com.weeth.domain.session.application.exception.RecurrenceTypeRequiredException
import com.weeth.domain.session.application.exception.SessionErrorCode
import com.weeth.domain.session.application.exception.SessionNotFoundException
import com.weeth.domain.session.application.mapper.SessionMapper
import com.weeth.domain.session.domain.entity.Session
import com.weeth.domain.session.domain.entity.SessionGroup
import com.weeth.domain.session.domain.enums.RecurrenceType
import com.weeth.domain.session.domain.enums.SessionStatus
import com.weeth.domain.session.domain.enums.UpdateScope
import com.weeth.domain.session.domain.repository.SessionGroupRepository
import com.weeth.domain.session.domain.repository.SessionRepository
import com.weeth.domain.session.domain.service.RecurringSessionPolicy
import com.weeth.domain.session.domain.vo.SessionChangeability
import com.weeth.domain.user.domain.entity.User
import com.weeth.domain.user.domain.repository.UserReader
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDate
import java.time.LocalDateTime

@Service
class UpdateSessionUseCase(
    private val sessionRepository: SessionRepository,
    private val sessionGroupRepository: SessionGroupRepository,
    private val attendanceRepository: AttendanceRepository,
    private val userReader: UserReader,
    private val cardinalReader: CardinalReader,
    private val clubMemberCardinalReader: ClubMemberCardinalReader,
    private val clubPermissionPolicy: ClubPermissionPolicy,
    private val recurringSessionPolicy: RecurringSessionPolicy,
    private val sessionMapper: SessionMapper,
) {
    /** 수정 후 반복 설정. type이 null이면 반복 해제 */
    private data class RecurrenceTarget(
        val type: RecurrenceType?,
        val endDate: LocalDate?,
    )

    @Transactional
    fun update(
        clubId: Long,
        sessionId: Long,
        request: SessionUpdateRequest,
        userId: Long,
        scope: UpdateScope = UpdateScope.THIS_ONLY,
        force: Boolean = false,
    ) {
        clubPermissionPolicy.requireAdmin(clubId, userId)

        val session = sessionRepository.findByIdWithLock(sessionId) ?: throw SessionNotFoundException()
        if (session.club.id != clubId) throw SessionNotFoundException()
        val user = userReader.getById(userId)

        val effectiveStart = request.start ?: session.start
        val effectiveEnd = request.end ?: session.end
        if (effectiveEnd.isBefore(effectiveStart)) throw EndBeforeStartException()

        val recurrenceTarget = resolveRecurrenceTarget(session, request)
        if (recurrenceTarget != null && session.isRecurring && scope == UpdateScope.THIS_ONLY) {
            throw RecurrenceChangeScopeInvalidException()
        }
        if (recurrenceTarget != null) validateRecurrenceRuleChangeable(session, recurrenceTarget)
        val newCardinal = request.cardinal?.takeIf { it != session.cardinal }
        val cardinalTargets = newCardinal?.let { prepareCardinalChange(clubId, session, it) }.orEmpty()

        val deletedSessions =
            when {
                recurrenceTarget != null -> {
                    applyRecurrenceChange(
                        session = session,
                        request = request,
                        effectiveStart = effectiveStart,
                        effectiveEnd = effectiveEnd,
                        target = recurrenceTarget,
                        cardinal = newCardinal ?: session.cardinal,
                        user = user,
                        force = force,
                    )
                }

                !session.isRecurring || scope == UpdateScope.THIS_ONLY -> {
                    updateSingleSession(session, request, effectiveStart, effectiveEnd, user)
                    // 반복 회차를 그룹 종료일 이후로 옮기면 종료일을 늘려, 그룹 종료일이 소속 회차를 항상 포함하게 한다
                    session.sessionGroup?.extendEndDateToInclude(session.start.toLocalDate())
                    emptyList()
                }

                else -> {
                    updateRecurringSessions(session, request, effectiveStart, effectiveEnd, user, force)
                    emptyList()
                }
            }

        if (newCardinal != null) applyCardinalChange(clubId, cardinalTargets, deletedSessions, newCardinal)
    }

    // 이미 처리된 출석은 회차 구조(반복 여부·주기)를 전제로 하므로, 처리 이후엔 종료일 조정만 허용한다
    private fun validateRecurrenceRuleChangeable(
        session: Session,
        target: RecurrenceTarget,
    ) {
        val group = session.sessionGroup
        if (group != null && target.type != null && target.type == group.recurrenceType) return
        val (_, changeability) = lockChangeTargets(session)
        // 유형 변경은 이전 회차 조건(20315)을 출석 처리 조건(20314)보다 먼저 알린다
        if (target.type != null && changeability.hasPreviousSession) throw RecurrenceTypeChangeNotAllowedException()
        if (!changeability.recurrenceChangeable) throw RecurrenceChangeNotAllowedException()
    }

    /**
     * 변경 대상 회차(반복이면 그룹 전체, 단일이면 이 세션)와 그 출석을 잠그고 변경 가능 여부를 판정한다.
     * 출석 행까지 잠가 판정 직후 체크인으로 출석이 처리되는 경쟁을 막는다.
     */
    private fun lockChangeTargets(session: Session): Pair<List<Session>, SessionChangeability> {
        val targets =
            session.sessionGroup?.let { sessionRepository.findAllBySessionGroupWithLock(it) } ?: listOf(session)
        val hasProcessed = attendanceRepository.findAllBySessionInWithLock(targets).any { !it.isPending() }
        return targets to SessionChangeability.of(session, targets, hasProcessed)
    }

    /**
     * 요청이 현재 반복 설정을 실제로 바꾸는지 판단한다.
     * 수정 폼은 현재 값을 그대로 다시 보낼 수 있으므로, 값이 같으면 변경으로 보지 않는다.
     */
    private fun resolveRecurrenceTarget(
        session: Session,
        request: SessionUpdateRequest,
    ): RecurrenceTarget? {
        if (request.recurrenceType == null && request.recurrenceEndDate == null) return null
        val group = session.sessionGroup
        val requestedType = request.recurrenceType
        val type = if (requestedType != null) requestedType.toRecurrenceType() else group?.recurrenceType

        if (type == null) {
            // 단일 세션에 종료일만 보내면 적용할 반복이 없으므로, 조용히 무시하지 않고 알린다
            if (group == null && requestedType == null) throw RecurrenceTypeRequiredException()
            return if (group == null) null else RecurrenceTarget(null, null)
        }

        val endDate =
            request.recurrenceEndDate ?: group?.recurrenceEndDate ?: throw RecurrenceEndDateRequiredException()
        if (group != null && group.recurrenceType == type && group.recurrenceEndDate == endDate) return null
        return RecurrenceTarget(type, endDate)
    }

    /**
     * 기수는 출석 대상자를 정하므로, 반복 정기모임이면 scope와 무관하게 그룹 전체에 적용한다.
     * 출석 기록을 새 기수 멤버로 다시 만들어야 해서, 처리된 출석이 하나라도 있으면 기록 유실을 막기 위해 거부한다.
     * 체크인(ManageAttendanceUseCase.checkIn)은 세션이 아닌 출석 행만 잠그므로, 출석 행을 쓰기 잠금으로 읽고 검사해
     * 검사 후 삭제 전에 체크인이 끼어들어 처리된 출석이 지워지는 일을 막는다. 잠금은 트랜잭션 끝까지 유지된다.
     */
    private fun prepareCardinalChange(
        clubId: Long,
        session: Session,
        newCardinal: Int,
    ): List<Session> {
        cardinalReader.findByClubIdAndCardinalNumber(clubId, newCardinal) ?: throw CardinalNotFoundException()
        val (targets, changeability) = lockChangeTargets(session)
        if (!changeability.cardinalChangeable) throw CardinalChangeNotAllowedException()
        return targets
    }

    private fun applyCardinalChange(
        clubId: Long,
        targets: List<Session>,
        deletedSessions: List<Session>,
        newCardinal: Int,
    ) {
        val deletedIds = deletedSessions.map { it.id }.toSet()
        val remaining = targets.filterNot { it.id in deletedIds }
        if (remaining.isEmpty()) return

        remaining.forEach { it.changeCardinal(newCardinal) }
        remaining.mapNotNull { it.sessionGroup }.distinct().forEach { it.changeCardinal(newCardinal) }

        // 모두 PENDING임을 확인했으므로 멤버 출석 카운트를 되돌릴 필요 없이 지우고 다시 만든다
        deleteAttendancesOf(remaining)
        createAttendances(remaining, findActiveMembers(clubId, newCardinal))
    }

    /**
     * 반복 설정을 바꾼다. 이 세션은 유지하고, 같은 그룹의 이후 회차는 지운 뒤 새 규칙으로 다시 만든다.
     * 이전 회차는 건드리지 않으며, 기존 그룹이 있으면 그 그룹의 반복 유형·종료일을 갱신해 하나의 그룹으로 유지한다.
     *
     * 이 세션의 정보(시작 시각 포함)는 이후 회차를 지우고 반영한 뒤에 바꾼다.
     * 먼저 바꾸면 이전·이후 회차 구분이 바뀐 시각 기준으로 흔들리고, 이후 회차 자리로 옮길 때
     * 아직 지워지지 않은 행과 uk_session_group_start가 충돌한다.
     *
     * @return 삭제된 이후 회차
     */
    private fun applyRecurrenceChange(
        session: Session,
        request: SessionUpdateRequest,
        effectiveStart: LocalDateTime,
        effectiveEnd: LocalDateTime,
        target: RecurrenceTarget,
        cardinal: Int,
        user: User,
        force: Boolean,
    ): List<Session> {
        target.endDate?.let { validateRecurrenceEndDate(effectiveStart.toLocalDate(), it) }

        val originalStart = session.start
        val originalGroup = session.sessionGroup
        val groupSessions = originalGroup?.let { sessionRepository.findAllBySessionGroupWithLock(it) }.orEmpty()
        val others = groupSessions.filter { it.id != session.id }
        val previous = others.filter { it.start.isBefore(originalStart) }
        val following = others.filterNot { it.start.isBefore(originalStart) }

        validateDeletable(following, force)
        deleteWithAttendances(following)
        updateSingleSession(session, request, effectiveStart, effectiveEnd, user)

        val type = target.type
        if (type == null) {
            session.detachFromGroup()
            originalGroup?.let { closeGroup(it, previous) }
            return following
        }

        val endDate = checkNotNull(target.endDate)
        val group =
            originalGroup?.also {
                it.changeRecurrence(type, endDate)
                it.updateMetadata(session.title, session.start.toLocalTime(), session.end.toLocalTime())
            } ?: sessionGroupRepository
                .save(sessionMapper.toSessionGroup(session, type, endDate, cardinal))
                .also { session.attachToGroup(it) }

        // 첫 회차는 이 세션 자신이므로 제외하고 만든다
        val schedules = recurringSessionPolicy.calculateSchedules(session.start, session.end, type, endDate).drop(1)
        val newSessions = sessionMapper.toRecurringCopies(session, cardinal, user, group, schedules)
        sessionRepository.saveAll(newSessions)
        createAttendances(newSessions, findActiveMembers(session.club.id, cardinal))
        return following
    }

    private fun validateRecurrenceEndDate(
        startDate: LocalDate,
        endDate: LocalDate,
    ) {
        if (endDate.isBefore(startDate)) throw RecurrenceEndDateBeforeStartException()
        if (endDate.isAfter(startDate.plusYears(1))) throw RecurrenceEndDateExceedsMaxException()
    }

    // 삭제와 같은 기준: 출석 진행 중이면 force로도 거부하고, 마감된 회차는 force 확인을 받는다
    private fun validateDeletable(
        sessions: List<Session>,
        force: Boolean,
    ) {
        val now = LocalDateTime.now()
        if (sessions.any { it.isAttendanceInProgress(now) }) throw InProgressSessionDeleteException()
        if (!force) {
            val closedCount = sessions.count { it.status == SessionStatus.CLOSED }
            if (closedCount > 0) {
                throw ClosedSessionIncludedException(SessionErrorCode.CLOSED_SESSION_INCLUDED_IN_UPDATE, closedCount)
            }
        }
    }

    private fun deleteWithAttendances(sessions: List<Session>) {
        if (sessions.isEmpty()) return
        attendanceRepository
            .findAllBySessionInAndClubMemberMemberStatusWithLock(sessions, MemberStatus.ACTIVE)
            .forEach { it.rollbackMemberCount() }
        deleteAttendancesOf(sessions)
        sessionRepository.deleteAll(sessions)
        // 같은 그룹에 같은 시작 시각의 회차를 다시 만들 수 있어(uk_session_group_start), 삽입 전에 삭제를 반영한다
        sessionRepository.flush()
    }

    /**
     * 출석을 엔티티 단위로 지우고 바로 반영한다.
     * 벌크 삭제(deleteAllBySessionIn)는 영속성 컨텍스트를 비워, 이후 세션·그룹 변경이 detached 엔티티에 적용되어 유실된다.
     * Hibernate는 삽입을 삭제보다 먼저 실행하므로, 같은 (세션, 멤버) 출석을 다시 만들기 전에 flush한다.
     */
    private fun deleteAttendancesOf(sessions: List<Session>) {
        attendanceRepository.deleteAll(attendanceRepository.findAllBySessionIn(sessions))
        attendanceRepository.flush()
    }

    // 이전 회차가 남으면 그 마지막 날짜로 반복을 끝내고, 남지 않으면 그룹을 지운다
    private fun closeGroup(
        group: SessionGroup,
        previous: List<Session>,
    ) {
        if (previous.isEmpty()) {
            sessionGroupRepository.delete(group)
        } else {
            group.endAt(previous.maxOf { it.start }.toLocalDate())
        }
    }

    private fun findActiveMembers(
        clubId: Long,
        cardinal: Int,
    ): List<ClubMember> =
        clubMemberCardinalReader
            .findAllByClubIdAndCardinalNumber(clubId, cardinal, MemberStatus.ACTIVE)
            .map { it.clubMember }

    private fun createAttendances(
        sessions: List<Session>,
        members: List<ClubMember>,
    ) {
        attendanceRepository.saveAll(sessions.flatMap { s -> members.map { Attendance.create(s, it) } })
    }

    private fun updateSingleSession(
        session: Session,
        request: SessionUpdateRequest,
        effectiveStart: LocalDateTime,
        effectiveEnd: LocalDateTime,
        user: User,
    ) {
        session.updateInfo(
            title = request.title ?: session.title,
            content = request.content ?: session.content,
            location = request.location ?: session.location,
            start = effectiveStart,
            end = effectiveEnd,
            user = user,
        )
    }

    /**
     * 반복 세션을 수정한다.
     * 반복 수정을 하는 경우 세션/출석의 상태를 유지하기 위해 별도로 세션을 삭제/재생성 하지 않고, in-place로 갱신한다.
     * 이 경우 반복 세션 중 특정 세션 이후의 시간을 미루는 경우 이전 날짜의 세션이 남아있을 수 있으나, 이는 사용자가 삭제할 수 있도록 유지한다.
     */
    private fun updateRecurringSessions(
        session: Session,
        request: SessionUpdateRequest,
        effectiveStart: LocalDateTime,
        effectiveEnd: LocalDateTime,
        user: User,
        force: Boolean,
    ) {
        val group = checkNotNull(session.sessionGroup) { "반복 세션인데 그룹이 없습니다" }
        val futureSessions =
            sessionRepository.findAllBySessionGroupAndStartGreaterThanEqualWithLock(group, session.start)

        if (!force) {
            val closedCount = futureSessions.count { it.status == SessionStatus.CLOSED }
            if (closedCount > 0) {
                throw ClosedSessionIncludedException(SessionErrorCode.CLOSED_SESSION_INCLUDED_IN_UPDATE, closedCount)
            }
        }

        val effectiveTitle = request.title ?: session.title

        futureSessions.forEach { s ->
            val (start, end) = recurringSessionPolicy.adjustTime(s.start, effectiveStart, effectiveEnd)
            s.updateInfo(
                title = effectiveTitle,
                content = request.content ?: s.content,
                location = request.location ?: s.location,
                start = start,
                end = end,
                user = user,
            )
        }

        group.updateMetadata(
            title = effectiveTitle,
            startTime = effectiveStart.toLocalTime(),
            endTime = effectiveEnd.toLocalTime(),
        )
    }
}
