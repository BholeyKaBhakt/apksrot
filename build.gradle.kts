buildscript {
    dependencies {
        // AGP 9 compiles Kotlin itself but takes the Kotlin Gradle plugin from the classpath,
        // so pin it to the version the Compose and serialization compiler plugins expect.
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:${libs.versions.kotlin.get()}")
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}
