package com.weeth.domain.notification.application.event

import com.weeth.domain.notification.application.usecase.command.SendPushNotificationUseCase
import com.weeth.domain.notification.fixture.NotificationCreatedEventTestFixture
import com.weeth.global.config.AsyncConfig
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.springframework.boot.test.context.TestComponent
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider
import org.springframework.context.annotation.Import
import org.springframework.core.type.filter.AnnotationTypeFilter
import org.springframework.scheduling.annotation.EnableAsync
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class SendPushNotificationEventListenerTest :
    StringSpec({
        "알림 비동기 테스트 설정은 전체 앱의 일반 컴포넌트 스캔에 섞이지 않는다" {
            val scanner = ClassPathScanningCandidateComponentProvider(true)
            scanner.addExcludeFilter(AnnotationTypeFilter(TestComponent::class.java))

            val components = scanner.findCandidateComponents("com.weeth.domain.notification.application.event")

            components.none { it.beanClassName == NotificationAsyncTestConfiguration::class.java.name } shouldBe true
        }

        "개별 발송 실패가 목록의 나머지 발송을 중단하지 않는다" {
            val sender = mockk<SendPushNotificationUseCase>()
            val events =
                (1L..3L).map {
                    NotificationCreatedEventTestFixture.createNotice(
                        postId = it,
                        targetUserIds = listOf(it),
                    )
                }
            every { sender.execute(any()) } returns Unit
            every { sender.execute(events.first()) } throws IllegalStateException("FCM unavailable")
            SendPushNotificationEventListener(sender).handle(NotificationsCreatedEvent(events))
            events.forEach { verify(exactly = 1) { sender.execute(it) } }
        }

        "100명 목록은 전용 실행 풀에 비동기 작업 하나만 제출한다" {
            val runner =
                ApplicationContextRunner().withUserConfiguration(
                    NotificationAsyncTestConfiguration::class.java,
                )
            runner.run { context ->
                val completed = CountDownLatch(100)
                val threads = ConcurrentLinkedQueue<String>()
                val sender = context.getBean(SendPushNotificationUseCase::class.java)
                every { sender.execute(any()) } answers {
                    threads.add(Thread.currentThread().name)
                    completed.countDown()
                }
                val events =
                    (1L..100L).map {
                        NotificationCreatedEventTestFixture.createNotice(postId = it, targetUserIds = listOf(it))
                    }
                context.getBean(SendPushNotificationEventListener::class.java).handle(NotificationsCreatedEvent(events))
                completed.await(5, TimeUnit.SECONDS) shouldBe true
                threads.all { it.startsWith("notification-") } shouldBe true
                context
                    .getBean("notificationExecutor", ThreadPoolTaskExecutor::class.java)
                    .threadPoolExecutor.taskCount shouldBe 1L
            }
        }
    })

@TestConfiguration(proxyBeanMethods = false)
@EnableAsync
@Import(AsyncConfig::class, SendPushNotificationEventListener::class)
private class NotificationAsyncTestConfiguration {
    @Bean
    fun sendPushNotificationUseCase() = mockk<SendPushNotificationUseCase>()
}
