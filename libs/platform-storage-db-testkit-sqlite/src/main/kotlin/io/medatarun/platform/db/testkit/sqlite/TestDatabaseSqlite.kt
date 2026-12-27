package io.medatarun.platform.db.testkit.sqlite

import io.medatarun.platform.db.sqlite.DbProviderSqlite
import io.medatarun.platform.db.testkit.TestDatabase
import io.medatarun.platform.db.testkit.TestDatabaseConnection

/**
 * Each call to [recreate] uses a new random database, so there is nothing to start, clean or stop.
 */
class TestDatabaseSqlite : TestDatabase {
    override val dbEngine: String = "sqlite"

    override fun start() {}

    override fun recreate(): TestDatabaseConnection {
        return TestDatabaseConnection(DbProviderSqlite.randomDbUrl(), null, null)
    }

    override fun stop() {}
}
