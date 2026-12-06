plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.google.services)
}

android {
    namespace = "com.rietakamine.ballpensaexam"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.rietakamine.ballpensaexam"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.2"

        // Biggest single saving: OpenCV's native library is shipped once per ABI.
        // Nearly every phone from the last several years is arm64-v8a.
        ndk { abiFilters += listOf("arm64-v8a") }
    }

    buildTypes {
        release {
            isMinifyEnabled = true        // R8: removes unused code, shortens names
            isShrinkResources = true      // removes unused resources
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            // Personal sideloading only: signs the release build with the debug key so it installs.
            // For a proper key, see section 4.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    buildFeatures { compose = true }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/LICENSE.md", "META-INF/LICENSE", "META-INF/NOTICE.md",
                "META-INF/NOTICE", "META-INF/DEPENDENCIES", "META-INF/*.kotlin_module",
                "META-INF/*.version", "/kotlin/**", "DebugProbesKt.bin",
            )
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(platform(libs.firebase.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    debugImplementation(libs.androidx.compose.ui.tooling)

    // CameraX
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)

    // Room
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // Settings (SMTP host/user/app password)
    implementation(libs.androidx.datastore)

    // OMR
    implementation(libs.opencv)

    // CSV + email
    implementation(libs.kotlin.csv)
    implementation(libs.android.mail)
    implementation(libs.android.activation)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.coil.compose)
    implementation(libs.firebase.analytics)

    // Optional account: login, Google Sheets (students), Firestore (subjects and exams)
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play)
    implementation(libs.google.id)
    implementation(libs.play.services.auth)
    implementation(libs.kotlinx.coroutines.play.services)
    testImplementation(libs.junit)
}