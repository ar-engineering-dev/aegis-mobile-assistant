import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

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
        ?.toIntOrNull()?.takeIf { it > 103 } ?: 103

android {
    namespace = "com.arengineering.aegis"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.arengineering.aegis"
        minSdk = 29
        targetSdk = 35
        versionCode = aegisVersionCode
        versionName = "0.2.3"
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
            all {
                // Reuse a pre-downloaded android-all jar when present
                // (download once, never re-fetch per run).
                val depsDir = System.getenv("ROBOLECTRIC_DEPS_DIR")
                if (!depsDir.isNullOrBlank()) {
                    it.systemProperty("robolectric.offline", "true")
                    it.systemProperty("robolectric.dependency.dir", depsDir)
                }
                it.systemProperty("java.net.preferIPv4Stack", "true")
            }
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
// Sherpa-ONNX (Apache-2.0) publishes no Maven Central artifact; the
// official AAR ships via GitHub releases. Fetch it at build time with
// a pinned SHA-256 (never commit the 48 MB binary, never trust a
// floating "latest"). Cached under build/, so repeat builds are
// offline. ABI filters above prune it to arm64-v8a + x86_64.
// Keep version/hash in sync with core/SherpaKwsModel.kt (unit-tested
// format; CI fails here on any hash mismatch).
val sherpaAar = layout.buildDirectory.file("sherpa/sherpa-onnx-1.13.8.aar")
val fetchSherpaAar by tasks.registering {
    val target = sherpaAar.get().asFile
    outputs.file(target)
    doLast {
        val expected =
            "633c24321e06b1fe79feafa03ea16cbc0f8a286641e2da3559bac91bdb13bd96"
        fun sha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().buffered().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
        if (target.isFile && sha256(target) == expected) return@doLast
        target.parentFile.mkdirs()
        val tmp = File(target.parentFile, target.name + ".part")
        val url = URL(
            "https://github.com/k2-fsa/sherpa-onnx/releases/download/" +
                "v1.13.8/sherpa-onnx-1.13.8.aar",
        )
        val connection = url.openConnection() as HttpURLConnection
        connection.connectTimeout = 30_000
        connection.readTimeout = 120_000
        connection.instanceFollowRedirects = true
        try {
            check(connection.responseCode in 200..299) {
                "sherpa AAR download HTTP ${connection.responseCode}"
            }
            connection.inputStream.buffered().use { input ->
                tmp.outputStream().buffered().use { input.copyTo(it) }
            }
        } finally {
            connection.disconnect()
        }
        check(sha256(tmp) == expected) { "sherpa AAR SHA-256 mismatch" }
        check(tmp.renameTo(target)) { "could not move sherpa AAR into place" }
    }
}

dependencies {
    // Offline speech: Vosk (Apache-2.0) streaming STT ES/JA. Models
    // are downloaded on demand, never bundled. See NOTICE and
    // docs/offline-speech.md. Sherpa-ONNX KWS: real KeywordSpotter
    // adapter; Spanish weights are opt-in download only (licence
    // not cleanly verified), never bundled.
    implementation(files(sherpaAar).builtBy(fetchSherpaAar))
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
