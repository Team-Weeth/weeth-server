package com.weeth.domain.session.application.usecase.query

import com.weeth.domain.cardinal.application.exception.CardinalNotFoundException
import com.weeth.domain.cardinal.domain.repository.CardinalReader
import com.weeth.domain.club.domain.repository.ClubMemberReader
import com.weeth.domain.club.domain.service.ClubMemberPolicy
import com.weeth.domain.club.domain.service.ClubPermissionPolicy
import com.weeth.domain.session.application.dto.response.SessionGroupResponse
import com.weeth.domain.session.application.dto.response.SessionInfosResponse
import com.weeth.domain.session.application.dto.response.SessionResponse
import com.weeth.domain.session.application.exception.EndBeforeStartException
import com.weeth.domain.session.application.exception.SessionNotFoundException
import com.weeth.domain.session.application.exception.SessionPeriodIncompleteException
import com.weeth.domain.session.application.mapper.SessionMapper
import com.weeth.domain.session.domain.entity.Session
import com.weeth.domain.session.domain.repository.SessionRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

@Service
@Transactional(readOnly = true)
class GetSessionQueryService(
    private val sessionRepository: SessionRepository,
    private val cardinalReader: CardinalReader,
    private val clubMemberReader: ClubMemberReader,
    private val clubMemberPolicy: ClubMemberPolicy,
    private val clubPermissionPolicy: ClubPermissionPolicy,
    private val sessionMapper: SessionMapper,
) {
    fun findSession(
        clubId: Long,
        userId: Long,
        sessionId: Long,
    ): SessionResponse {
        val member = clubMemberPolicy.getActiveMember(clubId, userId)
        val session = sessionRepository.findByIdAndClubId(sessionId, clubId) ?: throw SessionNotFoundException()

        return if (member.isAdminOrLead()) {
            sessionMapper.toAdminResponse(session)
        } else {
            val creatorMember = session.user?.let { clubMemberReader.findByClubIdAndUserId(clubId, it.id) }
            sessionMapper.toResponse(session, creatorMember)
        }
    }

    fun findSessionInfos(
        clubId: Long,
        userId: Long,
        cardinal: Int?,
        start: LocalDateTime? = null,
        end: LocalDateTime? = null,
    ): SessionInfosResponse {
        // 주 경계를 넘기는 요청에서도 조회 범위와 필터가 같은 주를 가리키도록 기준 날짜를 한 번만 읽는다
        val today = LocalDate.now()
        clubPermissionPolicy.requireAdmin(clubId, userId)
        if ((start == null) != (end == null)) throw SessionPeriodIncompleteException()
        if (start != null && end != null && start.isAfter(end)) throw EndBeforeStartException()
        if (cardinal != null) {
            cardinalReader.findByClubIdAndCardinalNumber(clubId, cardinal)
                ?: throw CardinalNotFoundException()
        }

        if (start == null || end == null) {
            val sessions =
                if (cardinal == null) {
                    sessionRepository.findAllByClubIdOrderByStartDesc(clubId)
                } else {
                    sessionRepository.findAllByClubIdAndCardinalOrderByStartDesc(clubId, cardinal)
                }
            return sessionMapper.toInfos(findThisWeek(sessions, today), buildGroupResponses(sessions))
        }

        val sessions = expandToWholeGroups(findInPeriod(clubId, cardinal, start, end))
        val weekSessions =
            findInPeriod(
                clubId,
                cardinal,
                startOfWeek(today).atStartOfDay(),
                endOfWeek(today).atTime(LocalTime.MAX),
            )
        val thisWeek = findThisWeek(weekSessions, today)
        return sessionMapper.toInfos(thisWeek, buildGroupResponses(sessions))
    }

    private fun findInPeriod(
        clubId: Long,
        cardinal: Int?,
        start: LocalDateTime,
        end: LocalDateTime,
    ): List<Session> =
        if (cardinal == null) {
            sessionRepository.findAllByClubIdAndPeriodOrderByStartDesc(clubId, start, end)
        } else {
            sessionRepository.findAllByClubIdAndCardinalAndPeriodOrderByStartDesc(clubId, cardinal, start, end)
        }

    // 기간에 걸친 반복 그룹은 그룹 전체 세션으로 채워 완료/전체 회차 집계가 조회 기간에 따라 달라지지 않게 한다
    private fun expandToWholeGroups(sessions: List<Session>): List<Session> {
        val groupIds = sessions.mapNotNull { it.sessionGroup?.id }.distinct()
        if (groupIds.isEmpty()) return sessions
        val groupSessions = sessionRepository.findAllBySessionGroupIdInOrderByStartDesc(groupIds)
        return sessions.filter { !it.isRecurring } + groupSessions
    }

    private fun startOfWeek(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    private fun endOfWeek(date: LocalDate): LocalDate = date.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))

    private fun buildGroupResponses(sessions: List<Session>): List<SessionGroupResponse> {
        // 반복 세션은 그룹별로 묶고, 비반복 세션은 개별로 처리
        val groupResponses =
            sessions
                .filter { it.isRecurring }
                .groupBy { checkNotNull(it.sessionGroup).id }
                .map { (_, groupSessions) ->
                    val group = checkNotNull(groupSessions.first().sessionGroup)
                    sessionMapper.toGroupResponse(group, groupSessions)
                }

        val singleResponses =
            sessions
                .filter { !it.isRecurring }
                .map { sessionMapper.toSingleGroupResponse(it) }

        // 시작일 기준 내림차순 정렬
        return (groupResponses + singleResponses).sortedByDescending { it.startDate }
    }

    private fun findThisWeek(
        sessions: List<Session>,
        today: LocalDate,
    ): List<Session> {
        val startOfWeek = startOfWeek(today)
        val endOfWeek = endOfWeek(today)

        return sessions.filter { s ->
            val d = s.start.toLocalDate()
            !d.isBefore(startOfWeek) && !d.isAfter(endOfWeek)
        }
    }
}
