plugins {
    // Apply the shared build logic from a convention plugin.
    // The shared code is located in `buildSrc/src/main/kotlin/kotlin-jvm.gradle.kts`.
    id("buildsrc.convention.kotlin-jvm")
    // Apply Kotlin Serialization plugin from `gradle/libs.versions.toml`.
    alias(libs.plugins.kotlinPluginSerialization)
}

dependencies {
    // Apply the kotlinx bundle of dependencies from the version catalog (`gradle/libs.versions.toml`).
    implementation(libs.bundles.kotlinxEcosystem)
    implementation(libs.slf4j)
    implementation(project(":libs:lang"))
    implementation(project(":libs:platform-kernel"))
    implementation(project(":libs:platform-actions"))
    implementation(project(":libs:platform-security"))
    implementation(project(":libs:platform-type-commons"))
    implementation(project(":libs:platform-type-system"))
    implementation(project(":libs:platform-storage-db"))
    implementation(project(":libs:platform-storage-event-sourcing"))
    implementation(project(":extensions:tags-core"))
    testImplementation(kotlin("test"))
    testImplementation(project(":libs:platform-storage-db-sqlite"))
    testImplementation(project(":libs:platform-storage-db-postgresql"))
    testImplementation(project(":libs:platform-storage-db-testkit-sqlite"))
    testImplementation(project(":libs:platform-storage-db-testkit-postgresql"))
    testImplementation(project(":libs:platform-storage-event-sourcing-testkit"))
    testImplementation(libs.jimfs)
    testImplementation(libs.logback)
}
