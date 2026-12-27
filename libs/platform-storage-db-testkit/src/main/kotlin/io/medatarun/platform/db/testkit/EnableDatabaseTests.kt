package io.medatarun.platform.db.testkit

import org.junit.jupiter.api.extension.ExtendWith

/**
 * Gives a database to a test class.
 *
 * Behavior:
 * - starts one [TestDatabase] for the full JUnit test plan
 * - recreates an empty database before each test
 * - exposes JDBC properties through JVM system properties
 */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
@ExtendWith(EnableDatabaseTestsExtension::class)
annotation class EnableDatabaseTests(
    val mode: DatabaseRecreateMode = DatabaseRecreateMode.PER_TEST
)

enum class DatabaseRecreateMode {
    PER_TEST,
    ONCE_PER_CLASS
}
