package com.arengineering.aegis.android

import android.content.Context
import com.arengineering.aegis.core.AudioConfig
import com.arengineering.aegis.core.DownloadProgress
import com.arengineering.aegis.core.SherpaKwsModel
import com.arengineering.aegis.core.WakeWordEngine
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.KeywordSpotter
import com.k2fsa.sherpa.onnx.KeywordSpotterConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Real Sherpa-ONNX keyword spotter (engine Apache-2.0, AAR fetched at
 * build time with pinned SHA-256; see app/build.gradle.kts).
 *
 * The Spanish KWS weights are NOT bundled and NOT auto-downloaded:
 * their licence is tagged/intended Apache-2.0 but not cleanly verified
 * (see SherpaKwsModel). [SherpaKwsModelManager.download] therefore
 * requires an explicit opt-in acknowledgement, verifies every file's
 * pinned SHA-256/size, and stages into app-private storage. Until a
 * user opts in and the model is on disk, [SherpaWakeEngineFactory]
 * returns null and wake detection keeps running on Vosk transcripts
 * through WakeGate, exactly as before. Nothing here fakes spotting.
 */
class SherpaKwsModelManager(context: Context) {
    private val baseDir = File(
        context.applicationContext.filesDir,
        "models/${SherpaKwsModel.MODEL_ID}",
    )

    fun modelDir(): File = baseDir

    fun isInstalled(): Boolean =
        SherpaKwsModel.FILES.all { file ->
            File(baseDir, file.name).let { it.isFile && it.length() == file.sizeBytes }
        } && File(baseDir, KEYWORDS_NAME).isFile

    sealed interface DownloadResult {
        data object Ok : DownloadResult
        data class Failed(val reason: String) : DownloadResult
    }

    /**
     * Blocking opt-in download; call from a background thread.
     * Refuses unless [acknowledgeUnverifiedLicence] is true, because
     * [SherpaKwsModel.licenceVerified] is false.
     */
    fun download(
        acknowledgeUnverifiedLicence: Boolean,
        onProgress: (Int) -> Unit = {},
    ): DownloadResult {
        if (!acknowledgeUnverifiedLicence && !SherpaKwsModel.licenceVerified) {
            return DownloadResult.Failed("licence-not-acknowledged")
        }
        if (isInstalled()) return DownloadResult.Ok
        val staging = File(baseDir.parentFile, SherpaKwsModel.MODEL_ID + ".staging")
        return runCatching {
            staging.deleteRecursively()
            staging.mkdirs()
            var doneBytes = 0L
            for (modelFile in SherpaKwsModel.FILES) {
                val target = File(staging, modelFile.name)
                downloadFile(modelFile.url, target) { read ->
                    onProgress(
                        DownloadProgress.percent(
                            doneBytes + read, SherpaKwsModel.totalBytes,
                        ),
                    )
                }
                check(target.length() == modelFile.sizeBytes) {
                    "size mismatch: ${modelFile.name}"
                }
                if (modelFile.sha256.isNotEmpty()) {
                    check(sha256(target) == modelFile.sha256) {
                        "sha256 mismatch: ${modelFile.name}"
                    }
                }
                doneBytes += modelFile.sizeBytes
            }
            // tokens.txt shape: "<piece> <id>" lines, ids from 0.
            val tokenLines = File(staging, SherpaKwsModel.TOKENS.name)
                .readLines().filter { it.isNotBlank() }
            check(tokenLines.size >= 100 && tokenLines.first().endsWith(" 0")) {
                "tokens.txt shape invalid"
            }
            File(staging, KEYWORDS_NAME)
                .writeText(SherpaKwsModel.KEYWORDS_FILE_CONTENT)
            baseDir.deleteRecursively()
            check(staging.renameTo(baseDir)) { "could not move model into place" }
            check(isInstalled()) { "downloaded model incomplete" }
            DownloadResult.Ok
        }.getOrElse {
            staging.deleteRecursively()
            DownloadResult.Failed(it.javaClass.simpleName)
        }
    }

