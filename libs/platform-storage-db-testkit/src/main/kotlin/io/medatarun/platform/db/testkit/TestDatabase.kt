package io.medatarun.platform.db.testkit

/**
 * Database used by tests annotated with [EnableDatabaseTests].
 *
 * Each database has its own testkit module, so an application only depends on the database it uses.
 * [EnableDatabaseTestsExtension] finds the implementations with [java.util.ServiceLoader]: each module
 * declares its class in `META-INF/services`.
 */
interface TestDatabase {
    /**
     * Value of the property `medatarun.storage.datasource.jdbc.dbengine` that selects this database.
     */
    val dbEngine: String

    /**
     * Called once for the full JUnit test plan, before any other method.
     */
    fun start()

    /**
     * Gives an empty database and returns how to connect to it.
     */
    fun recreate(): TestDatabaseConnection

    /**
     * Called once, at the end of the JUnit test plan.
     */
    fun stop()
}

/**
 * [user] and [password] are null when the database has no authentication.
 */
data class TestDatabaseConnection(
    val jdbcUrl: String,
    val user: String?,
    val password: String?
)
