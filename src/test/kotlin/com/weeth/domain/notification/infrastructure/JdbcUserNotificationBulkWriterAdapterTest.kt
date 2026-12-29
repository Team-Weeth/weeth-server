package com.weeth.domain.notification.infrastructure

import com.weeth.domain.notification.fixture.UserNotificationTestFixture
import com.weeth.domain.user.fixture.UserTestFixture
import io.kotest.core.spec.style.StringSpec
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.PreparedStatementSetter
import java.sql.PreparedStatement

class JdbcUserNotificationBulkWriterAdapterTest :
    StringSpec({
        val jdbcTemplate = mockk<JdbcTemplate>()
        val adapter = JdbcUserNotificationBulkWriterAdapter(jdbcTemplate)

        beforeTest { clearMocks(jdbcTemplate) }

        "알림을 500건 단위의 multi-row INSERT로 저장한다" {
            every { jdbcTemplate.update(any<String>(), any<PreparedStatementSetter>()) } returns 1
            val user = UserTestFixture.createActiveUser1(1L)
            val notifications = List(501) { UserNotificationTestFixture.createNotice(user, clubId = 62L) }

            adapter.saveAll(notifications)

            verify(exactly = 2) { jdbcTemplate.update(any<String>(), any<PreparedStatementSetter>()) }
        }

        "렌더링에 사용한 템플릿 버전을 INSERT에 저장한다" {
            val setter = slot<PreparedStatementSetter>()
            val statement = mockk<PreparedStatement>(relaxed = true)
            every { jdbcTemplate.update(match<String> { "template_version" in it }, capture(setter)) } returns 1
            adapter.saveAll(listOf(UserNotificationTestFixture.createNotice(templateVersion = 3)))
            setter.captured.setValues(statement)
            verify { statement.setInt(11, 3) }
        }
    })
