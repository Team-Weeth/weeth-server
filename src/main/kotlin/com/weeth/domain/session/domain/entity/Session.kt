package com.weeth.domain.session.domain.entity

import com.weeth.domain.club.domain.entity.Club
import com.weeth.domain.session.domain.enums.SessionStatus
import com.weeth.domain.user.domain.entity.User
import com.weeth.global.common.entity.BaseEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.security.SecureRandom
import java.time.LocalDateTime
import kotlin.random.asKotlinRandom

@Entity
@Table(
    name = "session",
    uniqueConstraints = [
        UniqueConstraint(
            name = "uk_session_group_start",
            columnNames = ["session_group_id", "start"],
        ),
    ],
)
class Session(
    club: Club,
    title: String,
    content: String? = null,
    location: String? = null,
    cardinal: Int,
    start: LocalDateTime,
    end: LocalDateTime,
    code: Int,
    status: SessionStatus = SessionStatus.OPEN,
    user: User? = null,
    sessionGroup: SessionGroup? = null,
    calendarId: Long? = null,
) : BaseEntity() {
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "club_id", nullable = false)
    var club: Club = club
        private set

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long = 0L
        private set

    var title: String = title
        private set

    @Column(columnDefinition = "TEXT")
    var content: String? = content
        private set

    var location: String? = location
        private set

    var cardinal: Int = cardinal
        private set

    var start: LocalDateTime = start
        private set

    var end: LocalDateTime = end
        private set

    var code: Int = code
        private set

    @Enumerated(EnumType.STRING)
    var status: SessionStatus = status
        private set

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    var user: User? = user
        private set

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "session_group_id")
    var sessionGroup: SessionGroup? = sessionGroup
        private set

    // schedule 도메인의 세션 캘린더 id. 다른 도메인 엔티티에 의존하지 않도록 값으로만 저장한다 (DB에는 FK가 있다).
    // V28에서 NOT NULL로 바뀌기 전까지는 배포 중 옛 코드가 만든 세션이 null일 수 있다
    @Column(name = "calendar_id")
    var calendarId: Long? = calendarId
        private set

    val isRecurring: Boolean
        get() = sessionGroup != null

    fun close() {
        check(status == SessionStatus.OPEN) { "이미 종료된 세션입니다" }
        status = SessionStatus.CLOSED
    }

    fun updateInfo(
        title: String,
        content: String?,
        location: String?,
        start: LocalDateTime,
        end: LocalDateTime,
        user: User?,
    ) {
        require(title.isNotBlank()) { "제목은 필수입니다" }
        require(!end.isBefore(start)) { "종료 시간은 시작 시간 이후여야 합니다" }
        this.title = title
        this.content = content
        this.location = location
        this.start = start
        this.end = end
        this.user = user
    }

    fun changeCardinal(cardinal: Int) {
        require(cardinal > 0) { "기수는 1 이상이어야 합니다" }
        this.cardinal = cardinal
    }

    fun attachToGroup(group: SessionGroup) {
        this.sessionGroup = group
    }

    fun detachFromGroup() {
        this.sessionGroup = null
    }

    fun isCodeMatch(code: Int): Boolean = this.code == code

    fun isInProgress(now: LocalDateTime): Boolean = !now.isBefore(start) && !now.isAfter(end)

    fun isBeforeCheckIn(now: LocalDateTime): Boolean = now.isBefore(checkInOpensAt())

    fun isCheckInAllowed(now: LocalDateTime): Boolean =
        !now.isBefore(checkInOpensAt()) && !now.isAfter(end.plusMinutes(CHECK_IN_GRACE_MINUTES))

    // 마감(CLOSED)된 세션은 더 이상 출석이 기록되지 않으므로 체크인 허용 시간 안이어도 진행 중이 아니다
    fun isAttendanceInProgress(now: LocalDateTime): Boolean = status == SessionStatus.OPEN && isCheckInAllowed(now)

    private fun checkInOpensAt(): LocalDateTime = start.minusMinutes(CHECK_IN_GRACE_MINUTES)

    companion object {
        private const val CHECK_IN_GRACE_MINUTES = 10L
        private val secureRandom = SecureRandom().asKotlinRandom()

        fun create(
            club: Club,
            title: String,
            content: String?,
            location: String?,
            cardinal: Int,
            start: LocalDateTime,
            end: LocalDateTime,
            user: User?,
            // 기본값을 두지 않아 세션을 만드는 모든 곳에서 캘린더를 빠뜨리면 컴파일 에러가 나게 한다
            calendarId: Long?,
            sessionGroup: SessionGroup? = null,
        ): Session {
            require(title.isNotBlank()) { "제목은 필수입니다" }
            require(!end.isBefore(start)) { "종료 시간은 시작 시간 이후여야 합니다" }
            return Session(
                club = club,
                title = title,
                content = content,
                location = location,
                cardinal = cardinal,
                start = start,
                end = end,
                code = generateCode(),
                user = user,
                sessionGroup = sessionGroup,
                calendarId = calendarId,
            )
        }

        private fun generateCode(): Int = (100000..999999).random(secureRandom)
    }
}
