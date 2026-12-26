plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    jacoco
}
// Stable update-over-install for test builds. Root cause of the
// 2026-12-27 "Application not installed" failure: every CI runner
// generated a fresh default debug key, so Android rejected the new
// APK as signed by a different key, and versionCode was stuck at 1.
// Debug builds therefore use the committed TEST-ONLY keystore below
// (public password, like the stock Android debug key) and a
// monotonically increasing versionCode. Never sign a Play/release
// build with it: release uses Play App Signing / a private key kept
// outside the repo. See README "Updating" and docs/google-play.md.
val aegisVersionCode: Int =
    (System.getenv("AEGIS_VERSION_CODE") ?: System.getenv("GITHUB_RUN_NUMBER"))
        ?.toIntOrNull()?.takeIf { it > 1 } ?: 2

android {
    namespace = "com.arengineering.aegis"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.arengineering.aegis"
        minSdk = 29
        targetSdk = 35
        versionCode = aegisVersionCode
        versionName = "0.1.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Vosk ships native libs per ABI; Pixel (arm64) + CI emulator
        // (x86_64) only, so the APK does not carry dead ABIs.
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }
    signingConfigs {
        getByName("debug") {
            // Committed on purpose, test builds only (see header).
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }
    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
            // JaCoCo coverage for unit + Robolectric tests (CI gate).
            enableUnitTestCoverage = true
        }
        // No signingConfig here on purpose: release/Play signing
        // must never fall back to the committed debug key.
        release { isMinifyEnabled = true; isShrinkResources = true }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    testOptions {
        unitTests {
            // Robolectric needs merged Android resources on the JVM.
            isIncludeAndroidResources = true
        }
    }
}
jacoco { toolVersion = "0.8.12" }
tasks.register<JacocoReport>("jacocoDebugReport") {
    dependsOn("testDebugUnitTest")
    reports {
        xml.required.set(true)
        html.required.set(true)
    }
    val debugTree = fileTree(layout.buildDirectory.dir("tmp/kotlin-classes/debug")) {
        exclude("**/R.class", "**/R$*.class", "**/BuildConfig.*", "**/Manifest*.*")
    }
    classDirectories.setFrom(debugTree)
    sourceDirectories.setFrom(files("src/main/java"))
    executionData.setFrom(fileTree(layout.buildDirectory) {
        include("outputs/unit_test_code_coverage/debugUnitTest/testDebugUnitTest.exec")
        include("jacoco/testDebugUnitTest.exec")
    })
}
dependencies {
    // Offline speech: Vosk (Apache-2.0) streaming STT ES/JA. Models
    // are downloaded on demand, never bundled. See NOTICE and
    // docs/offline-speech.md. Sherpa-ONNX KWS is a documented seam
    // until its AAR/Spanish-model licence blocker clears.
    implementation("com.alphacephei:vosk-android:0.3.75@aar")
    implementation("net.java.dev.jna:jna:5.18.1@aar")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
}
