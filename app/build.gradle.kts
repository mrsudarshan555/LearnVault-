import java.net.URL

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
        versionName = "4.108"
        // Vosk and JNA ship native libraries for 4 processor types. Phones need only these two: this cuts the app by about half.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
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
            isMinifyEnabled = false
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
    packaging {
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
}
dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.webkit:webkit:1.11.0")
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
// The PDF title font (Instrument Serif, the same one the page uses for titles) is fetched at BUILD time too.
// If it cannot be fetched the PDF title simply uses the phone's serif font.
val titleFont = layout.projectDirectory.file("src/main/assets/fonts/InstrumentSerif-Regular.ttf").asFile
tasks.register("fetchTitleFont") {
    outputs.file(titleFont)
    doLast {
        if (titleFont.exists() && titleFont.length() > 20_000L) return@doLast
        try {
            titleFont.parentFile.mkdirs()
            val tmp = File(titleFont.path + ".part")
            URL("https://github.com/google/fonts/raw/main/ofl/instrumentserif/InstrumentSerif-Regular.ttf").openStream().use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
            if (tmp.length() > 20_000L) tmp.renameTo(titleFont) else tmp.delete()
        } catch (e: Exception) { println("WARNING: could not fetch the title font (" + e.message + "). PDF titles will use the phone's serif font.") }
    }
}
tasks.matching { it.name == "preBuild" }.configureEach { dependsOn("fetchTitleFont") }
