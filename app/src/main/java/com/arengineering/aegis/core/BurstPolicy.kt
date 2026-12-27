package com.arengineering.aegis.core

/**
 * Battery guards for burst-loop listening (pure logic, unit-tested).
 *
 * - Adaptive pause: consecutive empty/error bursts back off
 *   (2 s -> 30 s circuit-breaker cap); any addressed utterance resets
 *   to the base pause. Stability over wake latency: ambient noise
 *   must never keep the mic/recogniser restarting constantly.
 * - Low-battery stop: below [LOW_BATTERY_PERCENT] and not charging, the
 *   loop stops instead of draining the phone.
 * - Session cap: burst-loop auto-stops after [MAX_SESSION_MS] so a forgotten
 *   loop never listens all day; the user restarts it explicitly.
 */
object BurstPolicy {
    const val BASE_PAUSE_MS = 2_000L
    const val MAX_PAUSE_MS = 30_000L
    const val LOW_BATTERY_PERCENT = 15
    const val MAX_SESSION_MS = 4L * 60 * 60 * 1000 // 4 hours

    /**
     * Ambient/error circuit breaker: repeated misses must not keep
     * restarting the recogniser (mic indicator constantly on).
     * 0-1 misses: 2 s; then 5/10/20 s; 5+ misses: 30 s quiet.
     * Any addressed utterance resets the counter in the service.
     */
    fun pauseAfterMisses(consecutiveMisses: Int): Long = when {
        consecutiveMisses <= 1 -> BASE_PAUSE_MS
        consecutiveMisses == 2 -> 5_000L
        consecutiveMisses == 3 -> 10_000L
        consecutiveMisses == 4 -> 20_000L
        else -> MAX_PAUSE_MS
    }

    fun shouldStopForBattery(levelPercent: Int, charging: Boolean, guardEnabled: Boolean): Boolean =
        guardEnabled && !charging && levelPercent in 0 until LOW_BATTERY_PERCENT

    fun sessionExpired(startedAtMillis: Long, nowMillis: Long): Boolean =
        nowMillis - startedAtMillis >= MAX_SESSION_MS
}
