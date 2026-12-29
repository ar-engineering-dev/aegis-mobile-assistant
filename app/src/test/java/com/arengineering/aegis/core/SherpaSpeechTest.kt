package com.arengineering.aegis.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SherpaSpeechTest {
    private fun model(verified: Boolean, url: String? = "https://example.invalid/m.zip") =
        SherpaModel("m", SherpaCapability.KWS, "es-ES", "Apache-2.0", verified, url)

    @Test fun unverifiedOrPlainHttpModelsNeverUsable() {
        assertNull(SherpaConfig(listOf(model(false))).usable(SherpaCapability.KWS, "es-ES"))
        assertNull(SherpaConfig(listOf(model(true, "http://x.invalid/m")))
            .usable(SherpaCapability.KWS, "es-ES"))
        assertTrue(SherpaConfig(listOf(model(true))).ready(SherpaCapability.KWS, "es-es"))
        assertFalse(SherpaConfig(listOf(model(true)), sampleRateHz = 8_000)
            .ready(SherpaCapability.KWS, "es-ES"))
    }

    @Test fun fallbacksAndFakeVad() {
        assertEquals("vosk-transcripts", SherpaSpeech.fallbackFor(SherpaCapability.KWS))
        assertEquals("platform-tts", SherpaSpeech.fallbackFor(SherpaCapability.TTS))
        val vad = FakeSherpaVad()
        assertFalse(vad.isSpeech(FloatArray(1600)))
        assertTrue(vad.isSpeech(FloatArray(1600) { 0.5f }))
    }
}
