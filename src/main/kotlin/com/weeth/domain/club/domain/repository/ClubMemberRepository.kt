package com.weeth.domain.club.domain.repository

import com.weeth.domain.club.domain.entity.ClubMember
import com.weeth.domain.club.domain.enums.MemberRole
import com.weeth.domain.club.domain.enums.MemberStatus
import jakarta.persistence.LockModeType
import jakarta.persistence.QueryHint
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.domain.Slice
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.jpa.repository.QueryHints
import org.springframework.data.repository.query.Param

interface ClubMemberRepository :
    JpaRepository<ClubMember, Long>,
    ClubMemberReader {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(QueryHint(name = "jakarta.persistence.lock.timeout", value = "2000"))
    @Query("SELECT cm FROM ClubMember cm JOIN FETCH cm.user WHERE cm.id = :clubMemberId")
    override fun findByIdWithLock(
        @Param("clubMemberId") clubMemberId: Long,
    ): ClubMember?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(QueryHint(name = "jakarta.persistence.lock.timeout", value = "2000"))
    @Query("SELECT cm FROM ClubMember cm JOIN FETCH cm.user JOIN FETCH cm.club WHERE cm.id IN :ids ORDER BY cm.id ASC")
    override fun findAllByIdsWithLock(
        @Param("ids") ids: List<Long>,
    ): List<ClubMember>

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(QueryHint(name = "jakarta.persistence.lock.timeout", value = "2000"))
    @Query(
        """
        SELECT cm
        FROM ClubMember cm
        JOIN FETCH cm.user
        WHERE cm.user.id = :userId
        AND cm.memberStatus = com.weeth.domain.club.domain.enums.MemberStatus.ACTIVE
        ORDER BY cm.id ASC
        """,
    )
    fun findAllActiveByUserIdWithLock(
        @Param("userId") userId: Long,
    ): List<ClubMember>

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(QueryHint(name = "jakarta.persistence.lock.timeout", value = "2000"))
    @Query(
        """
        SELECT cm
        FROM ClubMember cm
        JOIN FETCH cm.club
        WHERE cm.user.id = :userId
        AND cm.club.id IN :clubIds
        AND cm.memberStatus = com.weeth.domain.club.domain.enums.MemberStatus.ACTIVE
        ORDER BY cm.club.id ASC
        """,
    )
    fun findAllActiveByUserIdAndClubIdsWithLock(
        @Param("userId") userId: Long,
        @Param("clubIds") clubIds: List<Long>,
    ): List<ClubMember>

    fun existsByUserProfileIdAndMemberStatus(
        userProfileId: Long,
        memberStatus: MemberStatus,
    ): Boolean

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE ClubMember cm SET cm.userProfile = null WHERE cm.userProfile.id = :profileId")
    fun clearUserProfileReferences(
        @Param("profileId") profileId: Long,
    ): Int

    // 포지션 옵션 삭제 전 참조를 끊어 끊어진 FK를 방지한다. ManageClubPositionOptionUseCase.save()는
    // 요청에 name이 그대로 남은 옵션은 재사용(id 유지)하고, name이 사라진 옵션만 삭제하므로
    // ids는 "이번 저장으로 실제 삭제되는(= name이 요청에서 사라진) 옵션 id"만 전달되어야 한다.
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE ClubMember cm SET cm.positionOption = null WHERE cm.positionOption.id IN :ids")
    fun clearPositionOptionReferences(
        @Param("ids") ids: List<Long>,
    ): Int

    override fun findAllByClubIdAndMemberStatus(
        clubId: Long,
        memberStatus: MemberStatus,
    ): List<ClubMember>

    override fun findByIdOrNull(clubMemberId: Long): ClubMember? = findById(clubMemberId).orElse(null)

    override fun findByClubIdAndUserId(
        clubId: Long,
        userId: Long,
    ): ClubMember?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(QueryHint(name = "jakarta.persistence.lock.timeout", value = "2000"))
    @Query("SELECT cm FROM ClubMember cm WHERE cm.club.id = :clubId AND cm.user.id = :userId")
    override fun findByClubIdAndUserIdWithLock(
        @Param("clubId") clubId: Long,
        @Param("userId") userId: Long,
    ): ClubMember?

    @Query(
        """
        SELECT cm
        FROM ClubMember cm
        JOIN FETCH cm.user
        WHERE cm.club.id = :clubId
        """,
    )
    override fun findAllByClubId(
        @Param("clubId") clubId: Long,
    ): List<ClubMember>

    // 기수 정렬은 별도 엔티티(ClubMemberCardinal)의 최대 기수번호 기준이라 Pageable의 Sort로 표현할 수 없다.
    // 정렬 옵션을 파라미터로 분기하므로 인덱스가 아닌 filesort를 타지만, 동아리 단위 멤버 수라 문제되지 않는다.
    @Query(
        value = """
        SELECT cm
        FROM ClubMember cm
        JOIN FETCH cm.user user
        LEFT JOIN FETCH cm.userProfile
        WHERE cm.club.id = :clubId
        AND (
            :cardinalNumber IS NULL
            OR EXISTS (
                SELECT 1
                FROM ClubMemberCardinal cmc
                WHERE cmc.clubMember = cm
                AND cmc.cardinal.cardinalNumber = :cardinalNumber
            )
        )
        AND (:memberRole IS NULL OR cm.memberRole = :memberRole)
        AND (
            :keyword IS NULL
            OR user.name LIKE CONCAT('%', :keyword, '%')
            OR user.department LIKE CONCAT('%', :keyword, '%')
            OR user.studentId LIKE CONCAT('%', :keyword, '%')
        )
        ORDER BY
            CASE WHEN cm.memberStatus = com.weeth.domain.club.domain.enums.MemberStatus.BANNED
                OR cm.memberStatus = com.weeth.domain.club.domain.enums.MemberStatus.LEFT
                THEN 1 ELSE 0 END ASC,
            CASE WHEN :sortKey = 'CARDINAL_DESC' THEN (
                SELECT MAX(c.cardinal.cardinalNumber) FROM ClubMemberCardinal c WHERE c.clubMember = cm
            ) END DESC,
            CASE WHEN :sortKey = 'CARDINAL_ASC' THEN (
                SELECT MAX(c.cardinal.cardinalNumber) FROM ClubMemberCardinal c WHERE c.clubMember = cm
            ) END ASC,
            CASE WHEN :sortKey = 'NAME_ASC' THEN user.name END ASC,
            CASE WHEN :sortKey = 'JOINED_DESC' THEN cm.createdAt END DESC,
            CASE WHEN :sortKey = 'PENALTY_DESC' THEN cm.penaltyCount END DESC,
            cm.id ASC
        """,
        countQuery = """
        SELECT COUNT(cm)
        FROM ClubMember cm
        JOIN cm.user user
        WHERE cm.club.id = :clubId
        AND (
            :cardinalNumber IS NULL
            OR EXISTS (
                SELECT 1
                FROM ClubMemberCardinal cmc
                WHERE cmc.clubMember = cm
                AND cmc.cardinal.cardinalNumber = :cardinalNumber
            )
        )
        AND (:memberRole IS NULL OR cm.memberRole = :memberRole)
        AND (
            :keyword IS NULL
            OR user.name LIKE CONCAT('%', :keyword, '%')
            OR user.department LIKE CONCAT('%', :keyword, '%')
            OR user.studentId LIKE CONCAT('%', :keyword, '%')
        )
        """,
    )
    override fun findAdminMembers(
        @Param("clubId") clubId: Long,
        @Param("cardinalNumber") cardinalNumber: Int?,
        @Param("memberRole") memberRole: MemberRole?,
        @Param("keyword") keyword: String?,
        @Param("sortKey") sortKey: String,
        pageable: Pageable,
    ): Page<ClubMember>

    @Query(
        """
        SELECT cm
        FROM ClubMember cm
        JOIN FETCH cm.user
        LEFT JOIN FETCH cm.userProfile
        WHERE cm.id = :clubMemberId
        """,
    )
    override fun findAdminMemberDetail(
        @Param("clubMemberId") clubMemberId: Long,
    ): ClubMember?

    override fun findAllByUserId(userId: Long): List<ClubMember>

    @Query(
        """
        SELECT cm
        FROM ClubMember cm
        JOIN FETCH cm.club
        WHERE cm.user.id = :userId
        """,
    )
    override fun findAllByUserIdWithClub(
        @Param("userId") userId: Long,
    ): List<ClubMember>

    @Query(
        """
        SELECT cm
        FROM ClubMember cm
        JOIN FETCH cm.club
        LEFT JOIN FETCH cm.userProfile
        WHERE cm.user.id = :userId
        ORDER BY cm.id ASC
        """,
    )
    override fun findAllByUserIdWithClubAndUserProfile(
        @Param("userId") userId: Long,
    ): List<ClubMember>

    @Query(
        """
        SELECT cm
        FROM ClubMember cm
        JOIN FETCH cm.club
        WHERE cm.user.id = :userId
        AND cm.memberStatus = :memberStatus
        """,
    )
    override fun findAllByUserIdAndMemberStatusWithClub(
        @Param("userId") userId: Long,
        @Param("memberStatus") memberStatus: MemberStatus,
    ): List<ClubMember>

    @Query(
        """
        SELECT cm
        FROM ClubMember cm
        JOIN FETCH cm.club
        LEFT JOIN FETCH cm.userProfile
        WHERE cm.user.id = :userId
        AND cm.memberStatus = :memberStatus
        """,
    )
    override fun findAllByUserIdAndMemberStatusWithClubAndUserProfile(
        @Param("userId") userId: Long,
        @Param("memberStatus") memberStatus: MemberStatus,
    ): List<ClubMember>

    @Query(
        """
        SELECT cm
        FROM ClubMember cm
        WHERE cm.user.id = :userId
        AND cm.memberStatus = com.weeth.domain.club.domain.enums.MemberStatus.ACTIVE
        """,
    )
    override fun findActiveByUserId(
        @Param("userId") userId: Long,
    ): List<ClubMember>

    @Query(
        """
        SELECT COUNT(cm)
        FROM ClubMember cm
        WHERE cm.club.id = :clubId
        AND cm.memberStatus = com.weeth.domain.club.domain.enums.MemberStatus.ACTIVE
        """,
    )
    override fun countActiveByClubId(
        @Param("clubId") clubId: Long,
    ): Long

    @Query(
        """
        SELECT cm.user.id
        FROM ClubMember cm
        WHERE cm.club.id = :clubId
        AND cm.memberStatus = com.weeth.domain.club.domain.enums.MemberStatus.ACTIVE
        AND cm.user.id <> :excludedUserId
        AND EXISTS (
            SELECT cmc.id
            FROM ClubMemberCardinal cmc
            WHERE cmc.clubMember = cm
            AND (
                cmc.cardinal.status = com.weeth.domain.cardinal.domain.enums.CardinalStatus.IN_PROGRESS
                OR cmc.cardinal.cardinalNumber = :cardinalNumber
            )
        )
        ORDER BY cm.id ASC
        """,
    )
    override fun findActiveUserIdsByClubIdExcludingUserId(
        @Param("clubId") clubId: Long,
        @Param("cardinalNumber") cardinalNumber: Int?,
        @Param("excludedUserId") excludedUserId: Long,
    ): List<Long>

    @Query(
        """
        SELECT new com.weeth.domain.club.domain.repository.ClubMemberCount(cm.club.id, COUNT(cm))
        FROM ClubMember cm
        WHERE cm.club.id IN :clubIds
        AND cm.memberStatus = com.weeth.domain.club.domain.enums.MemberStatus.ACTIVE
        GROUP BY cm.club.id
        """,
    )
    override fun countActiveByClubIds(
        @Param("clubIds") clubIds: List<Long>,
    ): List<ClubMemberCount>

    @Query(
        value = """
        SELECT cm
        FROM ClubMember cm
        JOIN FETCH cm.user user
        WHERE cm.club.id = :clubId
        AND cm.memberStatus = com.weeth.domain.club.domain.enums.MemberStatus.ACTIVE
        AND (:keyword IS NULL OR user.name LIKE CONCAT('%', :keyword, '%'))
        ORDER BY cm.id ASC
        """,
        countQuery = """
        SELECT COUNT(cm)
        FROM ClubMember cm
        JOIN cm.user user
        WHERE cm.club.id = :clubId
        AND cm.memberStatus = com.weeth.domain.club.domain.enums.MemberStatus.ACTIVE
        AND (:keyword IS NULL OR user.name LIKE CONCAT('%', :keyword, '%'))
        """,
    )
    override fun findActiveByClubIdAndKeyword(
        @Param("clubId") clubId: Long,
        @Param("keyword") keyword: String?,
        pageable: Pageable,
    ): Page<ClubMember>

    @Query(
        value = """
        SELECT cm
        FROM ClubMember cm
        JOIN FETCH cm.user user
        WHERE cm.club.id = :clubId
        AND cm.memberStatus = com.weeth.domain.club.domain.enums.MemberStatus.ACTIVE
        AND (:keyword IS NULL OR user.name LIKE CONCAT('%', :keyword, '%'))
        AND NOT EXISTS (
            SELECT target.id
            FROM AccountPaymentTarget target
            WHERE target.account.id = :accountId
            AND target.clubMember = cm
            AND target.targetStatus = com.weeth.domain.account.domain.enums.AccountTargetStatus.TARGETED
        )
        ORDER BY cm.id ASC
        """,
        countQuery = """
        SELECT COUNT(cm)
        FROM ClubMember cm
        JOIN cm.user user
        WHERE cm.club.id = :clubId
        AND cm.memberStatus = com.weeth.domain.club.domain.enums.MemberStatus.ACTIVE
        AND (:keyword IS NULL OR user.name LIKE CONCAT('%', :keyword, '%'))
        AND NOT EXISTS (
            SELECT target.id
            FROM AccountPaymentTarget target
            WHERE target.account.id = :accountId
            AND target.clubMember = cm
            AND target.targetStatus = com.weeth.domain.account.domain.enums.AccountTargetStatus.TARGETED
        )
        """,
    )
    override fun findExcludedPaymentTargetCandidates(
        @Param("clubId") clubId: Long,
        @Param("accountId") accountId: Long,
        @Param("keyword") keyword: String?,
        pageable: Pageable,
    ): Page<ClubMember>

    @Query(
        """
        SELECT COUNT(cm)
        FROM ClubMember cm
        WHERE cm.club.id = :clubId
        AND cm.memberStatus = com.weeth.domain.club.domain.enums.MemberStatus.ACTIVE
        AND EXISTS (
            SELECT 1
            FROM ClubMemberCardinal cmc
            WHERE cmc.clubMember = cm
            AND cmc.cardinal.cardinalNumber = :cardinalNumber
        )
        """,
    )
    override fun countActiveByClubIdAndCardinalNumber(
        @Param("clubId") clubId: Long,
        @Param("cardinalNumber") cardinalNumber: Int,
    ): Long

    @Query(
        value = """
        SELECT cm
        FROM ClubMember cm
        JOIN FETCH cm.user user
        LEFT JOIN FETCH cm.userProfile
        WHERE cm.club.id = :clubId
        AND cm.memberStatus = com.weeth.domain.club.domain.enums.MemberStatus.ACTIVE
        AND EXISTS (
            SELECT 1
            FROM ClubMemberCardinal cmc
            WHERE cmc.clubMember = cm
            AND cmc.cardinal.cardinalNumber = :cardinalNumber
        )
        AND (:keyword IS NULL OR user.name LIKE CONCAT('%', :keyword, '%'))
        ORDER BY cm.id ASC
        """,
        countQuery = """
        SELECT COUNT(cm)
        FROM ClubMember cm
        JOIN cm.user user
        WHERE cm.club.id = :clubId
        AND cm.memberStatus = com.weeth.domain.club.domain.enums.MemberStatus.ACTIVE
        AND EXISTS (
            SELECT 1
            FROM ClubMemberCardinal cmc
            WHERE cmc.clubMember = cm
            AND cmc.cardinal.cardinalNumber = :cardinalNumber
        )
        AND (:keyword IS NULL OR user.name LIKE CONCAT('%', :keyword, '%'))
        """,
    )
    override fun findActiveByClubIdAndCardinalNumberAndKeyword(
        @Param("clubId") clubId: Long,
        @Param("cardinalNumber") cardinalNumber: Int,
        @Param("keyword") keyword: String?,
        pageable: Pageable,
    ): Page<ClubMember>

    @Query(
        value = """
        SELECT cm
        FROM ClubMember cm
        JOIN FETCH cm.user user
        LEFT JOIN FETCH cm.userProfile
        WHERE cm.club.id = :clubId
        AND cm.memberStatus = com.weeth.domain.club.domain.enums.MemberStatus.ACTIVE
        AND EXISTS (
            SELECT 1
            FROM ClubMemberCardinal cmc
            WHERE cmc.clubMember = cm
            AND cmc.cardinal.cardinalNumber = :cardinalNumber
        )
        AND (:keyword IS NULL OR user.name LIKE CONCAT('%', :keyword, '%'))
        AND NOT EXISTS (
            SELECT target.id
            FROM AccountPaymentTarget target
            WHERE target.account.id = :accountId
            AND target.clubMember = cm
            AND target.targetStatus = com.weeth.domain.account.domain.enums.AccountTargetStatus.TARGETED
        )
        ORDER BY cm.id ASC
        """,
        countQuery = """
        SELECT COUNT(cm)
        FROM ClubMember cm
        JOIN cm.user user
        WHERE cm.club.id = :clubId
        AND cm.memberStatus = com.weeth.domain.club.domain.enums.MemberStatus.ACTIVE
        AND EXISTS (
            SELECT 1
            FROM ClubMemberCardinal cmc
            WHERE cmc.clubMember = cm
            AND cmc.cardinal.cardinalNumber = :cardinalNumber
        )
        AND (:keyword IS NULL OR user.name LIKE CONCAT('%', :keyword, '%'))
        AND NOT EXISTS (
            SELECT target.id
            FROM AccountPaymentTarget target
            WHERE target.account.id = :accountId
            AND target.clubMember = cm
            AND target.targetStatus = com.weeth.domain.account.domain.enums.AccountTargetStatus.TARGETED
        )
        """,
    )
    override fun findExcludedPaymentTargetCandidatesByCardinal(
        @Param("clubId") clubId: Long,
        @Param("cardinalNumber") cardinalNumber: Int,
        @Param("accountId") accountId: Long,
        @Param("keyword") keyword: String?,
        pageable: Pageable,
    ): Page<ClubMember>

    @Query(
        """
        SELECT COUNT(cm)
        FROM ClubMember cm
        WHERE cm.user.id = :userId
        AND cm.memberStatus = :memberStatus
        AND cm.memberRole = :memberRole
        """,
    )
    override fun countByUserIdAndMemberStatusAndMemberRole(
        @Param("userId") userId: Long,
        @Param("memberStatus") memberStatus: MemberStatus,
        @Param("memberRole") memberRole: MemberRole,
    ): Long

    @Query(
        """
        SELECT cm
        FROM ClubMember cm
        JOIN FETCH cm.user
        WHERE cm.club.id = :clubId
        AND cm.user.id IN :userIds
        """,
    )
    override fun findAllByClubIdAndUserIds(
        @Param("clubId") clubId: Long,
        @Param("userIds") userIds: List<Long>,
    ): List<ClubMember>

    @Query(
        """
        SELECT cm
        FROM ClubMember cm
        JOIN FETCH cm.user
        LEFT JOIN FETCH cm.userProfile
        WHERE cm.club.id = :clubId
        AND cm.memberStatus = com.weeth.domain.club.domain.enums.MemberStatus.ACTIVE
        AND (:memberRole IS NULL OR cm.memberRole = :memberRole)
        AND (
            :cardinalNumber IS NULL
            OR EXISTS (
                SELECT 1
                FROM ClubMemberCardinal cmc
                WHERE cmc.clubMember = cm
                AND cmc.cardinal.cardinalNumber = :cardinalNumber
            )
        )
        AND (:keyword IS NULL OR COALESCE(cm.userProfile.name, cm.user.name) LIKE CONCAT('%', :keyword, '%'))
        AND (:positionOptionId IS NULL OR cm.positionOption.id = :positionOptionId)
        ORDER BY
            (SELECT MAX(c.cardinal.cardinalNumber) FROM ClubMemberCardinal c WHERE c.clubMember = cm) DESC,
            cm.id ASC
        """,
    )
    override fun findPublicMembers(
        @Param("clubId") clubId: Long,
        @Param("cardinalNumber") cardinalNumber: Int?,
        @Param("memberRole") memberRole: MemberRole?,
        @Param("keyword") keyword: String?,
        @Param("positionOptionId") positionOptionId: Long?,
        pageable: Pageable,
    ): Slice<ClubMember>

    @Query(
        """
        SELECT cm
        FROM ClubMember cm
        JOIN FETCH cm.user
        LEFT JOIN FETCH cm.userProfile
        WHERE cm.id = :clubMemberId
        AND cm.club.id = :clubId
        AND cm.memberStatus = com.weeth.domain.club.domain.enums.MemberStatus.ACTIVE
        """,
    )
    override fun findPublicMemberDetail(
        @Param("clubId") clubId: Long,
        @Param("clubMemberId") clubMemberId: Long,
    ): ClubMember?
}
