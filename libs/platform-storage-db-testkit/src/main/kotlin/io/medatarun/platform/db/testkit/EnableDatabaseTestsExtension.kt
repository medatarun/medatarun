package io.medatarun.platform.db.testkit

import io.medatarun.lang.exceptions.MedatarunTechnicalException
import io.medatarun.platform.db.PlatformStorageDbConfigProperty
import org.junit.jupiter.api.extension.BeforeAllCallback
import org.junit.jupiter.api.extension.BeforeEachCallback
import org.junit.jupiter.api.extension.ExtensionContext
import java.util.ServiceLoader

/**
 * Manages test database lifecycle for the full JUnit test plan.
 *
 * The extension is the single source of truth for database test properties:
 * - selects the [TestDatabase] from config/environment, sqlite when nothing is configured
 * - writes the effective JDBC properties into JVM system properties
 * - recreates state before each test
 */
class EnableDatabaseTestsExtension : BeforeAllCallback, BeforeEachCallback {
    override fun beforeAll(context: ExtensionContext) {
        getOrCreateResource(context)
    }

    override fun beforeEach(context: ExtensionContext) {
        val annotation = context.requiredTestClass.getAnnotation(EnableDatabaseTests::class.java)
        val mode = annotation?.mode ?: DatabaseRecreateMode.PER_TEST
        if (mode == DatabaseRecreateMode.ONCE_PER_CLASS) {
            return
        }
        val resource = getOrCreateResource(context)
        resource.recreateDatabase()
    }

    private fun getOrCreateResource(context: ExtensionContext): DatabaseLifecycleResource {
        val store = context.root.getStore(STORE_NAMESPACE)
        val existingResource = store.get(STORE_KEY, DatabaseLifecycleResource::class.java)
        if (existingResource != null) {
            return existingResource
        }
        val createdResource = DatabaseLifecycleResource(findTestDatabase())
        store.put(STORE_KEY, createdResource)
        return createdResource
    }

    private class DatabaseLifecycleResource(
        private val database: TestDatabase
    ) : ExtensionContext.Store.CloseableResource {
        private val originalLifecycleMarker: String? = System.getProperty(TESTKIT_LIFECYCLE_MARKER_KEY)
        private val originalDbEngine: String? = System.getProperty(PlatformStorageDbConfigProperty.DbEngine.key)
        private val originalJdbcUrl: String? = System.getProperty(PlatformStorageDbConfigProperty.JdbcUrl.key)
        private val originalUser: String? = System.getProperty(JDBC_USER_KEY)
        private val originalPassword: String? = System.getProperty(JDBC_PASSWORD_KEY)

        init {
            database.start()
            System.setProperty(TESTKIT_LIFECYCLE_MARKER_KEY, TESTKIT_LIFECYCLE_MARKER_ACTIVE_VALUE)
            System.setProperty(PlatformStorageDbConfigProperty.DbEngine.key, database.dbEngine)
            recreateDatabase()
        }

        fun recreateDatabase() {
            val connection = database.recreate()
            System.setProperty(PlatformStorageDbConfigProperty.JdbcUrl.key, connection.jdbcUrl)
            setOrClearSystemProperty(JDBC_USER_KEY, connection.user)
            setOrClearSystemProperty(JDBC_PASSWORD_KEY, connection.password)
        }

        override fun close() {
            setOrClearSystemProperty(TESTKIT_LIFECYCLE_MARKER_KEY, originalLifecycleMarker)
            setOrClearSystemProperty(PlatformStorageDbConfigProperty.DbEngine.key, originalDbEngine)
            setOrClearSystemProperty(PlatformStorageDbConfigProperty.JdbcUrl.key, originalJdbcUrl)
            setOrClearSystemProperty(JDBC_USER_KEY, originalUser)
            setOrClearSystemProperty(JDBC_PASSWORD_KEY, originalPassword)
            database.stop()
        }

        private fun setOrClearSystemProperty(key: String, value: String?) {
            if (value == null) {
                System.clearProperty(key)
            } else {
                System.setProperty(key, value)
            }
        }
    }

    companion object {
        private val STORE_NAMESPACE =
            ExtensionContext.Namespace.create(EnableDatabaseTestsExtension::class.java)
        private const val STORE_KEY = "test-database-resource"
        private const val DB_ENGINE_DEFAULT = "sqlite"
        private const val TESTKIT_LIFECYCLE_MARKER_ACTIVE_VALUE = "active"
        const val TESTKIT_LIFECYCLE_MARKER_KEY = "medatarun.testkit.database.lifecycle"
        private val JDBC_PROPERTIES_PREFIX = PlatformStorageDbConfigProperty.JdbcPropertiesEntry.prefixKey()
        private val JDBC_USER_KEY = "${JDBC_PROPERTIES_PREFIX}user"
        private val JDBC_PASSWORD_KEY = "${JDBC_PROPERTIES_PREFIX}password"

        private fun findTestDatabase(): TestDatabase {
            val dbEngine = getConfigProperty(PlatformStorageDbConfigProperty.DbEngine.key) ?: DB_ENGINE_DEFAULT
            return ServiceLoader.load(TestDatabase::class.java)
                .firstOrNull { it.dbEngine.equals(dbEngine, ignoreCase = true) }
                ?: throw TestDatabaseNotFoundException(dbEngine)
        }

        private fun getConfigProperty(key: String): String? {
            val systemPropertyValue = System.getProperty(key)
            if (systemPropertyValue != null) {
                return systemPropertyValue
            }
            val envKey = key.replace(".", "_").uppercase()
            return System.getenv(envKey)
        }
    }
}

class TestDatabaseNotFoundException(dbEngine: String) :
    MedatarunTechnicalException(
        "No test database found for '$dbEngine'. Add the module 'platform-storage-db-testkit-$dbEngine' to the test dependencies, or change the property '${PlatformStorageDbConfigProperty.DbEngine.key}'."
    )
