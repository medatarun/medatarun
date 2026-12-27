plugins {
    id("buildsrc.convention.kotlin-jvm")
    alias(libs.plugins.kotlinPluginSerialization)
}

dependencies {
    implementation(project(":libs:lang"))
    implementation(project(":libs:platform-storage-db"))
    implementation(kotlin("test-junit5"))
}
