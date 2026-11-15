plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "app.learnvault"
    compileSdk = 34
    defaultConfig {
        applicationId = "app.learnvault"
        minSdk = 24            // Android 7+ (your Oppo A21 on Android 9 works)
        targetSdk = 34
        versionCode = 10
        versionName = "8.2-p7-rating"
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug") // personal testing only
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
}