    private fun downloadFile(url: String, target: File, onRead: (Long) -> Unit) {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
        }
        try {
            check(connection.responseCode in 200..299) {
                "HTTP ${connection.responseCode}"
            }
            connection.inputStream.buffered().use { input ->
                FileOutputStream(target).use { out ->
                    val buffer = ByteArray(64 * 1024)
                    var readTotal = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        out.write(buffer, 0, read)
                        readTotal += read
                        onRead(readTotal)
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun sha256(file: File): String {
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

    companion object {
        const val KEYWORDS_NAME = "keywords-aegis.txt"
    }
}

/**
 * [WakeWordEngine] over Sherpa-ONNX [KeywordSpotter]. Feed 16 kHz mono
 * float frames (AudioRecordPipeline); returns "aegis" (or
 * "oye_aegis"/"ok_aegis") on a spot, null otherwise. After a spot the
 * stream is reset so one utterance cannot retrigger repeatedly.
 * Construction throws if the native engine rejects the model; callers
 * use [SherpaWakeEngineFactory] which guards that.
 */
class SherpaWakeEngine(modelDir: File) : WakeWordEngine {
    private val spotter: KeywordSpotter
    private var stream: OnlineStream
    @Volatile private var closed = false

    init {
        val config = KeywordSpotterConfig(
            featConfig = FeatureConfig(
                sampleRate = AudioConfig.SAMPLE_RATE_HZ,
                featureDim = 80,
            ),
            modelConfig = OnlineModelConfig(
                transducer = OnlineTransducerModelConfig(
                    encoder = File(modelDir, SherpaKwsModel.ENCODER.name).absolutePath,
                    decoder = File(modelDir, SherpaKwsModel.DECODER.name).absolutePath,
                    joiner = File(modelDir, SherpaKwsModel.JOINER.name).absolutePath,
                ),
                tokens = File(modelDir, SherpaKwsModel.TOKENS.name).absolutePath,
                numThreads = 1,
                provider = "cpu",
                modelType = "zipformer2",
            ),
            keywordsFile = File(
                modelDir, SherpaKwsModelManager.KEYWORDS_NAME,
            ).absolutePath,
            keywordsScore = 1.0f,
            keywordsThreshold = 0.20f,
        )
        spotter = KeywordSpotter(assetManager = null, config = config)
        stream = spotter.createStream()
    }

    @Synchronized
    override fun feed(samples: FloatArray): String? {
        if (closed || samples.isEmpty()) return null
        stream.acceptWaveform(samples, AudioConfig.SAMPLE_RATE_HZ)
        while (spotter.isReady(stream)) {
            spotter.decode(stream)
            val keyword = spotter.getResult(stream).keyword
            if (keyword.isNotBlank()) {
                spotter.reset(stream)
                return keyword
            }
        }
        return null
    }

    @Synchronized
    override fun reset() {
        if (!closed) runCatching { spotter.reset(stream) }
    }

    @Synchronized
    override fun close() {
        if (closed) return
        closed = true
        runCatching { stream.release() }
        runCatching { spotter.release() }
    }
}

/**
 * Creates the real spotter only when the opt-in model is installed;
 * otherwise null and the caller keeps the Vosk transcript wake gate.
 * Native/model failures also return null instead of crashing the
 * service (ServiceGuard philosophy: degrade, never crash-loop).
 */
object SherpaWakeEngineFactory {
    fun create(context: Context): WakeWordEngine? {
        val manager = SherpaKwsModelManager(context)
        if (!manager.isInstalled()) return null
        return runCatching { SherpaWakeEngine(manager.modelDir()) }.getOrNull()
    }

    fun isModelInstalled(context: Context): Boolean =
        SherpaKwsModelManager(context).isInstalled()
}
