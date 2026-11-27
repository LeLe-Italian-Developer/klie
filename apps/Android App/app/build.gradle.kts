plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "com.revtechcompany.klie"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.revtechcompany.klie"
        minSdk = 26
        targetSdk = 36
        // Must stay above the Play/internal v3 build or Android blocks the
        // update as a downgrade (separate failure from the signature one).
        versionCode = 4
        versionName = "1.1.4"
        // ARM64-only: both on-device engines gate on arm64-v8a in code
        // (LiteRT + llama.cpp ship no 32-bit/x86 story here), so don't
        // ship dead ABIs — the x86_64 LiteRT .so alone costs ~26 MB.
        ndk {
            abiFilters += "arm64-v8a"
        }
    }

    signingConfigs {
        create("release") {
            // Same release key + env convention as apps/desktop (Tauri gen
            // build): ANDROID_KEY_STORE[_PASSWORD], ANDROID_KEY_ALIAS,
            // ANDROID_KEY_PASSWORD. A release-signed APK updates the
            // installed app in place; a debug-signed one conflicts with it.
            keyAlias = System.getenv("ANDROID_KEY_ALIAS") ?: "klie-key"
            keyPassword = System.getenv("ANDROID_KEY_PASSWORD") ?: ">D2%0d*0,l`p4N)~&X%]WF[>7O1jio\\=7>zv4e&XJCTD?J\$t\\)"
            storeFile = file(System.getenv("ANDROID_KEY_STORE") ?: "/Users/gabrielegiannino/Klie/klie-release.keystore")
            storePassword = System.getenv("ANDROID_KEY_STORE_PASSWORD") ?: ">D2%0d*0,l`p4N)~&X%]WF[>7O1jio\\=7>zv4e&XJCTD?J\$t\\)"
        }
    }

    buildTypes {
        debug {
            // Dev builds install as com.revtechcompany.klie.debug alongside
            // the release app instead of conflicting with its signature.
            applicationIdSuffix = ".debug"
        }
        release {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }
    buildFeatures {
        compose = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("androidx.security:security-crypto:1.1.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
    implementation("io.coil-kt:coil-compose:2.6.0")
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.17.0")
    testImplementation("junit:junit:4.13.2")
}
