package com.arengineering.aegis.core

/**
 * Which TTS utterance is current (pure Kotlin, unit-tested).
 *
 * Regression guard (0.2.3): every utterance used one constant id with
 * QUEUE_FLUSH, so the flushed utterance's onDone/onError was
 * indistinguishable from the new one's. That callback ended the
 * SPEAKING state early, reopening the mic over AEGIS's own voice
 * (echo re-trigger) and flipping the avatar to IDLE mid-sentence.
 * Each speak() now mints a fresh id; only callbacks carrying the
 * latest id may change speaking state. Stale ids are dropped.
 */
class UtteranceTracker {
    private var sequence = 0

    @Volatile
    var latestId: String? = null
        private set

    /** Mint the id for a new utterance, superseding any previous one. */
    @Synchronized
    fun nextId(): String {
        sequence++
        return "aegis-utterance-$sequence".also { latestId = it }
    }

    /** True only for the current utterance; null/stale ids never count. */
    fun isCurrent(utteranceId: String?): Boolean =
        utteranceId != null && utteranceId == latestId

    /** Engine shutdown: no late callback may resurrect speaking state. */
    @Synchronized
    fun invalidate() {
        latestId = null
    }
}
