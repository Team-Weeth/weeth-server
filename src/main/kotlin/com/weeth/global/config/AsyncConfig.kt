package com.weeth.global.config

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor
import java.util.concurrent.Executor

@Configuration
class AsyncConfig {
    @Bean(name = ["notificationExecutor"])
    fun notificationExecutor(): ThreadPoolTaskExecutor =
        ThreadPoolTaskExecutor().apply {
            corePoolSize = 2
            maxPoolSize = 4
            queueCapacity = 50
            setThreadNamePrefix("notification-")
            // CallerRunsPolicy는 shutdown 상태에서 버리므로 종료 중에도 호출 쪽에서 처리한다.
            setRejectedExecutionHandler { task, _ -> task.run() }
            setAcceptTasksAfterContextClose(true)
            setWaitForTasksToCompleteOnShutdown(true)
            setAwaitTerminationSeconds(30)
            initialize()
        }

    @Bean(name = ["taskExecutor"])
    fun taskExecutor(): Executor =
        ThreadPoolTaskExecutor().apply {
            corePoolSize = 5
            maxPoolSize = 10
            queueCapacity = 50
            setThreadNamePrefix("async-")
            initialize()
        }
}
