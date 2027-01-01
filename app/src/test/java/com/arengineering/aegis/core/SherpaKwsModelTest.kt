package com.arengineering.aegis.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SherpaKwsModelTest {

    @Test fun pinnedEngineAndModelCatalog() {
        assertTrue(SherpaKwsModel.ENGINE_AAR_URL.startsWith("https://github.com/k2-fsa/"))
        assertTrue(SherpaKwsModel.ENGINE_AAR_URL.contains(SherpaKwsModel.ENGINE_VERSION))
        assertTrue(SherpaKwsModel.ENGINE_AAR_SHA256.matches(Regex("[0-9a-f]{64}")))
        assertEquals(4, SherpaKwsModel.FILES.size)
        for (file in SherpaKwsModel.FILES) {
            assertTrue(file.url.contains(SherpaKwsModel.MODEL_REVISION))
            assertTrue(file.sizeBytes > 0)
            if (file.sha256.isNotEmpty()) {
                assertTrue(file.sha256.matches(Regex("[0-9a-f]{64}")))
            }
        }
        // int8 model stays a small on-demand download, never bundled.
        assertTrue(SherpaKwsModel.totalBytes in 4_000_000..6_000_000)
    }

    @Test fun spanishWeightsLicenceNotCleanlyVerified() {
        // Regression guard: do not flip this without a clean primary
        // licence source. False => opt-in download only, no bundling,
        // no auto-download, Vosk transcript wake gate stays default.
        assertFalse(SherpaKwsModel.licenceVerified)
        assertTrue(SherpaKwsModel.LICENCE_NOTE.contains("opt-in"))
        assertTrue(SherpaKws.BLOCKER.contains("opt-in"))
    }

    @Test fun keywordsFileUsesOnlyKnownTokenPieces() {
        val lines = SherpaKwsModel.KEYWORDS_FILE_CONTENT.trim().lines()
        assertTrue(lines.size >= 4)
        for (line in lines) {
            val parts = line.split(" ")
            val tag = parts.last()
            assertTrue("tag must map to aegis: $line", tag.endsWith("aegis"))
            assertTrue("threshold pinned: $line", parts.contains("#0.20"))
            val pieces = parts.takeWhile { !it.startsWith(":") }
            assertTrue(pieces.isNotEmpty())
            for (piece in pieces) {
                assertTrue(
                    "piece not in model token table: $piece",
                    piece in SherpaKwsModel.KEYWORD_TOKEN_PIECES,
                )
            }
        }
        // Plain phrases are documentation, never a keywords.txt.
        assertFalse(WakeKeywords.phrasesFileContent().contains("@aegis"))
    }
}
