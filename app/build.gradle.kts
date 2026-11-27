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
        versionName = "4.63"
        // Vosk and JNA ship native libraries for 4 processor types. Phones need only these two: this cuts the app by about half.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }
    // the Hindi speech model sits inside the app as a .zip: keep it uncompressed (it is already compressed)
    androidResources { noCompress += "zip" }
    // Your own signature: GitHub Actions passes the keystore details through environment variables (from GitHub Secrets).
    // If they are missing (for example a local build) it falls back to the debug key so the build still works.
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
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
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
    implementation("com.squareup.okhttp3:okhttp:4.12.0")          // live voice talk (WebSocket)
    implementation("com.android.billingclient:billing:7.1.1")      // Google Play subscriptions
    implementation("androidx.credentials:credentials:1.2.2")       // Google sign-in
    implementation("androidx.credentials:credentials-play-services-auth:1.2.2")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.0")
}

// The Hindi speech model (about 40 MB) is fetched at BUILD time (GitHub Actions has internet) and packed into the app,
// so the learner never has to download it. If the build machine is offline the app still builds and falls back to the in-app download.
val voskHi = layout.projectDirectory.file("src/main/assets/vosk-model-small-hi-0.22.zip").asFile
tasks.register("fetchVoskModel") {
    outputs.file(voskHi)
    doLast {
        if (voskHi.exists() && voskHi.length() > 30_000_000L) return@doLast
        try {
            voskHi.parentFile.mkdirs()
            val tmp = File(voskHi.path + ".part")
            URL("https://alphacephei.com/vosk/models/vosk-model-small-hi-0.22.zip").openStream().use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
            if (tmp.length() > 30_000_000L) tmp.renameTo(voskHi) else tmp.delete()
        } catch (e: Exception) { println("WARNING: could not fetch the Hindi speech model (" + e.message + "). The app will download it when first needed.") }
    }
}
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
tasks.matching { it.name == "preBuild" }.configureEach { dependsOn("fetchVoskModel", "fetchTitleFont") }
