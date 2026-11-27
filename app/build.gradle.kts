plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "pl.mdinstal.mdha"
    compileSdk = 35

    defaultConfig {
        applicationId = "pl.mdinstal.mdha"
        minSdk = 26
        // Monitor DS-KH9510 działa na Androidzie 10
        targetSdk = 29
        val build = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionCode = build
        versionName = "0.2.$build"
        ndk {
            abiFilters += listOf("armeabi-v7a", "arm64-v8a")
        }
    }

    packaging {
        // Biblioteki natywne skompresowane w APK: mniejszy plik do wgrania na monitor
        jniLibs { useLegacyPackaging = true }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    lint {
        // Aplikacja nie idzie do Google Play, targetSdk 29 jest celowy
        disable += "ExpiredTargetSdkVersion"
    }
}

dependencies {
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.videolan.android:libvlc-all:3.6.0")
    testImplementation("junit:junit:4.13.2")
    // W testach na komputerze klasy org.json z Androida są puste
    testImplementation("org.json:json:20240303")
}
