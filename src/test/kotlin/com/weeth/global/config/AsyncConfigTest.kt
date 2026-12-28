package com.weeth.global.config

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class AsyncConfigTest :
    StringSpec({
        "알림 전용 풀이 꽉 차도 100개 후속 작업을 버리지 않고 호출 스레드에서 처리한다" {
            val executor = AsyncConfig().notificationExecutor()
            val release = CountDownLatch(1)
            val started = CountDownLatch(executor.maxPoolSize)
            try {
                repeat(executor.maxPoolSize + executor.queueCapacity) {
                    executor.execute {
                        started.countDown()
                        check(release.await(10, TimeUnit.SECONDS))
                    }
                }
                started.await(5, TimeUnit.SECONDS) shouldBe true
                val completed = AtomicInteger()
                val caller = Thread.currentThread()
                repeat(100) {
                    executor.execute {
                        Thread.currentThread() shouldBe caller
                        completed.incrementAndGet()
                    }
                }
                completed.get() shouldBe 100
            } finally {
                release.countDown()
                executor.shutdown()
            }
        }

        "종료된 알림 풀에 들어온 작업도 거절 정책에서 조용히 버리지 않는다" {
            val executor = AsyncConfig().notificationExecutor()
            executor.shutdown()
            var completed = false
            executor.execute { completed = true }
            completed shouldBe true
        }
    })
