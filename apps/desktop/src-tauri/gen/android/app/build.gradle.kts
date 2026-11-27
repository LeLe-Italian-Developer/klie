import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("rust")
}

val tauriProperties = Properties().apply {
    val propFile = file("tauri.properties")
    if (propFile.exists()) {
        propFile.inputStream().use { load(it) }
    }
}

android {
    compileSdk = 36
    namespace = "com.revtechcompany.klie"
    defaultConfig {
        manifestPlaceholders["usesCleartextTraffic"] = "false"
        applicationId = "com.revtechcompany.klie"
        minSdk = 24
        targetSdk = 36
        versionCode = 5
        versionName = "1.1.1"
        val targetAbi = System.getenv("TARGET_ABI") ?: (project.findProperty("targetAbi") as? String)
        if (!targetAbi.isNullOrEmpty()) {
            ndk.abiFilters.addAll(targetAbi.split(","))
        }
    }
    signingConfigs {
        create("release") {
            keyAlias = System.getenv("ANDROID_KEY_ALIAS") ?: "klie-key"
            keyPassword = System.getenv("ANDROID_KEY_PASSWORD") ?: ">D2%0d*0,l`p4N)~&X%]WF[>7O1jio\\=7>zv4e&XJCTD?J\$t\\)"
            storeFile = file(System.getenv("ANDROID_KEY_STORE") ?: "/Users/gabrielegiannino/Klie/klie-release.keystore")
            storePassword = System.getenv("ANDROID_KEY_STORE_PASSWORD") ?: ">D2%0d*0,l`p4N)~&X%]WF[>7O1jio\\=7>zv4e&XJCTD?J\$t\\)"
        }
    }
    buildTypes {
        getByName("debug") {
            manifestPlaceholders["usesCleartextTraffic"] = "true"
            isDebuggable = true
            isJniDebuggable = true
            isMinifyEnabled = false
            packaging {                jniLibs.keepDebugSymbols.add("*/arm64-v8a/*.so")
                jniLibs.keepDebugSymbols.add("*/armeabi-v7a/*.so")
                jniLibs.keepDebugSymbols.add("*/x86/*.so")
                jniLibs.keepDebugSymbols.add("*/x86_64/*.so")
            }
        }
        getByName("release") {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                *fileTree(".") { include("**/*.pro") }
                    .plus(getDefaultProguardFile("proguard-android-optimize.txt"))
                    .toList().toTypedArray()
            )
        }
    }
    packaging {
        jniLibs {
            val targetAbi = System.getenv("TARGET_ABI") ?: (project.findProperty("targetAbi") as? String)
            if (!targetAbi.isNullOrEmpty()) {
                val allowedAbis = targetAbi.split(",")
                val allAbis = listOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
                val excludedAbis = allAbis.filter { it !in allowedAbis }
                for (abi in excludedAbis) {
                    excludes.add("lib/$abi/*.so")
                }
            }
        }
    }
    kotlinOptions {
        jvmTarget = "1.8"
    }
    buildFeatures {
        buildConfig = true
    }
}

rust {
    rootDirRel = "../../../"
}

dependencies {
    implementation("androidx.webkit:webkit:1.14.0")
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("androidx.activity:activity-ktx:1.10.1")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.lifecycle:lifecycle-process:2.10.0")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.1.4")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.0")
}

apply(from = "tauri.build.gradle.kts")