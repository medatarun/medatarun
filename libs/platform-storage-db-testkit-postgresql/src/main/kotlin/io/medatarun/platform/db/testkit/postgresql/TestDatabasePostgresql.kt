package io.medatarun.platform.db.testkit.postgresql

import io.medatarun.platform.db.testkit.TestDatabase
import io.medatarun.platform.db.testkit.TestDatabaseConnection
import org.testcontainers.postgresql.PostgreSQLContainer
import org.testcontainers.utility.DockerImageName
import java.sql.DriverManager

/**
 * Starts one PostgreSQL container and recreates a dedicated schema at each call to [recreate].
 */
class TestDatabasePostgresql : TestDatabase {
    // Lazy because the extension creates every TestDatabase of the classpath to find the one it needs.
    private val container = lazy { PostgreSQLContainer(DockerImageName.parse(POSTGRES_IMAGE)) }

    override val dbEngine: String = "postgresql"

    override fun start() {
        container.value.start()
    }

    override fun recreate(): TestDatabaseConnection {
        val postgresql = container.value
        val sql =
            "DROP SCHEMA IF EXISTS $SCHEMA_NAME CASCADE; CREATE SCHEMA $SCHEMA_NAME AUTHORIZATION ${postgresql.username};"
        DriverManager.getConnection(postgresql.jdbcUrl, postgresql.username, postgresql.password).use { connection ->
            connection.createStatement().use { statement ->
                statement.execute(sql)
            }
        }
        return TestDatabaseConnection(
            withQueryParameter(postgresql.jdbcUrl, CURRENT_SCHEMA_PARAM, SCHEMA_NAME),
            postgresql.username,
            postgresql.password
        )
    }

    override fun stop() {
        container.value.stop()
    }

    private fun withQueryParameter(url: String, parameter: String, value: String): String {
        val separator = if (url.contains("?")) "&" else "?"
        return "$url$separator$parameter=$value"
    }

    companion object {
        private const val POSTGRES_IMAGE = "postgres:17-alpine"
        private const val SCHEMA_NAME = "medatarun_test"
        private const val CURRENT_SCHEMA_PARAM = "currentSchema"
    }
}
