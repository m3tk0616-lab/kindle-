plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.example.simsignalwidget"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.example.simsignalwidget"
        minSdk = 29          // Android 10 以上
        targetSdk = 35
        versionCode = 2
        versionName = "1.0.1"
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

// 外部ライブラリは使わない（Kotlin 標準ライブラリのみ）
