plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.padros.miragelens"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.padros.miragelens"
        minSdk = 29
        targetSdk = 35
        versionCode = 18
        versionName = "1.2.0-s25"

        // Samsung Galaxy S25 (Snapdragon 8 Elite): pure arm64-v8a
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Sign release APK with debug key by default for direct sideloading on S25
            signingConfig = signingConfigs.getByName("debug")
        }
        debug {
            applicationIdSuffix = ".debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }

    // Android 15 / S25 16KB page-size compatible native library packaging
    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
    }

    // Keep mirage.cact uncompressed in APK assets for fast copy/mmap
    androidResources {
        noCompress += listOf("cact")
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    // GPU frosted-glass camera HUD (Chris Banes Haze) + headless sheets
    implementation("dev.chrisbanes.haze:haze:1.5.4")
    implementation("com.composables:core:1.20.0")

    // CameraX 1.4 (S25 Camera2 / 120Hz preview + YUV_420_888 analysis)
    val cameraXVersion = "1.4.1"
    implementation("androidx.camera:camera-core:$cameraXVersion")
    implementation("androidx.camera:camera-camera2:$cameraXVersion")
    implementation("androidx.camera:camera-lifecycle:$cameraXVersion")
    implementation("androidx.camera:camera-view:$cameraXVersion")

    // EXIF orientation for gallery photos
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
}
