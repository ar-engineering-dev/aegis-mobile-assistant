package com.arengineering.aegis.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression (0.2.3): one constant TTS utterance id meant a
 * QUEUE_FLUSHed utterance's onDone ended the new utterance early,
 * reopening the mic over AEGIS's own voice. Only the latest id counts.
 */
class UtteranceTrackerTest {

    @Test fun flushedUtteranceCallbackIsStale() {
        val tracker = UtteranceTracker()
        val first = tracker.nextId()
        assertTrue(tracker.isCurrent(first))
        val second = tracker.nextId()
        assertNotEquals(first, second)
        assertFalse("flushed utterance must not end the new one",
            tracker.isCurrent(first))
        assertTrue(tracker.isCurrent(second))
    }

    @Test fun nullAndUnknownIdsNeverCount() {
        val tracker = UtteranceTracker()
        assertFalse(tracker.isCurrent(null))
        assertFalse(tracker.isCurrent("aegis-utterance"))
        tracker.nextId()
        assertFalse(tracker.isCurrent(null))
        assertFalse(tracker.isCurrent("aegis-utterance-999"))
    }

    @Test fun shutdownInvalidatesLateCallbacks() {
        val tracker = UtteranceTracker()
        val id = tracker.nextId()
        tracker.invalidate()
        assertFalse(tracker.isCurrent(id))
        assertEquals(null, tracker.latestId)
        // A later speak still mints a fresh, current id.
        assertTrue(tracker.isCurrent(tracker.nextId()))
    }
}
