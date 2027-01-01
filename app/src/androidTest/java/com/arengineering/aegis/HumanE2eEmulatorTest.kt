package com.arengineering.aegis

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.arengineering.aegis.android.MainActivity
import com.arengineering.aegis.android.SherpaKwsModelManager
import com.arengineering.aegis.android.SherpaWakeEngineFactory
import com.arengineering.aegis.core.AvatarMode
import com.arengineering.aegis.core.FakeWakeWordEngine
import com.arengineering.aegis.core.OverlayWindowPolicy
import com.arengineering.aegis.core.SherpaKwsModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Human-like E2E gate scenarios (emulator, Pixel profile): drive the
 * real app as a user would and assert visible outcome + evidence.
 * Run via scripts/human-e2e.sh / .github/workflows/human-e2e.yml;
 * screenshots land in aegis-screenshots/ and the gate fails without
 * them. The owner is never the tester.
 *
 * Sherpa scenario is honest about scope: with no opt-in model
 * installed the factory must return null (Vosk wake gate fallback,
 * no crash, no fake spotting) and a download without licence
 * acknowledgement must refuse before any network use.
 */
@RunWith(AndroidJUnit4::class)
class HumanE2eEmulatorTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val device: UiDevice =
        UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    @Test fun sherpaOptInGateAndFallbackWithoutModel() {
        val manager = SherpaKwsModelManager(context)
        if (!manager.isInstalled()) {
            assertNull(
                "no opt-in model => no engine, Vosk fallback",
                SherpaWakeEngineFactory.create(context),
            )
            val refused = manager.download(acknowledgeUnverifiedLicence = false)
            assertTrue(refused is SherpaKwsModelManager.DownloadResult.Failed)
            assertFalse(manager.isInstalled())
        }
        assertFalse(SherpaKwsModel.licenceVerified)

        // Seam contract the real spotter implements: fire once, reset.
        val fake = FakeWakeWordEngine(fireOnFrame = 2)
        assertNull(fake.feed(FloatArray(1600)))
        assertEquals("aegis", fake.feed(FloatArray(1600)))
        fake.reset()
        assertEquals(0, fake.framesFed)
        fake.close()
        assertTrue(fake.closed)
    }

    @Test fun overlayNeverTrapsTouchesAndAppLaunches() {
        // Policy behind the window: hidden/permission-less => no
        // window; visible => avatar-sized, outside touches pass.
        assertFalse(OverlayWindowPolicy.shouldHaveWindow(AvatarMode.HIDDEN, true))
        assertFalse(OverlayWindowPolicy.shouldHaveWindow(AvatarMode.LISTENING, false))
        assertTrue(OverlayWindowPolicy.shouldHaveWindow(AvatarMode.LISTENING, true))
        assertTrue(OverlayWindowPolicy.passOutsideTouches)
        assertTrue(OverlayWindowPolicy.avatarTouchable)
        assertTrue(OverlayWindowPolicy.SIZE_DP in 80..160)

        val intent = Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_SETTINGS, true)
        ActivityScenario.launch<MainActivity>(intent).use {
            onView(withId(R.id.aegis_avatar)).perform(scrollTo())
                .check(androidx.test.espresso.assertion.ViewAssertions.matches(isDisplayed()))
            screenshot("06-human-e2e-settings-avatar")
            // Touch outside any avatar window reaches the app: the
            // settings screen still responds after a centre tap.
            device.click(device.displayWidth / 2, device.displayHeight / 2)
            device.waitForIdle()
            onView(withId(R.id.aegis_avatar)).perform(scrollTo())
                .check(androidx.test.espresso.assertion.ViewAssertions.matches(isDisplayed()))
        }
        val shots = File(context.getExternalFilesDir(null), "aegis-screenshots")
        assertNotNull(shots.listFiles { f -> f.name.endsWith(".png") })
        assertTrue(
            "human E2E evidence screenshot missing",
            shots.listFiles { f -> f.name == "06-human-e2e-settings-avatar.png" }
                ?.isNotEmpty() == true,
        )
    }


    // Regression (owner, 2027-01-01): tapping the overlay button on a
    // sideloaded build landed on Android "Access denied". It must show
    // restricted-settings guidance in-app first, and stay optional.
    @Test fun overlayButtonShowsRestrictedSettingsGuidance() {
        val intent = Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_SETTINGS, true)
        ActivityScenario.launch<MainActivity>(intent).use {
            onView(withId(R.id.aegis_overlay_permission)).perform(scrollTo(), click())
            device.waitForIdle()
            if (android.provider.Settings.canDrawOverlays(context)) {
                onView(withId(R.id.aegis_output)).perform(scrollTo())
                    .check(androidx.test.espresso.assertion.ViewAssertions.matches(
                        withText(org.hamcrest.Matchers.containsString("already allowed"))))
            } else {
                onView(withText(org.hamcrest.Matchers.containsString(
                    "Allow restricted settings"))).check(
                    androidx.test.espresso.assertion.ViewAssertions.matches(isDisplayed()))
                screenshot("07-overlay-restricted-settings-guidance")
                onView(withText("Not now")).perform(click())
            }
        }
    }

    private fun screenshot(name: String) {
        val dir = File(context.getExternalFilesDir(null), "aegis-screenshots")
        dir.mkdirs()
        device.takeScreenshot(File(dir, "$name.png"))
    }
}
