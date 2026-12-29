package com.weeth.domain.notification.domain.repository

import com.weeth.domain.notification.fixture.NotificationMigrationTestFixture
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import org.springframework.core.io.ClassPathResource
import org.springframework.jdbc.datasource.init.ScriptUtils
import java.sql.SQLException

class NotificationMigrationTest :
    StringSpec({
        val mysql = NotificationMigrationTestFixture.createMysql()
        beforeSpec { mysql.start() }
        afterSpec { mysql.stop() }

        "V29 migration은 MySQL에서 기본값·복합 유니크 키·참조 무결성을 적용한다" {
            NotificationMigrationTestFixture.withCleanSchema(mysql) { connection ->
                connection.createStatement().use { statement ->
                    statement.execute("CREATE TABLE users (user_id BIGINT NOT NULL PRIMARY KEY)")
                    statement.execute("CREATE TABLE club (club_id BIGINT NOT NULL PRIMARY KEY)")
                    statement.execute("INSERT INTO users VALUES (1), (2)")
                    statement.execute("INSERT INTO club VALUES (10), (20)")
                }
                ScriptUtils.executeSqlScript(
                    connection,
                    ClassPathResource("db/migration/V29__add_notification_preferences.sql"),
                )
                connection.createStatement().use { statement ->
                    statement.execute("INSERT INTO notification_setting (user_id, club_id) VALUES (1, 10)")
                    statement
                        .executeQuery(
                            "SELECT master_enabled FROM notification_setting WHERE user_id=1 AND club_id=10",
                        ).use {
                            it.next() shouldBe true
                            it.getBoolean(1) shouldBe true
                        }
                    shouldThrow<SQLException> {
                        statement.execute("INSERT INTO notification_setting (user_id, club_id) VALUES (1, 10)")
                    }
                    statement.execute("INSERT INTO notification_setting (user_id, club_id) VALUES (1, 20), (2, 10)")
                    statement.execute(
                        "INSERT INTO notification_preference (user_id, club_id, category) VALUES (1, 10, 'NOTICE')",
                    )
                    statement
                        .executeQuery(
                            "SELECT enabled FROM notification_preference WHERE user_id=1 AND club_id=10",
                        ).use {
                            it.next() shouldBe true
                            it.getBoolean(1) shouldBe true
                        }
                    shouldThrow<SQLException> {
                        statement.execute(
                            "INSERT INTO notification_preference (user_id, club_id, category) VALUES (1, 10, 'NOTICE')",
                        )
                    }
                    statement.execute(
                        "INSERT INTO notification_preference (user_id, club_id, category) VALUES (1, 10, 'SCHEDULE')",
                    )
                    shouldThrow<SQLException> {
                        statement.execute("INSERT INTO notification_setting (user_id, club_id) VALUES (99, 10)")
                    }
                    shouldThrow<SQLException> {
                        statement.execute(
                            "INSERT INTO notification_preference (user_id, club_id, category) VALUES (1, 99, 'NOTICE')",
                        )
                    }
                }
            }
        }

        "V30은 기존 알림 데이터를 보존하며 nullable 버전과 실패 추적 테이블을 추가한다" {
            NotificationMigrationTestFixture.withCleanSchema(mysql) { connection ->
                connection.createStatement().use { statement ->
                    statement.execute(
                        "CREATE TABLE user_notification (user_notification_id BIGINT PRIMARY KEY, body VARCHAR(255))",
                    )
                    statement.execute("INSERT INTO user_notification VALUES (1, '기존 알림')")
                }
                ScriptUtils.executeSqlScript(
                    connection,
                    ClassPathResource("db/migration/V30__add_notification_templates_and_failures.sql"),
                )
                connection.createStatement().use { statement ->
                    statement
                        .executeQuery(
                            "SELECT body, template_version FROM user_notification WHERE user_notification_id=1",
                        ).use {
                            it.next() shouldBe true
                            it.getString("body") shouldBe "기존 알림"
                            it.getObject("template_version") shouldBe null
                        }
                    statement.execute(
                        """
                        INSERT INTO notification_failure (event_id, club_id, type, channel, template_version, reason, missing_variables)
                        VALUES ('NOTICE_CREATED:1:1', 1, 'NOTICE_CREATED', 'PUSH', 2, 'MISSING_VARIABLES', 'noticeTitle')
                        """.trimIndent(),
                    )
                    statement.executeQuery("SELECT event_id, reason, template_version FROM notification_failure").use {
                        it.next() shouldBe true
                        it.getString("event_id") shouldBe "NOTICE_CREATED:1:1"
                        it.getString("reason") shouldBe "MISSING_VARIABLES"
                        it.getInt("template_version") shouldBe 2
                    }
                }
            }
        }

        "V31은 기존 알림을 보존하며 이벤트·사용자·채널 및 Outbox·토큰 중복을 제한한다" {
            NotificationMigrationTestFixture.withCleanSchema(mysql) { connection ->
                connection.createStatement().use { statement ->
                    statement.execute(
                        "CREATE TABLE user_notification (user_notification_id BIGINT PRIMARY KEY, user_id BIGINT NOT NULL)",
                    )
                    statement.execute("INSERT INTO user_notification VALUES (1, 10), (2, 10)")
                }
                ScriptUtils.executeSqlScript(
                    connection,
                    ClassPathResource("db/migration/V31__add_notification_outbox_and_delivery.sql"),
                )
                connection.createStatement().use { statement ->
                    statement.executeQuery("SELECT COUNT(*) FROM user_notification WHERE event_id IS NULL").use {
                        it.next()
                        it.getInt(1) shouldBe
                            2
                    }
                    statement.execute("UPDATE user_notification SET event_id='event' WHERE user_notification_id=1")
                    shouldThrow<SQLException> {
                        statement.execute("UPDATE user_notification SET event_id='event' WHERE user_notification_id=2")
                    }
                    statement.executeUpdate(
                        "INSERT IGNORE INTO notification_event (event_id, club_id) VALUES ('event', 1)",
                    ) shouldBe
                        1
                    statement.executeUpdate(
                        "INSERT IGNORE INTO notification_event (event_id, club_id) VALUES ('event', 1)",
                    ) shouldBe
                        0
                    val insertDelivery =
                        """
                        INSERT INTO notification_delivery
                        (event_id, user_id, club_id, type, channel, title, body, template_version, payload_data, status, attempt_count, targets_initialized, next_attempt_at)
                        VALUES ('event', 10, 1, 'NOTICE_CREATED', 'PUSH', '제목', '본문', 1, '{}', 'PENDING', 0, false, CURRENT_TIMESTAMP(6))
                        """.trimIndent()
                    statement.execute(insertDelivery)
                    shouldThrow<SQLException> { statement.execute(insertDelivery) }
                    val deliveryId =
                        statement
                            .executeQuery(
                                "SELECT notification_delivery_id FROM notification_delivery",
                            ).use {
                                it.next()
                                it.getLong(1)
                            }
                    val insertOutbox =
                        """
                        INSERT INTO notification_outbox (delivery_id, event_id, status, attempt_count, next_attempt_at)
                        VALUES ($deliveryId, 'event', 'PENDING', 0, CURRENT_TIMESTAMP(6))
                        """.trimIndent()
                    statement.execute(insertOutbox)
                    shouldThrow<SQLException> { statement.execute(insertOutbox) }
                    val insertTarget =
                        """
                        INSERT INTO notification_delivery_target (delivery_id, token_id, registered_at, status)
                        VALUES ($deliveryId, 20, CURRENT_TIMESTAMP(6), 'PENDING')
                        """.trimIndent()
                    statement.execute(insertTarget)
                    shouldThrow<SQLException> { statement.execute(insertTarget) }
                    shouldThrow<SQLException> {
                        statement.execute(
                            "INSERT INTO notification_delivery_target (delivery_id, token_id, registered_at, status) VALUES (99999, 20, CURRENT_TIMESTAMP(6), 'PENDING')",
                        )
                    }
                    ScriptUtils.executeSqlScript(
                        connection,
                        ClassPathResource("db/migration/V32__add_notification_dispatch_generation.sql"),
                    )
                    listOf("notification_delivery", "notification_outbox").forEach { table ->
                        statement.executeQuery("SELECT generation FROM $table").use {
                            it.next() shouldBe true
                            it.getLong(1) shouldBe 0L
                        }
                    }
                    ScriptUtils.executeSqlScript(
                        connection,
                        ClassPathResource("db/migration/V33__add_session_day_reminder.sql"),
                    )
                    statement.executeQuery("SELECT source_session_ids, expires_at FROM notification_delivery").use {
                        it.next() shouldBe true
                        it.getObject(1) shouldBe null
                        it.getObject(2) shouldBe null
                    }
                    val insertRun =
                        """
                        INSERT INTO notification_schedule_run (club_id, local_date, job_type, status)
                        VALUES (1, '2026-11-10', 'SESSION_DAY_REMINDER', 'PENDING')
                        """.trimIndent()
                    statement.execute(insertRun)
                    shouldThrow<SQLException> { statement.execute(insertRun) }
                }
            }
        }
    })
