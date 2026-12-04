plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.example.depthclock"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.example.depthclock"
        minSdk = 28
        targetSdk = 34
        versionCode = 7
        versionName = "0.6-auto-layout"
    }
    signingConfigs {
        getByName("debug") {
            // Fixed key: future updates install over the old app
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation("com.google.android.gms:play-services-mlkit-subject-segmentation:16.0.0-beta1")
    implementation("com.google.android.gms:play-services-mlkit-face-detection:17.1.0")
    implementation("androidx.palette:palette:1.1.0")
}
