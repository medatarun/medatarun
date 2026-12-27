// The settings file is the entry point of every Gradle build.
// Its primary purpose is to define the subprojects.
// It is also used for some aspects of project-wide configuration, like managing plugins, dependencies, etc.
// https://docs.gradle.org/current/userguide/settings_file_basics.html

dependencyResolutionManagement {
    // Use Maven Central as the default repository (where Gradle will download dependencies) in all subprojects.
    @Suppress("UnstableApiUsage")
    repositories {
        mavenCentral()
    }
}

plugins {
    // Use Foojay-Toolchains plugin to automatically download JDKs required by subprojects.
    id("org.gradle.toolchains.foojay-resolver-convention") version "0.8.0"
}

// Include the `app` and `utils` subprojects in the build.
// If there are changes in only one of the projects, Gradle will rebuild only the one that has changed.
// Learn more about structuring projects with Gradle - https://docs.gradle.org/8.7/userguide/multi_project_builds.html
include(":app")
include(":ui")
include(":libs:platform-auth")
include(":libs:lang")
include(":extensions:models-core")
include(":libs:platform-actions")
include(":libs:platform-type-commons")
include(":libs:platform-type-system")
include(":libs:platform-kernel")
include(":libs:platform-security")
include(":libs:platform-storage-db")
include(":libs:platform-storage-db-testkit")
include(":libs:platform-storage-db-testkit-sqlite")
include(":libs:platform-storage-db-testkit-postgresql")
include(":libs:platform-storage-db-sqlite")
include(":libs:platform-storage-db-postgresql")
include(":libs:platform-storage-event-sourcing")
include(":libs:platform-storage-event-sourcing-testkit")
include(":libs:platform-telemetry")
include(":extensions:sysops-config-inspector")
include(":extensions:platform-actions-storage-db")
include(":extensions:models-storage-json")
include(":extensions:models-import-jdbc")
include(":extensions:models-import-frictionlessdata")
include(":extensions:tags-core")


rootProject.name = "medatarun-core"
