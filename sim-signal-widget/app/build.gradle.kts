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
        versionCode = 5
        versionName = "1.3"
    }

    // 署名鍵は GitHub Secrets から CI が一時ファイルに書き出す（リポジトリには置かない）。
    // 鍵が無い環境では通常のデバッグ鍵で署名される。
    val ksPath = System.getenv("SIGNING_KEYSTORE")
    val shared = if (ksPath != null && file(ksPath).exists()) {
        signingConfigs.create("shared") {
            storeFile = file(ksPath)
            storePassword = System.getenv("SIGNING_STORE_PASSWORD")
            keyAlias = System.getenv("SIGNING_KEY_ALIAS")
            keyPassword = System.getenv("SIGNING_KEY_PASSWORD")
        }
    } else null

    buildTypes {
        debug {
            if (shared != null) signingConfig = shared
        }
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
