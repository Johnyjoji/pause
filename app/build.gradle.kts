plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.pause.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.pause.app"
        minSdk = 26
        targetSdk = 34
        versionCode = 10
        versionName = "1.7.1"
    }

    // A fixed (non-secret) debug key, so every build you download installs over the previous one
    // instead of failing with "App not installed". Only used for these sideloaded debug builds.
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    // The built-in calm loop is read straight from the APK, so keep it uncompressed.
    androidResources {
        noCompress += "wav"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

// No third-party dependencies on purpose: smaller APK, nothing extra running.
