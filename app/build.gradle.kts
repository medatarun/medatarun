plugins {
    // Apply the shared build logic from a convention plugin.
    // The shared code is located in `buildSrc/src/main/kotlin/kotlin-jvm.gradle.kts`.
    id("buildsrc.convention.kotlin-jvm")

    // Apply the Application plugin to add support for building an executable JVM application.
    application

    // Apply Kotlin Serialization plugin from `gradle/libs.versions.toml`.
    alias(libs.plugins.kotlinPluginSerialization)
}

dependencies {
    // Project "app" depends on project "utils". (Project paths are separated with ":", so ":utils" refers to the top-level "utils" project.)
    implementation(project(":extensions:models-core"))
    implementation(project(":extensions:models-import-frictionlessdata"))
    implementation(project(":extensions:models-import-jdbc"))
    implementation(project(":extensions:models-storage-json"))
    implementation(project(":extensions:platform-actions-storage-db"))
    implementation(project(":extensions:sysops-config-inspector"))
    implementation(project(":extensions:tags-core"))
    implementation(project(":libs:lang"))
    implementation(project(":libs:platform-actions"))
    implementation(project(":libs:platform-auth"))
    implementation(project(":libs:platform-kernel"))
    implementation(project(":libs:platform-security"))
    implementation(project(":libs:platform-storage-db"))
    implementation(project(":libs:platform-storage-db-sqlite"))
    implementation(project(":libs:platform-storage-db-postgresql"))
    implementation(project(":libs:platform-telemetry"))
    implementation(project(":libs:platform-type-commons"))
    implementation(project(":libs:platform-type-system"))
    implementation(libs.kotlinReflect)
    implementation(libs.bundles.kotlinxEcosystem)
    implementation(libs.kotlinxCoroutinesSlf4j)
    implementation(libs.ktorServerAuth)
    implementation(libs.ktorServerAuthJwt)
    implementation(libs.ktorServerCallId)
    implementation(libs.ktorServerCore)
    implementation(libs.ktorServerCors)
    implementation(libs.ktorServerNetty)
    implementation(libs.ktorServerContentNegotiation)
    implementation(libs.ktorSerializationKotlinxJson)
    implementation(libs.ktorServerSse)
    implementation(libs.ktorClientCore)
    implementation(libs.ktorClientCio)
    implementation(libs.ktorClientContentNegotiation)
    implementation(libs.mcpKotlinServer)
    implementation(libs.openTelemetryKtor)
    implementation(libs.openTelemetrySemconv)
    implementation(libs.bundles.slf4jImpl)
    implementation(libs.kotlinxHtml)
    implementation(libs.bundles.commonmark)
    implementation(libs.ktorServerStatusPages)
    implementation(libs.microprofileConfigApi)
    implementation(libs.smallryeConfig)
    testImplementation(kotlin("test"))
    testImplementation(project(":libs:platform-storage-db-testkit-sqlite"))
    testImplementation(project(":libs:platform-storage-db-testkit-postgresql"))
    testImplementation(libs.jimfs)
}

application {
    // Define the Fully Qualified Name for the application main class
    // (Note that Kotlin compiles `App.kt` to a class with FQN `com.example.app.AppKt`.)
    mainClass = "io.medatarun.AppKt"
}

distributions {
    main {
        distributionBaseName = "medatarun"
    }
}

// Since Gradle 9, archives ignore file permissions: the "medatarun" script would not be executable.
tasks.withType<AbstractArchiveTask>().configureEach {
    useFileSystemPermissions()
}


val copyWebBuild by tasks.registering(Copy::class) {
    dependsOn(":ui:viteBuild")
    from(project(":ui").layout.projectDirectory.dir("dist"))
    into(layout.buildDirectory.dir("resources/main/static"))
}

tasks.named("processResources") {
    dependsOn(copyWebBuild)
}
