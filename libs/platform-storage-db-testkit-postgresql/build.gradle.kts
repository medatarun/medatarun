plugins {
    id("buildsrc.convention.kotlin-jvm")
}

dependencies {
    // Tests use @EnableDatabaseTests and TestDbConfig from the common testkit.
    api(project(":libs:platform-storage-db-testkit"))
    implementation(project(":libs:platform-storage-db-postgresql"))
    implementation(libs.testcontainers)
    implementation(libs.testcontainersPostgresql)
}
