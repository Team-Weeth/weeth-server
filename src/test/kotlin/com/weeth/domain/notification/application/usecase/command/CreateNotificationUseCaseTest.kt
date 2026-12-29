package com.weeth.domain.notification.application.usecase.command

import com.weeth.domain.notification.application.event.NotificationCreatedEvent
import com.weeth.domain.notification.application.event.NotificationsCreatedEvent
import com.weeth.domain.notification.domain.entity.NotificationFailure
import com.weeth.domain.notification.domain.entity.UserNotification
import com.weeth.domain.notification.domain.enums.NotificationChannel
import com.weeth.domain.notification.domain.enums.NotificationTemplateFailureReason
import com.weeth.domain.notification.domain.enums.NotificationType
import com.weeth.domain.notification.domain.port.NotificationTemplateProvider
import com.weeth.domain.notification.domain.port.UserNotificationBulkWriter
import com.weeth.domain.notification.domain.repository.NotificationEventRepository
import com.weeth.domain.notification.domain.repository.NotificationFailureRepository
import com.weeth.domain.notification.domain.service.NotificationRecipientPolicy
import com.weeth.domain.notification.domain.service.NotificationTemplateRenderer
import com.weeth.domain.notification.domain.vo.NotificationCreation
import com.weeth.domain.notification.domain.vo.NotificationTemplate
import com.weeth.domain.notification.fixture.NotificationRequestTestFixture
import com.weeth.domain.user.domain.repository.UserReader
import com.weeth.domain.user.fixture.UserTestFixture
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.springframework.context.ApplicationEventPublisher

