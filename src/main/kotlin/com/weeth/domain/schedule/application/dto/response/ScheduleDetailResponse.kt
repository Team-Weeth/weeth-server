package com.weeth.domain.schedule.application.dto.response

import com.weeth.domain.schedule.domain.enums.Type
import io.swagger.v3.oas.annotations.media.Schema
import java.time.LocalDateTime

data class ScheduleDetailResponse(
    @field:Schema(description = "일정 ID", example = "1")
    val id: Long,
    @field:Schema(description = "일정 유형", example = "SESSION")
    val type: Type,
    @field:Schema(description = "일정이 속한 캘린더 ID", example = "115")
    val calendarId: Long,
    @field:Schema(description = "제목", example = "1주차 정기모임")
    val title: String,
    @field:Schema(description = "설명")
    val description: String?,
    @field:Schema(description = "장소", example = "가천대 체육관")
    val location: String?,
    @field:Schema(description = "시작 시간")
    val start: LocalDateTime,
    @field:Schema(description = "종료 시간")
    val end: LocalDateTime,
    @field:Schema(
        description = "생성자 이름. 탈퇴했거나 멤버 기록이 없으면 '탈퇴한 사용자', 생성자 정보가 없으면 null",
        example = "홍길동",
        nullable = true,
    )
    val creatorName: String?,
    @field:Schema(
        description = "생성자의 동아리 멤버 ID (멤버 상세 조회 시 사용). 활동 중인 멤버가 아니거나 멤버 기록이 없으면 null",
        example = "1",
        nullable = true,
    )
    val creatorClubMemberId: Long?,
    @field:Schema(
        description = "생성자 프로필 이미지 URL (사진 미설정, 탈퇴한 멤버, 멤버 기록이 없는 경우 null)",
        example = "https://cdn.weeth.com/profile/1.png",
        nullable = true,
    )
    val creatorProfileImageUrl: String?,
    @field:Schema(description = "내 출석 상태 (SESSION만, EVENT는 null)")
    val myAttendanceStatus: ScheduleAttendanceStatus?,
    @field:Schema(description = "출석 완료 시간 (COMPLETED일 때만, 나머지는 null)")
    val attendedAt: LocalDateTime?,
    @field:Schema(
        description = "참석자 수 (SESSION만, EVENT는 null). 출석 체크 시작(시작 10분 전) 전에는 참석 예정자(PENDING), 이후에는 출석(ATTEND) 인원",
    )
    val totalAttendees: Int?,
    @field:Schema(
        description = "참석자 목록 (SESSION만, EVENT는 null). 출석 체크 시작 전에는 참석 예정자(PENDING), 이후에는 출석(ATTEND) 인원이며 결석은 제외",
    )
    val attendees: List<AttendeeResponse>?,
)
