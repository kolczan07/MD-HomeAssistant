import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.android.kotlin.multiplatform.library")
}

// Układ źródeł jak w oryginale (commonMain/androidMain), budowany tylko dla Androida
kotlin {
    explicitApi()

    android {
        namespace = "io.music_assistant.sendspin"
        compileSdk = 37
        minSdk = 28
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
        withHostTestBuilder {
        }
    }

    sourceSets {
        commonMain.dependencies {
            api("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
            api("io.ktor:ktor-client-core:3.5.2")
            implementation("org.jetbrains.kotlinx:atomicfu:0.33.0")
            implementation("io.ktor:ktor-client-websockets:3.5.2")
            implementation("io.ktor:ktor-serialization-kotlinx-json:3.5.2")
            implementation("co.touchlab:kermit:2.1.0")
            implementation("dev.whyoleg.cryptography:cryptography-core:0.6.0")
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
            implementation("app.cash.turbine:turbine:1.2.1")
            implementation("io.ktor:ktor-client-mock:3.5.2")
        }
        androidMain.dependencies {
            implementation("dev.whyoleg.cryptography:cryptography-provider-jdk:0.6.0")
            // X25519, którego Android przed API 33 nie ma w JCA
            implementation("org.bouncycastle:bcprov-jdk18on:1.85.2")
            implementation("io.github.jaredmdobson:concentus:1.0.2")
        }
        getByName("androidHostTest").dependencies {
            implementation("junit:junit:4.13.2")
            implementation("org.robolectric:robolectric:4.16.1")
        }
    }
}
