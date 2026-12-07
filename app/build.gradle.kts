plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val debugStorePassword = providers.gradleProperty("prepisDebugStorePassword")
    .orElse(providers.environmentVariable("PREPIS_DEBUG_STORE_PASSWORD"))
val debugKeyPassword = providers.gradleProperty("prepisDebugKeyPassword")
    .orElse(providers.environmentVariable("PREPIS_DEBUG_KEY_PASSWORD"))

android {
    namespace = "cz.prepis.hovoru"
    compileSdk = 34

    defaultConfig {
        applicationId = "cz.prepis.hovoru"
        minSdk = 26
        targetSdk = 34
        versionCode = 2
        versionName = "1.0"
    }

    signingConfigs {
        create("persistentDebug") {
            storeFile = file("my-release-key.jks")
            storePassword = debugStorePassword.orNull
                ?: throw GradleException(
                    "Set prepisDebugStorePassword in Gradle properties or PREPIS_DEBUG_STORE_PASSWORD."
                )
            keyAlias = "prepis"
            keyPassword = debugKeyPassword.orNull
                ?: throw GradleException(
                    "Set prepisDebugKeyPassword in Gradle properties or PREPIS_DEBUG_KEY_PASSWORD."
                )
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("persistentDebug")
        }
        release {
            signingConfig = signingConfigs.getByName("persistentDebug")
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    buildFeatures { compose = true }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
}
