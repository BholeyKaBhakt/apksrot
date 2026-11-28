import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

/**
 * The version comes from the release tag, passed as APKSROT_VERSION (`v1.2.3` or `1.2.3`, with an
 * optional `-suffix` for pre-releases); local builds are `0.0.0-dev`. The version code packs
 * MAJOR.MINOR.PATCH as `MAJOR * 1_000_000 + MINOR * 1_000 + PATCH`, so later tags always
 * install over earlier ones.
 */
val appVersionName: String = System.getenv("APKSROT_VERSION")?.removePrefix("v")?.takeIf { it.isNotBlank() } ?: "0.0.0-dev"
val appVersionCode: Int = run {
    val (major, minor, patch) = Regex("""^(\d+)\.(\d+)\.(\d+)""").find(appVersionName)?.destructured
        ?: error("APKSROT_VERSION must start with MAJOR.MINOR.PATCH, got $appVersionName")
    require(minor.toInt() < 1_000 && patch.toInt() < 1_000) { "MINOR and PATCH must stay below 1000" }
    (major.toInt() * 1_000_000 + minor.toInt() * 1_000 + patch.toInt()).coerceAtLeast(1)
}

/**
 * Release signing: APKSROT_KEYSTORE* environment variables (CI secrets), else keystore.properties
 * (local builds). With neither, a release build is signed with the debug key, so a fresh clone
 * still builds without any secrets.
 */
data class ReleaseKey(val storeFile: String, val storePassword: String, val keyAlias: String, val keyPassword: String)

val releaseKey: ReleaseKey? = System.getenv("APKSROT_KEYSTORE")?.takeIf { it.isNotBlank() }?.let { store ->
    val password = System.getenv("APKSROT_KEYSTORE_PASSWORD").orEmpty()
    ReleaseKey(
        storeFile = store,
        storePassword = password,
        keyAlias = System.getenv("APKSROT_KEY_ALIAS") ?: "apksrot",
        keyPassword = System.getenv("APKSROT_KEY_PASSWORD") ?: password,
    )
} ?: rootProject.file("keystore.properties").takeIf { it.exists() }?.let { file ->
    val properties = Properties().apply { file.inputStream().use(::load) }
    ReleaseKey(
        storeFile = properties.getProperty("storeFile"),
        storePassword = properties.getProperty("storePassword"),
        keyAlias = properties.getProperty("keyAlias"),
        keyPassword = properties.getProperty("keyPassword"),
    )
}

android {
    namespace = "io.github.bholeykabhakt.apksrot"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "io.github.bholeykabhakt.apksrot"
        minSdk {
            version = release(29)
        }
        targetSdk {
            version = release(37)
        }
        versionCode = appVersionCode
        versionName = appVersionName
    }

    signingConfigs {
        if (releaseKey != null) {
            create("release") {
                storeFile = rootProject.file(releaseKey.storeFile)
                storePassword = releaseKey.storePassword
                keyAlias = releaseKey.keyAlias
                keyPassword = releaseKey.keyPassword
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    dependenciesInfo {
        // Keep the signing block free of Google's encrypted dependency report.
        includeInApk = false
        includeInBundle = false
    }
}

dependencies {
    implementation(libs.androidx.core)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.work)
    implementation(libs.androidx.datastore)
    implementation(libs.androidx.documentfile)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.coil.compose)
    implementation(libs.coil.network)
    implementation(libs.okhttp)
    implementation(libs.jsoup)
    implementation(libs.gplayapi)
    implementation(libs.protobuf.javalite)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.mockwebserver)
}