class CreateNotificationUseCaseTest :
    DescribeSpec({
        val users = mockk<UserReader>()
        val writer = mockk<UserNotificationBulkWriter>()
        val publisher = mockk<ApplicationEventPublisher>()
        val recipients = mockk<NotificationRecipientPolicy>()
        val templates = mockk<NotificationTemplateProvider>()
        val failures = mockk<NotificationFailureRepository>()
        val enqueue = mockk<EnqueueNotificationDeliveryUseCase>()
        val events = mockk<NotificationEventRepository>()
        val useCase =
            CreateNotificationUseCase(
                users,
                writer,
                publisher,
                recipients,
                NotificationTemplateRenderer(templates),
                failures,
                enqueue,
                events,
            )

        beforeTest {
            clearMocks(users, writer, publisher, recipients, templates, failures, enqueue, events)
            every { events.claimIfAbsent(any(), any()) } returns 1
            every { recipients.filterEligibleUserIds(any(), any(), any()) } answers { thirdArg() }
            every { templates.find(any(), any(), any()) } answers {
                val push = secondArg<NotificationChannel>() == NotificationChannel.PUSH
                NotificationTemplate(
                    if (push) 2 else 1,
                    if (push) "푸시 제목" else "앱 내 제목",
                    "{noticeTitle}",
                    setOf("noticeTitle"),
                )
            }
            every { users.findAllByIds(any()) } answers {
                firstArg<List<Long>>().map { UserTestFixture.createActiveUser1(it) }
            }
            every { writer.saveAll(any()) } returns Unit
            every { publisher.publishEvent(any<Any>()) } returns Unit
            every { failures.save(any()) } answers { firstArg() }
        }

        describe("사용자별 알림 일괄 생성") {
            it("legacy 경고 목록도 동일 이벤트를 한 번만 선점하고 재전달 시 다시 생성하지 않는다") {
                val request =
                    NotificationRequestTestFixture.createNotice().copy(
                        type = NotificationType.WARNING_ASSIGNED,
                        eventId = "WARNING_ASSIGNED:62:100",
                    )
                val creation = NotificationCreation(request, listOf(2L))
                val saved = slot<List<UserNotification>>()
                every { events.claimIfAbsent(request.eventId, request.clubId) } returnsMany listOf(1, 0)
                every { writer.saveAll(capture(saved)) } returns Unit

                useCase.executeBatch(listOf(creation, creation))
                useCase.executeBatch(listOf(creation))

                saved.captured.single().eventId shouldBe request.eventId
                verify(exactly = 2) { events.claimIfAbsent(request.eventId, request.clubId) }
                verify(exactly = 1) { writer.saveAll(any()) }
                verify(exactly = 1) { publisher.publishEvent(any<NotificationsCreatedEvent>()) }
            }

            it("100명 수신 설정·사용자 조회와 앱 알림 저장을 한 번씩 하고 푸시 목록 이벤트 하나를 발행한다") {
                val requests =
                    (1L..100L).map { id ->
                        NotificationCreation(NotificationRequestTestFixture.createNotice(postId = id), listOf(id))
                    }
                val notifications = slot<List<UserNotification>>()
                val event = slot<NotificationsCreatedEvent>()
                every { writer.saveAll(capture(notifications)) } returns Unit
                every { publisher.publishEvent(capture(event)) } returns Unit

                useCase.executeBatch(requests)

                notifications.captured.size shouldBe 100
                event.captured.notifications.size shouldBe 100
                verify(exactly = 1) { recipients.filterEligibleUserIds(62L, any(), (1L..100L).toList()) }
                verify(exactly = 1) { users.findAllByIds((1L..100L).toList()) }
                verify(exactly = 1) { writer.saveAll(any()) }
                verify(exactly = 1) { publisher.publishEvent(any<Any>()) }
            }

            it("빈 목록은 조회·저장·발송을 하지 않는다") {
                useCase.executeBatch(emptyList())
                verify(exactly = 0) {
                    recipients.filterEligibleUserIds(any(), any(), any())
                    users.findAllByIds(any())
                    writer.saveAll(any())
                    publisher.publishEvent(any<Any>())
                }
            }

            it("목록의 잘못된 템플릿 변수는 실패를 기록하고 다른 알림은 생성한다") {
                val saved = slot<List<UserNotification>>()
                val event = slot<NotificationsCreatedEvent>()
                every { writer.saveAll(capture(saved)) } returns Unit
                every { publisher.publishEvent(capture(event)) } returns Unit

                useCase.executeBatch(
                    listOf(
                        NotificationCreation(
                            NotificationRequestTestFixture.createNotice(postId = 1L, title = null),
                            listOf(1L),
                        ),
                        NotificationCreation(
                            NotificationRequestTestFixture.createNotice(postId = 2L, title = "정상"),
                            listOf(2L),
                        ),
                    ),
                )

                saved.captured
                    .single()
                    .user.id shouldBe 2L
                event.captured.notifications
                    .single()
                    .targetUserIds shouldBe listOf(2L)
                verify(exactly = 1) { failures.save(any()) }
            }
        }

        describe("템플릿 기반 공지 생성") {
            it("채널별 제목·본문·버전을 분리하고 앱 내 알림과 푸시 snapshot을 생성한다") {
                val notifications = slot<List<UserNotification>>()
                val event = slot<NotificationCreatedEvent>()
                every { writer.saveAll(capture(notifications)) } returns Unit
                every { publisher.publishEvent(capture(event)) } returns Unit
                useCase.execute(NotificationRequestTestFixture.createNotice(title = "가".repeat(300)), listOf(2L))
                notifications.captured.single().title shouldBe "앱 내 제목"
                notifications.captured
                    .single()
                    .body.length shouldBe 255
                notifications.captured
                    .single()
                    .body
                    .last() shouldBe '…'
                notifications.captured.single().templateVersion shouldBe 1
                event.captured.pushMessage.title shouldBe "푸시 제목"
                event.captured.pushMessage.templateVersion shouldBe 2
                event.captured.targetUserIds shouldBe listOf(2L)
            }

            it("후보가 없거나 모두 수신 거부이면 저장·렌더링·이벤트 발행을 하지 않는다") {
                useCase.execute(NotificationRequestTestFixture.createNotice(), emptyList())
                every { recipients.filterEligibleUserIds(any(), any(), any()) } returns emptyList()
                useCase.execute(NotificationRequestTestFixture.createNotice(), listOf(2L))
                verify(exactly = 0) {
                    users.findAllByIds(any())
                    writer.saveAll(any())
                    templates.find(any(), any(), any())
                    publisher.publishEvent(any<Any>())
                }
            }

            it("허용된 사용자 중 실제 조회된 사용자만 저장·발송한다") {
                every { recipients.filterEligibleUserIds(any(), any(), any()) } returns listOf(2L, 3L)
                every { users.findAllByIds(listOf(2L, 3L)) } returns listOf(UserTestFixture.createActiveUser1(2L))
                val event = slot<NotificationCreatedEvent>()
                every { publisher.publishEvent(capture(event)) } returns Unit
                useCase.execute(NotificationRequestTestFixture.createNotice(), listOf(2L, 3L, 4L))
                event.captured.targetUserIds shouldBe listOf(2L)
            }

            it("필수 변수 누락은 비즈니스 예외 없이 실패 이력만 저장한다") {
                val failure = slot<NotificationFailure>()
                every { failures.save(capture(failure)) } answers { firstArg() }
                useCase.execute(NotificationRequestTestFixture.createNotice(title = null), listOf(2L))
                failure.captured.eventId shouldBe "NOTICE_CREATED:62:100"
                failure.captured.reason shouldBe NotificationTemplateFailureReason.MISSING_VARIABLES
                failure.captured.missingVariables shouldBe "noticeTitle"
                failure.captured.channel shouldBe NotificationChannel.IN_APP
                verify(exactly = 0) {
                    writer.saveAll(any())
                    publisher.publishEvent(any<Any>())
                }
            }

            it("PUSH 템플릿이 없으면 앱 내 알림도 저장하지 않고 PUSH 실패를 기록한다") {
                every { templates.find(any(), NotificationChannel.PUSH, any()) } returns null
                val failure = slot<NotificationFailure>()
                every { failures.save(capture(failure)) } answers { firstArg() }
                useCase.execute(NotificationRequestTestFixture.createNotice(), listOf(2L))
                failure.captured.channel shouldBe NotificationChannel.PUSH
                failure.captured.reason shouldBe NotificationTemplateFailureReason.TEMPLATE_NOT_FOUND
                verify(exactly = 0) {
                    writer.saveAll(any())
                    publisher.publishEvent(any<Any>())
                }
            }
        }
    })
