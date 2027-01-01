package com.arengineering.aegis.android

import android.content.Context
import android.provider.Settings
import android.view.WindowManager
import com.arengineering.aegis.core.AvatarMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.shadows.ShadowSettings
import org.robolectric.shadows.ShadowWindowManagerImpl
import android.view.View
import android.view.ViewGroup
import org.robolectric.annotation.Config

/**
 * Regression (owner, 2026-12-26): invisible overlay trapped all touches.
 * Without overlay permission, show() must add no window at all; hiding
 * must leave no window attached.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AvatarOverlayRobolectricTest {

    @Test fun noPermissionNoWindowAndHideLeavesNothing() {
        val context = RuntimeEnvironment.getApplication()
        // Robolectric default: overlay permission not granted.
        assertFalse(Settings.canDrawOverlays(context))
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val shadow = Shadows.shadowOf(wm) as ShadowWindowManagerImpl
        val before = shadow.views.size

        val overlay = AvatarOverlay(context)
        assertFalse(overlay.show(AvatarMode.LISTENING))
        assertFalse(overlay.isShowing)
        assertEquals("no window may be added without permission",
            before, shadow.views.size)

        overlay.setMode(AvatarMode.HIDDEN)
        overlay.hide()
        overlay.destroy()
        assertFalse(overlay.isShowing)
        assertEquals(before, shadow.views.size)
    }

    // Regression (owner, 2027-01-01): overlay permitted but X did
    // nothing. With permission, show() must expose a visible close
    // button and tapping it must remove the window immediately.
    @Test fun closeButtonHidesOverlayImmediately() {
        val context = RuntimeEnvironment.getApplication()
        ShadowSettings.setCanDrawOverlays(true)
        try {
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val shadow = Shadows.shadowOf(wm) as ShadowWindowManagerImpl
            val before = shadow.views.size
            val overlay = AvatarOverlay(context)
            assertTrue(overlay.show(AvatarMode.LISTENING))
            assertTrue(overlay.isShowing)
            val root = shadow.views.last() as ViewGroup
            fun find(v: View): View? {
                if (v.contentDescription == "Close AEGIS avatar overlay") return v
                if (v is ViewGroup) for (i in 0 until v.childCount)
                    find(v.getChildAt(i))?.let { return it }
                return null
            }
            val close = find(root)
            assertNotNull("close (X) button missing from overlay", close)
            assertTrue(close!!.isClickable)
            assertTrue(close.performClick())
            assertFalse(overlay.isShowing)
            assertEquals("window must be removed after tapping X",
                before, shadow.views.size)
            overlay.destroy()
        } finally {
            ShadowSettings.setCanDrawOverlays(false)
        }
    }
}
