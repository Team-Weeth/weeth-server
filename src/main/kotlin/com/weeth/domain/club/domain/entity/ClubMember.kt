package com.weeth.domain.club.domain.entity

import com.weeth.domain.club.domain.enums.MemberRole
import com.weeth.domain.club.domain.enums.MemberStatus
import com.weeth.domain.club.domain.vo.ClubAttendanceStats
import com.weeth.domain.user.domain.entity.User
import com.weeth.domain.user.domain.entity.UserProfile
import com.weeth.global.common.entity.BaseEntity
import jakarta.persistence.Column
import jakarta.persistence.Embedded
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
import java.time.LocalDateTime

@Entity
@Table(
    name = "club_member",
    uniqueConstraints = [
        UniqueConstraint(
            name = "uk_club_id_user_id",
            columnNames = ["club_id", "user_id"],
        ),
    ],
)
class ClubMember(
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "club_id", nullable = false)
    val club: Club,
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    val user: User,
    memberStatus: MemberStatus = MemberStatus.WAITING,
    memberRole: MemberRole = MemberRole.USER,
) : BaseEntity() {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "club_member_id")
    var id: Long = 0L
        private set

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    var memberStatus: MemberStatus = memberStatus
        private set

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    var memberRole: MemberRole = memberRole
        private set

    @Embedded
    var attendanceStats: ClubAttendanceStats = ClubAttendanceStats()
        private set

    @Column(nullable = false)
    var penaltyCount: Int = 0
        private set

    @Column(nullable = false)
    var warningCount: Int = 0
        private set

    @Column(length = 500)
    var profileImageStorageKey: String? = null
        private set

    @Column(length = 30)
    var bio: String? = null
        private set

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_profile_id", nullable = true)
    var userProfile: UserProfile? = null
        private set

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "position_option_id", nullable = true)
    var positionOption: ClubPositionOption? = null
        private set

    @Column(name = "left_at", nullable = true)
    var leftAt: LocalDateTime? = null
        private set

    @Column(name = "hard_delete_after", nullable = true)
    var hardDeleteAfter: LocalDateTime? = null
        private set

    fun accept() {
        check(memberStatus == MemberStatus.WAITING) { "대기 상태인 멤버만 승인할 수 있습니다." }
        memberStatus = MemberStatus.ACTIVE
        // TODO: BANNED 복구가 필요해지면 accept()에 섞지 말고 별도 unban/restore 정책과 API로 분리
    }

    fun ban() {
        check(memberStatus != MemberStatus.BANNED) { "이미 차단된 멤버입니다." }
        check(memberStatus != MemberStatus.LEFT) { "탈퇴한 멤버는 차단할 수 없습니다." }
        memberStatus = MemberStatus.BANNED
    }

    fun restore() {
        check(memberStatus == MemberStatus.BANNED) { "차단된 멤버만 복구할 수 있습니다." }
        memberStatus = MemberStatus.ACTIVE
    }

    fun leave(now: LocalDateTime) {
        check(memberStatus == MemberStatus.ACTIVE) { "활동 중인 멤버만 탈퇴할 수 있습니다." }
        memberStatus = MemberStatus.LEFT
        leftAt = now
        hardDeleteAfter = now.plusDays(RETENTION_DAYS)
    }

    fun isActive(): Boolean = memberStatus == MemberStatus.ACTIVE

    fun updateRole(role: MemberRole) {
        check(role != MemberRole.LEAD) { "LEAD는 이양을 통해서만 변경할 수 있습니다." }
        check(!isLead()) { "LEAD의 권한은 이양을 통해서만 변경할 수 있습니다." }
        this.memberRole = role
    }

    fun isAdminOrLead(): Boolean = memberRole.isAdminOrLead()

    fun isLead(): Boolean = memberRole == MemberRole.LEAD

    fun releaseLead() {
        check(isLead()) { "LEAD만 권한을 내려놓을 수 있습니다." }
        this.memberRole = MemberRole.ADMIN
    }

    fun assignLead() {
        this.memberRole = MemberRole.LEAD
    }

    fun attend() {
        attendanceStats.attend()
    }

    fun removeAttend() {
        attendanceStats.removeAttend()
    }

    fun absent() {
        attendanceStats.absent()
    }

    fun removeAbsent() {
        attendanceStats.removeAbsent()
    }

    fun resetAttendanceStats() {
        attendanceStats.reset()
    }

    fun recalculateAttendanceStats(
        attendCount: Int,
        absentCount: Int,
    ) {
        attendanceStats.recalculate(attendCount, absentCount)
    }

    fun incrementPenaltyCount() {
        penaltyCount += 1
    }

    fun resetPenaltyCount() {
        penaltyCount = 0
    }

    fun recalculatePenaltyCount(count: Int) {
        require(count >= 0) { "페널티 수는 0 이상이어야 합니다." }
        penaltyCount = count
    }

    /**
     * 화면에 보여 줄 멤버 사진의 storageKey.
     *
     * 멀티프로필 도입 이후 사진은 [userProfile]에 저장되고, [profileImageStorageKey]는 그 이전 데이터다.
     * 사진을 지우면 [userProfile]만 비워지므로, 지운 사진이 다시 보이지 않게 프로필이 없는 멤버만 이전 사진을 쓴다.
     */
    fun currentProfileImageStorageKey(): String? {
        val profile = userProfile ?: return profileImageStorageKey
        return profile.profileImageStorageKey
    }

    fun updateProfileImageUrl(storageKey: String?) {
        val trimmed = storageKey?.trim()?.takeIf { it.isNotBlank() }
        require((trimmed?.length ?: 0) <= 500) { "프로필 이미지 storageKey는 500자 이하여야 합니다." }
        this.profileImageStorageKey = trimmed
    }

    fun removeProfileImage() {
        this.profileImageStorageKey = null
    }

    fun updateBio(bio: String?) {
        val trimmed = bio?.trim()?.takeIf { it.isNotBlank() }
        require((trimmed?.length ?: 0) <= 30) { "자기소개는 30자 이하여야 합니다." }
        this.bio = trimmed
    }

    fun assignProfile(profile: UserProfile) {
        check(profile.user.id == user.id) { "본인 프로필만 사용할 수 있습니다." }
        this.userProfile = profile
    }

    /**
     * 포지션 옵션을 지정하거나(옵션이 같은 동아리 소속일 때) 해제한다(null).
     * 타 동아리 옵션 지정은 UseCase에서 먼저 걸러내는 것이 기본 경로이며,
     * 이 check()는 엔티티 불변식을 지키기 위한 최종 방어선이다.
     */
    fun assignPosition(option: ClubPositionOption?) {
        if (option != null) {
            check(option.club.id == club.id) { "같은 동아리의 포지션만 지정할 수 있습니다." }
        }
        this.positionOption = option
    }

    fun decrementPenaltyCount() {
        if (penaltyCount > 0) {
            penaltyCount--
        }
    }

    fun incrementWarningCount(): Int {
        warningCount += 1
        var convertedCount = 0
        // 경고 2회마다 패널티 1회로 자동 전환
        while (warningCount >= WARNING_TO_PENALTY_THRESHOLD) {
            warningCount -= WARNING_TO_PENALTY_THRESHOLD
            penaltyCount += 1
            convertedCount++
        }
        return convertedCount
    }

    fun decrementWarningCount() {
        if (warningCount > 0) {
            warningCount--
        }
    }

    companion object {
        private const val RETENTION_DAYS = 30L
        const val WARNING_TO_PENALTY_THRESHOLD = 2

        fun create(
            club: Club,
            user: User,
            memberRole: MemberRole = MemberRole.USER,
        ): ClubMember = ClubMember(club = club, user = user, memberRole = memberRole)
    }
}
