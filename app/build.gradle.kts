plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Wersja z -P (GitHub Actions) lub domyślna (lokalnie)
val propVersionName = (project.findProperty("versionName") as String?) ?: "0.5"
val propVersionCode = (project.findProperty("versionCode") as String?)?.toIntOrNull() ?: 1

// Klucz podpisu: w CI ścieżka z KEYSTORE_FILE, lokalnie release.jks w katalogu projektu
val ksFile = file(System.getenv("KEYSTORE_FILE") ?: "$rootDir/release.jks")

android {
    namespace = "pl.mdinstal.mdha"
    compileSdk = 35

    defaultConfig {
        applicationId = "pl.mdinstal.mdha"
        minSdk = 28
        // Monitor DS-KH9510 działa na Androidzie 10
        targetSdk = 29
        versionCode = propVersionCode
        versionName = propVersionName
        ndk {
            abiFilters += listOf("armeabi-v7a", "arm64-v8a")
        }
    }

    packaging {
        // Biblioteki natywne skompresowane w APK: mniejszy plik do wgrania na monitor
        jniLibs { useLegacyPackaging = true }
        resources { excludes += "META-INF/versions/9/OSGI-INF/MANIFEST.MF" }
    }

    signingConfigs {
        create("release") {
            storeFile = ksFile
            storePassword = System.getenv("KEYSTORE_PASSWORD") ?: ""
            keyAlias = System.getenv("KEY_ALIAS") ?: "mdinstal"
            keyPassword = System.getenv("KEY_PASSWORD") ?: ""
        }
    }

    buildTypes {
        // Ten sam podpis w obu wariantach, więc debug i wydanie aktualizują się nawzajem
        debug {
            if (ksFile.exists()) signingConfig = signingConfigs.getByName("release")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        // Aplikacja nie idzie do Google Play, targetSdk 29 jest celowy
        disable += "ExpiredTargetSdkVersion"
    }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    // Głośnik Sendspin od twórców Music Assistant (Apache 2.0)
    implementation("io.github.music-assistant:sendspin-kmp:0.2.0")
    implementation("io.ktor:ktor-client-okhttp:3.5.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    // FileProvider: przekazanie pobranego APK instalatorowi
    implementation("androidx.core:core:1.13.1")
    implementation("org.videolan.android:libvlc-all:3.6.0")
    testImplementation("junit:junit:4.13.2")
    // W testach na komputerze klasy org.json z Androida są puste
    testImplementation("org.json:json:20240303")
}
