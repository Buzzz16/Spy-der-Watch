import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

// Load 4-level version (MAJOR.MINOR.PATCH.HOTFIX) from android-app/version.properties
val versionProps = Properties().apply {
    val propsFile = rootProject.file("version.properties")
    if (propsFile.exists()) {
        propsFile.inputStream().use { load(it) }
    }
}
val vMajor = versionProps.getProperty("VERSION_MAJOR", "1").trim().toInt()
val vMinor = versionProps.getProperty("VERSION_MINOR", "0").trim().toInt()
val vPatch = versionProps.getProperty("VERSION_PATCH", "0").trim().toInt()
val vHotfix = versionProps.getProperty("VERSION_HOTFIX", "0").trim().toInt()

val computedVersionName = (project.findProperty("appVersionName") as? String)?.takeIf { it.isNotBlank() }
    ?: "$vMajor.$vMinor.$vPatch.$vHotfix"
val computedVersionCode = (project.findProperty("appVersionCode") as? String)?.toIntOrNull()
    ?: (vMajor * 1_000_000 + vMinor * 10_000 + vPatch * 100 + vHotfix)

android {
    namespace = "com.spyderwatch.bandung"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.spyderwatch.bandung"
        minSdk = 26
        targetSdk = 35
        versionCode = computedVersionCode
        versionName = computedVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Target modern 64-bit Android phones (arm64-v8a) for a much slimmer APK (~38 MB)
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
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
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
        buildConfig = true
    }

    androidResources {
        // Keep ONNX / TFLite models uncompressed for fast memory-mapped loading
        noCompress += listOf("onnx", "ort", "tflite")
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    // Media3 ExoPlayer HLS + Custom OkHttp
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.datasource.okhttp)
    implementation(libs.media3.ui)
    implementation(libs.okhttp)

    // On-Device Edge AI
    implementation(libs.onnxruntime.android)

    // OpenStreetMap
    implementation(libs.osmdroid.android)

    // Room SQLite (Favorites & Security Audit Chain)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    // Security & Biometrics
    implementation(libs.androidx.biometric)

    // Unit Tests
    testImplementation(libs.junit)

    debugImplementation(libs.androidx.ui.tooling)
}
