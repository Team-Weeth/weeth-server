package com.weeth.domain.notification.fixture

import org.testcontainers.containers.MySQLContainer
import org.testcontainers.utility.DockerImageName
import java.sql.Connection
import java.sql.DriverManager

object NotificationMigrationTestFixture {
    fun createMysql() = MySQLContainer<Nothing>(DockerImageName.parse("mysql:8.0.41"))

    fun withCleanSchema(
        mysql: MySQLContainer<*>,
        test: (Connection) -> Unit,
    ) {
        DriverManager.getConnection(mysql.jdbcUrl, mysql.username, mysql.password).use { connection ->
            connection.createStatement().use { statement ->
                val tables =
                    statement.executeQuery("SHOW TABLES").use { result ->
                        buildList { while (result.next()) add(result.getString(1)) }
                    }
                statement.execute("SET FOREIGN_KEY_CHECKS=0")
                try {
                    tables.forEach { table -> statement.execute("DROP TABLE `${table.replace("`", "``")}`") }
                } finally {
                    statement.execute("SET FOREIGN_KEY_CHECKS=1")
                }
            }
            test(connection)
        }
    }
}
