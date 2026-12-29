package com.arengineering.aegis.core

/**
 * Sherpa-ONNX seam (Apache-2.0 engine; model licences verified per
 * model, never assumed). Pure policy/config only: no native code or
 * weights are bundled, and nothing here fakes recognition. Android
 * adapters implement these interfaces once the AAR + a licence-verified
 * Spanish model land (see [SherpaKws.BLOCKER]); until then callers
 * fall back to Vosk transcripts / platform TTS.
 */
enum class SherpaCapability { KWS, VAD, ASR, TTS }

data class SherpaModel(
    val id: String,
    val capability: SherpaCapability,
    val languageTag: String,
    val license: String,
    val licenceVerified: Boolean,
    val downloadUrl: String? = null,
)

data class SherpaConfig(
    val models: List<SherpaModel> = emptyList(),
    val sampleRateHz: Int = AudioConfig.SAMPLE_RATE_HZ,
) {
    /** Only licence-verified models may ever be downloaded/loaded. */
    fun usable(capability: SherpaCapability, languageTag: String): SherpaModel? =
        models.firstOrNull {
            it.capability == capability && it.licenceVerified &&
                it.languageTag.equals(languageTag, ignoreCase = true) &&
                (it.downloadUrl == null || it.downloadUrl.startsWith("https://"))
        }
    fun ready(capability: SherpaCapability, languageTag: String): Boolean =
        usable(capability, languageTag) != null && sampleRateHz == 16_000
}

interface SherpaVad { fun isSpeech(samples: FloatArray): Boolean; fun reset() }
interface SherpaAsr { fun accept(samples: FloatArray): String; fun reset() }
interface SherpaTts { fun synthesise(text: String, languageTag: String): FloatArray? }

/** Deterministic fakes for tests/emulator smoke, never production. */
class FakeSherpaVad(private val threshold: Float = 0.02f) : SherpaVad {
    override fun isSpeech(samples: FloatArray) = AudioConfig.rmsLevel(samples) >= threshold
    override fun reset() {}
}

object SherpaSpeech {
    const val ENGINE_LICENSE = "Apache-2.0"
    const val REPO = "https://github.com/k2-fsa/sherpa-onnx"
    /** Fallback order while sherpa models are unverified/absent. */
    fun fallbackFor(capability: SherpaCapability): String = when (capability) {
        SherpaCapability.KWS, SherpaCapability.ASR -> "vosk-transcripts"
        SherpaCapability.VAD -> "vad-gate"
        SherpaCapability.TTS -> "platform-tts"
    }
}
