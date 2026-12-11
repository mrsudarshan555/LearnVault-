
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "app.learnvault"
    compileSdk = 36
    defaultConfig {
        applicationId = "app.learnvault"
        minSdk = 24            // Android 7+ (your Oppo A21 on Android 9 works)
        targetSdk = 36
        // versionCode goes up by itself on every GitHub build (run number), so every new APK installs over the old one as an update.
        versionCode = 100 + (System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 0)
        versionName = "4.124"
        // v4.123: the processor types are now chosen below (splits + excludes), because abiFilters and splits cannot be used together.
    }
        // Your own signature: GitHub Actions passes the keystore details through environment variables (from GitHub Secrets).
    // Never fall back to the debug key for a release: a release must be signed with the real upload key.
    val ksPath = System.getenv("KEYSTORE_PATH")
    signingConfigs {
        if (ksPath != null && File(ksPath).exists()) {
            create("release") {
                storeFile = File(ksPath)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }
    val releaseSigning = signingConfigs.findByName("release")
    if (releaseSigning == null && gradle.startParameter.taskNames.any { it.contains("Release", ignoreCase = true) }) {
        throw IllegalStateException("Release build needs KEYSTORE_PATH, KEYSTORE_PASSWORD, KEY_ALIAS and KEY_PASSWORD.")
    }
    buildTypes {
        release {
            // v4.123: R8 shrinks the code (12 MB of dex) and unused resources. If a build ever breaks or the app misbehaves because of it,
            // build with  gradle assembleRelease -PnoShrink=true  (or set the GitHub variable) to switch it off at once.
            val shrink = (project.findProperty("noShrink") as String?) != "true" && System.getenv("LV_NO_SHRINK") != "1"
            isMinifyEnabled = shrink
            isShrinkResources = shrink
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = releaseSigning
        }
    }
    // These files are only editing sources and runtime copies live encrypted in
    // assets/secure. The filename filter keeps the originals out of the APK.
    androidResources {
        ignoreAssetsPatterns += listOf(
            "index.html",
            "community2.js",
            "logo.png",
            "logo.webp",
            "ai_assistant_icon.png",
            "ai_assistant_icon.webp"
        )
    }
    // v4.123 SIZE. Before: both processor types in one APK, native libraries stored uncompressed (35 MB of the 40 MB).
    //  - three APKs are built: universal (works on every phone, still has arm64 + armv7), arm64-v8a only (smaller) and armeabi-v7a only.
    //  - useLegacyPackaging: the .so files are compressed inside the APK (smaller download; Android unpacks them when installing).
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a")
            isUniversalApk = true
        }
    }
    packaging {
        jniLibs {
            useLegacyPackaging = true
            // Vosk ships x86 / x86_64 copies for emulators only. No real phone needs them.
            excludes += setOf("lib/x86/**", "lib/x86_64/**")
        }
        resources {
            excludes += setOf(
                "assets/index.html",
                "assets/community2.js",
                "assets/logo.png",
                "assets/logo.webp",
                "assets/ai_assistant_icon.png",
                "assets/ai_assistant_icon.webp"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    // v4.124 native port, step 1: Jetpack Compose (the compiler extension 1.5.14 is the one made for Kotlin 1.9.24).
    buildFeatures { compose = true }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }
}
dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.webkit:webkit:1.11.0")                 // still used by the old HTML app until the last port step
    // v4.124 native UI (Jetpack Compose). Material3 is deliberately NOT added: every look is custom (LvColors / LvType).
    implementation(platform("androidx.compose:compose-bom:2024.09.03"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.navigation:navigation-compose:2.8.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")   // Repo / StateFlow
    // v4.124 JVM unit tests (gradle testDebugUnitTest): SRS, streak, tags and state logic against golden files made by the old JavaScript.
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20231013")   // real org.json: the Android one is only a stub in plain JVM tests
    implementation("com.alphacephei:vosk-android:0.3.47")      // on-device speech to text (Hindi / Indian English)
    implementation("net.java.dev.jna:jna:5.13.0@aar")           // needed by Vosk
    implementation("com.google.mediapipe:tasks-genai:0.10.24")     // on-phone note writing (optional, "On my phone")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")          // live voice talk (WebSocket)
    implementation("com.android.billingclient:billing:7.1.1")      // Google Play subscriptions
    implementation("androidx.credentials:credentials:1.2.2")       // Google sign-in
    implementation("androidx.credentials:credentials-play-services-auth:1.2.2")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.0")
}

// The speech model is NOT packed into the app any more (that was 40 MB of the APK): the learner's language model downloads on demand (see Models in Transcriber.kt).
// v4.115: no unused title font in assets. PDF headings use the two Noto Serif files that are actually embedded by Exporter.kt.
