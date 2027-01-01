package com.arengineering.aegis.core

/**
 * Final UX policy (pure, unit-tested): the floating avatar is the
 * primary UI. The options screen exists only for first-run setup
 * (microphone / optional model download) and when
 * explicitly opened from the avatar (long-press). After setup, a
 * launcher tap starts burst-loop listening and finishes immediately;
 * the avatar appears on wake word / clear command and hides after
 * the existing 20 s idle rule (AvatarController).
 */
object LaunchPolicy {
    enum class Decision { SHOW_SETUP, SHOW_SETTINGS, START_AND_FINISH }

    fun decide(
        setupCompleted: Boolean,
        micGranted: Boolean,
        forceSettings: Boolean,
    ): Decision = when {
        forceSettings -> Decision.SHOW_SETTINGS
        // Overlay (SYSTEM_ALERT_WINDOW) is OPTIONAL: sideloaded builds
        // hit Android restricted-settings friction for it, so setup
        // must complete without it. AvatarSurfacePolicy falls back to
        // an Android Bubble, then to the notification.
        !setupCompleted || !micGranted -> Decision.SHOW_SETUP
        else -> Decision.START_AND_FINISH
    }
}

/** Avatar touch classification: drag moves, tap invokes, long-press opens settings. */
object AvatarGesture {
    enum class Kind { TAP, LONG_PRESS, DRAG }
    const val LONG_PRESS_MS = 500L

    fun classify(durationMs: Long, dragged: Boolean): Kind = when {
        dragged -> Kind.DRAG
        durationMs >= LONG_PRESS_MS -> Kind.LONG_PRESS
        else -> Kind.TAP
    }
}

/**
 * Sideloaded builds: Android blocks "Display over other apps" with
 * "Access denied" until the user allows restricted settings for the
 * app. There is no API to grant it or to open that menu directly, so
 * the UI must explain the exact taps instead of sending the user
 * straight to the denied screen (owner report, 2027-01-01).
 */
object OverlayPermissionGuidance {
    const val TITLE = "Avatar over other apps (optional)"
    val STEPS: List<String> = listOf(
        "AEGIS works without this: the avatar falls back to a bubble / notification.",
        "If Android says \"Access denied\", it is the sideload restricted-settings block, not a bug.",
        "1. Tap \"Open app info\" below.",
        "2. Tap the ⋮ menu (top right) > \"Allow restricted settings\" and confirm with PIN/fingerprint.",
        "3. Come back here and tap \"Open overlay settings\".",
        "4. Turn on \"Allow display over other apps\" for AEGIS.",
    )
    fun body(): String = STEPS.joinToString("\n")
}

/** Where the floating avatar is shown; overlay never required. */
object AvatarSurfacePolicy {
    enum class Surface { OVERLAY, BUBBLE, NOTIFICATION }
    fun decide(overlayGranted: Boolean, bubblesAllowed: Boolean): Surface = when {
        overlayGranted -> Surface.OVERLAY
        bubblesAllowed -> Surface.BUBBLE
        else -> Surface.NOTIFICATION
    }
    /**
     * Bubble/notification avatar ONLY while actively listening/
     * thinking/speaking. IDLE/HIDDEN must post nothing: posting on
     * IDLE left a permanent bubble whose expanded AvatarActivity
     * blocked the whole layout (owner report 2026-12-27).
     */
    fun shouldPost(mode: AvatarMode): Boolean =
        mode == AvatarMode.LISTENING || mode == AvatarMode.THINKING ||
            mode == AvatarMode.SPEAKING
}
