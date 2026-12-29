package com.weeth.domain.notification.fixture

import com.weeth.domain.notification.domain.entity.UserNotification
import com.weeth.domain.notification.domain.enums.NotificationReferenceType
import com.weeth.domain.notification.domain.enums.NotificationType
import com.weeth.domain.user.domain.entity.User
import com.weeth.domain.user.fixture.UserTestFixture
import com.weeth.global.common.id.TsidBase62Encoder

object UserNotificationTestFixture {
    fun createNotice(
        user: User = UserTestFixture.createActiveUser1(1L),
        clubId: Long = 1L,
        postId: Long = 100L,
        body: String = "중간고사 기간 공지",
        templateVersion: Int? = null,
    ) = UserNotification.create(
        user = user,
        type = NotificationType.NOTICE_CREATED,
        title = "새 공지가 등록되었습니다",
        body = body,
        targetPath = "/clubs/${TsidBase62Encoder.encode(clubId)}/boards/10/posts/$postId",
        clubId = clubId,
        referenceType = NotificationReferenceType.POST,
        referenceId = postId,
        templateVersion = templateVersion,
    )
}
