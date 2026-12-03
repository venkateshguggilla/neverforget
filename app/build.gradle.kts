plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.venky.reminder"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.venky.reminder"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    // Two apps from one codebase: NeverForget (no AI, no internet) and NeverForget AI, which
    // downloads an on-device model. Different app IDs, so both can be installed side by side.
    flavorDimensions += "edition"
    productFlavors {
        create("classic") {
            dimension = "edition"
        }
        create("ai") {
            dimension = "edition"
            applicationIdSuffix = ".ai"
            versionNameSuffix = "-ai"
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    // On-device model for voice requests the parser can't read (AI app only).
    "aiImplementation"(libs.litertlm.android)

    // Backup to the user's Google Drive (hidden app folder), and the daily automatic backup.
    implementation(libs.play.services.auth)
    implementation(libs.work.runtime)
    testImplementation(libs.junit)
    // Android's org.json is a stub in local unit tests; the real one reads backups there.
    testImplementation(libs.org.json)
}
