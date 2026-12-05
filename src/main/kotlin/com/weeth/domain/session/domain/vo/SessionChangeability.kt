package com.weeth.domain.session.domain.vo

import com.weeth.domain.session.domain.entity.Session

/**
 * 정기모임 수정 화면에서 바꿀 수 있는 항목을 판정한다. 수정 API의 거부 조건(20311·20314·20315)과 같은 규칙이다.
 *
 * @property hasProcessedAttendance 판정 대상 회차(반복이면 그룹 전체, 단일이면 이 세션)에 출석·결석 처리된 기록이 있는지
 * @property hasPreviousSession 같은 그룹에 이 세션보다 먼저 시작하는 회차가 있는지
 */
class SessionChangeability private constructor(
    val hasProcessedAttendance: Boolean,
    val hasPreviousSession: Boolean,
) {
    val cardinalChangeable: Boolean get() = !hasProcessedAttendance

    // 반복 해제, 단일 → 반복 전환 (종료일 변경은 항상 가능)
    val recurrenceChangeable: Boolean get() = !hasProcessedAttendance

    // 유형을 바꿔도 그룹을 분리하지 않으므로, 이전 회차가 있으면 그 회차까지 새 유형 소속으로 보이게 된다
    val recurrenceTypeChangeable: Boolean get() = recurrenceChangeable && !hasPreviousSession

    companion object {
        /** [groupSessions]는 반복이면 그룹 전체 회차, 단일이면 이 세션만 담는다. */
        fun of(
            session: Session,
            groupSessions: List<Session>,
            hasProcessedAttendance: Boolean,
        ) = SessionChangeability(
            hasProcessedAttendance = hasProcessedAttendance,
            hasPreviousSession = groupSessions.any { it.id != session.id && it.start.isBefore(session.start) },
        )
    }
}
