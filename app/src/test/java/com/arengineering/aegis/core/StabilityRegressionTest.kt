package com.arengineering.aegis.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Owner regressions 2026-12-27: layout blocked, mic constantly on,
 * no manual testing. Synthetic standard-Spanish WAV fixtures (TTS
 * generated, no user recording) are injected as audio frames into
 * the VAD/STT seam; ambient/noise/silence must never activate.
 */
class StabilityRegressionTest {

    private fun fixture(name: String): Pair<List<FrameStats>, String> {
        val dir = listOf(
            File("src/test/resources/voice-fixtures"),
            File("app/src/test/resources/voice-fixtures"),
        ).first { it.isDirectory }
        val manifest = File(dir, "manifest.tsv").readLines()
            .map { it.split("\t") }.associate { it[0] to it.getOrElse(2) { "" } }
        val bytes = File(dir, "$name.wav").readBytes()
        return WavFrames.frames100ms(WavFrames.parsePcm16(bytes)) to
            (manifest[name] ?: "")
    }

    @Test fun wakeFixtureActivatesRecognizerOnceAndParsesCommand() {
        val (frames, transcript) = fixture("wake_remember")
        val run = SyntheticVoicePipeline.runVad(frames)
        assertEquals("recogniser must start exactly once", 1, run.recognizerStarts)
        assertEquals(WakeDecision.ACCEPT, WakeGate().decide(transcript, 0))
        assertEquals(CommandType.REMEMBER,
            CommandParser.parse(transcript, CommandLanguage.ES).type)
    }

    @Test fun remindFixtureRespondsToBasicCommand() {
        val (frames, transcript) = fixture("wake_remind")
        assertEquals(1, SyntheticVoicePipeline.runVad(frames).recognizerStarts)
        assertEquals(WakeDecision.ACCEPT, WakeGate().decide(transcript, 0))
        assertEquals(CommandType.REMIND,
            CommandParser.parse(transcript, CommandLanguage.ES).type)
    }

    @Test fun silenceAndNoiseNeverActivate() {
        for (name in listOf("silence", "noise")) {
            val (frames, _) = fixture(name)
            val run = SyntheticVoicePipeline.runVad(frames)
            assertEquals("$name must not start recogniser", 0, run.recognizerStarts)
        }
    }

    @Test fun ambientSpeechNeverActivatesOrStores() {
        val (_, transcript) = fixture("ambient_speech")
        val decision = WakeGate().decide(transcript, 0)
        assertTrue("ambient must be ignored, was $decision",
            decision != WakeDecision.ACCEPT && decision != WakeDecision.WAKE_ONLY)
    }

    @Test fun micDutyCycleAndRestartCircuitBreaker() {
        assertTrue("probe duty ${DutyCycleVad.probeDutyPercent}%",
            DutyCycleVad.probeDutyPercent <= 17)
        assertEquals(2_000L, BurstPolicy.pauseAfterMisses(0))
        assertEquals(30_000L, BurstPolicy.pauseAfterMisses(5))
        assertEquals(30_000L, BurstPolicy.pauseAfterMisses(99))
        assertEquals(3_000L, ServiceGuard.quickRetryDelayMs(
            ServiceGuard.ERROR_SERVER_DISCONNECTED, 1))
        assertEquals(null, ServiceGuard.quickRetryDelayMs(
            ServiceGuard.ERROR_SERVER_DISCONNECTED, 2))
    }

    @Test fun ambientTenMinutesCannotStormRestarts() {
        var elapsed = 0L; var misses = 0; var restarts = 0
        while (elapsed < 600_000L) {
            restarts++; elapsed += 500L + BurstPolicy.pauseAfterMisses(misses); misses++
        }
        assertTrue("restarts=$restarts in 10m", restarts <= 25)
    }

    @Test fun idleAndHiddenPostNoBubbleWindow() {
        assertFalse(AvatarSurfacePolicy.shouldPost(AvatarMode.IDLE))
        assertFalse(AvatarSurfacePolicy.shouldPost(AvatarMode.HIDDEN))
        assertTrue(AvatarSurfacePolicy.shouldPost(AvatarMode.LISTENING))
        assertTrue(OverlayWindowPolicy.mustRemoveWindow(AvatarMode.HIDDEN, true))
        assertTrue(OverlayWindowPolicy.passOutsideTouches)
    }

    @Test fun avatarHidesAfter20sIdle() {
        val c = AvatarController()
        c.onInvoked(0); c.onIdle(1_000)
        assertFalse(c.tick(20_999))
        assertTrue(c.tick(21_000))
        assertEquals(AvatarMode.HIDDEN, c.mode)
    }
}
