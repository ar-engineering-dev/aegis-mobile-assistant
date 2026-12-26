package com.arengineering.aegis.core

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression (owner, 2026-12-27): "Application not installed" when
 * updating. Each CI runner generated a fresh default debug signing
 * key and versionCode was stuck at 1, so Android rejected the new
 * APK over the old one. Debug builds must keep using the committed
 * test-only keystore and a CI-derived, increasing versionCode;
 * release must never use that public key.
 */
class BuildSigningPolicyTest {
    private fun repoFile(relative: String): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val direct = File(dir, relative)
            if (direct.exists()) return direct
            val nested = File(dir, "aegis-mobile-assistant/$relative")
            if (nested.exists()) return nested
            dir = dir.parentFile
        }
        error("not found from ${File("").absolutePath}: $relative")
    }

    @Test fun debugSigningIsStableAndVersionCodeIncreases() {
        val gradle = repoFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("storeFile = file(\"debug.keystore\")"))
        assertTrue(gradle.contains("AEGIS_VERSION_CODE"))
        assertTrue(gradle.contains("GITHUB_RUN_NUMBER"))
        assertTrue(gradle.contains("versionCode = aegisVersionCode"))
        assertFalse(gradle.contains("versionCode = 1"))
        assertTrue(repoFile("app/debug.keystore").length() > 0)
    }

    @Test fun releaseNeverUsesCommittedDebugKey() {
        val gradle = repoFile("app/build.gradle.kts").readText()
        val release = gradle.substringAfter("release {").substringBefore("}")
        assertFalse(release.contains("signingConfig"))
        assertFalse(release.contains("debug"))
    }
}
