package com.arengineering.aegis.core

/**
 * Synthetic-voice test pipeline (no user recording, ever):
 * TTS-generated WAV fixture -> 100 ms PCM frames -> [DutyCycleVad]
 * -> recogniser seam with the fixture's known transcript -> WakeGate
 * -> CommandParser. The emulator has no Spanish STT model, so the
 * transcript is the fixture sidecar (manifest.tsv), exactly like
 * FakeSpeechInput; what is really exercised is audio-frame VAD
 * timing/energy, mic duty cycle and wake/command decisions.
 * Fixtures: scripts/generate_voice_fixtures.py (espeak-ng `-v es`
 * when available, deterministic formant fallback otherwise).
 */
object WavFrames {
    /** Parse 16-bit PCM WAV (mono or stereo-downmixed) to float samples. */
    fun parsePcm16(bytes: ByteArray): FloatArray {
        require(bytes.size > 44 && bytes.copyOfRange(0, 4).decodeToString() == "RIFF") {
            "not a WAV file"
        }
        var channels = 1
        var offset = 12
        var dataStart = -1
        var dataLength = 0
        fun u16(i: Int) = (bytes[i].toInt() and 0xFF) or ((bytes[i + 1].toInt() and 0xFF) shl 8)
        fun u32(i: Int) = (0..3).fold(0) { acc, k -> acc or ((bytes[i + k].toInt() and 0xFF) shl (8 * k)) }
        while (offset + 8 <= bytes.size) {
            val id = bytes.copyOfRange(offset, offset + 4).decodeToString()
            val size = u32(offset + 4)
            when (id) {
                "fmt " -> channels = u16(offset + 10).coerceAtLeast(1)
                "data" -> { dataStart = offset + 8; dataLength = size; break }
            }
            offset += 8 + size + (size % 2)
        }
        require(dataStart >= 0) { "no data chunk" }
        val frames = minOf(dataLength, bytes.size - dataStart) / (2 * channels)
        return FloatArray(frames) { f ->
            var sum = 0
            for (c in 0 until channels) {
                val i = dataStart + (f * channels + c) * 2
                sum += ((bytes[i].toInt() and 0xFF) or (bytes[i + 1].toInt() shl 8))
            }
            (sum / channels) / 32768f
        }
    }

    /** 100 ms frames at 16 kHz, as the AudioRecord pipeline emits. */
    fun frames100ms(samples: FloatArray): List<FrameStats> =
        samples.toList().chunked(AudioConfig.SAMPLE_RATE_HZ / 10)
            .map { FrameStats.of(it.toFloatArray()) }
}

data class SyntheticRun(
    val recognizerStarts: Int,
    val micOnFrames: Int,
    val totalFrames: Int,
    val gaveUp: Boolean,
)

/** Feed fixture frames through the duty-cycled VAD, clock-injected. */
object SyntheticVoicePipeline {
    fun runVad(frames: List<FrameStats>): SyntheticRun {
        val gate = DutyCycleVad()
        var now = 0L
        var micOn = 0
        var gaveUp = false
        for (frame in frames) {
            if (gate.state == DutyCycleVad.State.DONE) break
            if (gate.state == DutyCycleVad.State.SLEEPING) {
                now += DutyCycleVad.SLEEP_MS
                gate.tick(now)
            }
            micOn++
            when (gate.feed(frame, now)) {
                VadAction.GIVE_UP -> { gaveUp = true; break }
                VadAction.STOP_RECOGNIZER -> break
                else -> Unit
            }
            now += 100
        }
        return SyntheticRun(gate.recognizerStarts, micOn, frames.size, gaveUp)
    }
}
