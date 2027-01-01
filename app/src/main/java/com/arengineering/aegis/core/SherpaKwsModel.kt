package com.arengineering.aegis.core

/**
 * Pinned Sherpa-ONNX Spanish keyword-spotting model (pure catalog).
 *
 * Verified 2026-12-31 against primary sources:
 * - Engine AAR: official k2-fsa GitHub release v1.13.8
 *   (`sherpa-onnx-1.13.8.aar`, Apache-2.0, no Maven Central artifact).
 *   Fetched at build time with a pinned SHA-256, never committed.
 * - Spanish KWS model: `jguerrisi/sherpa-onnx-kws-zipformer-es-3M-2026-08-08`
 *   at the pinned revision below, tagged Apache-2.0. BUT its model card
 *   calls that licence a "suggested default" and asks redistributors to
 *   verify the Piper voices used for keyword augmentation; the author
 *   later confirmed Apache-2.0 intent for the weights and listed the
 *   voices (CC0 / CC BY 3.0 / Unlicense), while noting a research-only
 *   lineage in one voice model's ancestry and no unconditional
 *   third-party warranty. That is not a clean verified licence, so
 *   [licenceVerified] stays false: the app must never auto-download or
 *   redistribute these weights. Download is explicit opt-in only
 *   (see SherpaKwsModelManager), with attribution kept in NOTICE/docs.
 * - int8 encoder+decoder+joiner+tokens total ~5 MB, downloaded on
 *   demand into app-private storage, each file SHA-256 pinned
 *   (Hugging Face LFS etags at the pinned revision).
 */
object SherpaKwsModel {
    const val ENGINE_VERSION = "1.13.8"
    const val ENGINE_AAR_URL =
        "https://github.com/k2-fsa/sherpa-onnx/releases/download/" +
            "v$ENGINE_VERSION/sherpa-onnx-$ENGINE_VERSION.aar"
    const val ENGINE_AAR_SHA256 =
        "633c24321e06b1fe79feafa03ea16cbc0f8a286641e2da3559bac91bdb13bd96"

    const val MODEL_ID = "sherpa-onnx-kws-zipformer-es-3M-2026-08-08"
    const val MODEL_REVISION = "b55eae785857eba4af1e24b200104354be23a975"
    const val MODEL_PAGE =
        "https://huggingface.co/jguerrisi/$MODEL_ID"
    private const val BASE = "$MODEL_PAGE/resolve/$MODEL_REVISION"

    /** Tagged Apache-2.0, but not cleanly verified: see class doc. */
    const val licenceVerified = false
    const val LICENCE_NOTE =
        "Apache-2.0 tagged/intended; model card asks redistributors to " +
            "verify Piper voice licences, no unconditional warranty. " +
            "Explicit opt-in download only, never bundled/redistributed."

    data class ModelFile(
        val name: String,
        val sha256: String,
        val sizeBytes: Long,
    ) {
        val url: String get() = "$BASE/$name"
    }

    val ENCODER = ModelFile(
        "encoder-epoch-20-avg-2-chunk-16-left-64.int8.onnx",
        "162e4e5cfbf9cfff30d96edf54784762863d85efd8e8c0e7d02980a99c39a939",
        4_609_401,
    )
    val DECODER = ModelFile(
        "decoder-epoch-20-avg-2-chunk-16-left-64.int8.onnx",
        "88d240d2940eb2f23a5a3cb068fe106bb795210cad6e3b3fed8dde52d4de73dd",
        271_266,
    )
    val JOINER = ModelFile(
        "joiner-epoch-20-avg-2-chunk-16-left-64.int8.onnx",
        "cd6b7951ec396679ead0677c83d16ee2ba4b87a2ed2253b10b6659c7ea007312",
        163_417,
    )
    // tokens.txt is a plain git blob (etag is its git SHA-1, not
    // SHA-256); pin size + revision and verify content shape instead.
    val TOKENS = ModelFile("tokens.txt", "", 5_018)

    val FILES = listOf(ENCODER, DECODER, JOINER, TOKENS)
    val totalBytes: Long get() = FILES.sumOf { it.sizeBytes }

    /**
     * keywords.txt for the wake word, BPE-tokenised by hand against the
     * model's 500-token table (every piece below exists in tokens.txt;
     * asserted in SherpaKwsModelTest). Spanish speakers produce several
     * pronunciations of "Aegis" (the same spellings WakeGate accepts
     * from transcripts: aegis/ejis/egis/ayis), so each is a keyword
     * line mapping to the same @aegis tag. Threshold #0.20 is the model
     * card's deployed operating point (boost 1.0). Unseen-phrase recall
     * is NOT validated yet: emulator/device proof is still required
     * before this replaces the Vosk transcript wake gate.
     */
    val KEYWORDS_FILE_CONTENT: String = listOf(
        "▁a e g i s :1.0 #0.20 @aegis",
        "▁e g i s :1.0 #0.20 @aegis",
        "▁e j i s :1.0 #0.20 @aegis",
        "▁á e g i s :1.0 #0.20 @aegis",
        "▁o y ▁a e g i s :1.0 #0.20 @oye_aegis",
        "▁o k ▁a e g i s :1.0 #0.20 @ok_aegis",
    ).joinToString("\n") + "\n"

    /** Every BPE piece used above; test asserts format, docs pin source. */
    val KEYWORD_TOKEN_PIECES = setOf(
        "▁a", "e", "g", "i", "s", "▁e", "j", "▁á", "▁o", "y", "k",
    )
}
