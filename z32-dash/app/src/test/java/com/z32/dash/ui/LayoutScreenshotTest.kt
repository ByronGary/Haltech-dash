package com.z32.dash.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import com.z32.dash.core.Channel
import com.z32.dash.data.DashRepository
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the real DashApp on the JVM at the two head unit resolutions and writes PNGs to
 * app/build/outputs/screenshots/. It drives the app the way a user would: taps the status
 * text to switch source (car -> demo -> replay) and taps the tabs.
 * Run: ./gradlew testDebugUnitTest
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class LayoutScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @After
    fun tearDown() {
        while (DashRepository.mode != DashRepository.Mode.CAR) DashRepository.nextMode()
        DashRepository.stop()
    }

    @Test
    @Config(qualifiers = "w1024dp-h600dp-land-mdpi")
    fun layoutsAt1024x600() = run("1024x600")

    @Test
    @Config(qualifiers = "w1280dp-h720dp-land-mdpi")
    fun layoutsAt1280x720() = run("1280x720")

    @Test
    @Config(qualifiers = "w1024dp-h600dp-land-mdpi")
    fun fuelWarningAt1024x600() = warning("1024x600")

    @Test
    @Config(qualifiers = "w1280dp-h720dp-land-mdpi")
    fun fuelWarningAt1280x720() = warning("1280x720")

    private fun warning(size: String) {
        compose.setContent {
            BoxWithConstraints(Modifier.fillMaxSize()) { FuelWarning(28.0, maxHeight / 100f, onDismiss = {}) }
        }
        compose.onNodeWithText("FUEL PRESSURE LOW").assertExists()
        compose.onRoot().captureRoboImage("build/outputs/screenshots/${size}_fuel_warning.png")
    }

    private fun value(c: Channel): Double {
        val v = DoubleArray(Channel.COUNT)
        DashRepository.state.snapshot(v, LongArray(Channel.COUNT))
        return v[c.ordinal]
    }

    /** Waits in real time for a background source thread, then lets the UI poll once. */
    private fun waitFor(what: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 30_000
        while (!condition()) {
            assertTrue("timed out waiting for $what", System.currentTimeMillis() < deadline)
            Thread.sleep(20)
        }
        compose.mainClock.advanceTimeBy(100)
        compose.waitForIdle()
    }

    private fun shoot(name: String) {
        compose.mainClock.advanceTimeBy(100)
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/screenshots/$name.png")
    }

    private fun shootTabs(prefix: String) {
        for (tab in listOf("MAIN", "RACE", "GAUGES")) {
            compose.onNodeWithText(tab).performClick()
            shoot("${prefix}_${tab.lowercase()}")
        }
    }

    private fun run(size: String) {
        DashRepository.start(RuntimeEnvironment.getApplication())
        compose.setContent { DashApp() }

        // Car mode with nothing plugged in: every tile should read "--".
        waitFor("NO ADAPTER") { DashRepository.status == "NO ADAPTER" }
        shoot("${size}_car_no_adapter_main")

        // Demo: wait until the synthetic pull is in boost in 3rd gear.
        compose.onNodeWithText("NO ADAPTER").performClick()
        assertEquals(DashRepository.Mode.DEMO, DashRepository.mode)
        waitFor("demo in boost") { value(Channel.GEAR) == 3.0 && value(Channel.BOOST_PSI) > 15.0 }
        shootTabs("${size}_demo")

        // Replay: the capture from the car at hot idle. Check it against the NSP values.
        compose.onNodeWithText("DEMO DATA").performClick()
        assertEquals(DashRepository.Mode.REPLAY, DashRepository.mode)
        waitFor("replay frames") { DashRepository.state.frames() > 3000 }
        assertEquals(917.0, value(Channel.RPM), 60.0)
        assertEquals(36.1, value(Channel.FUEL_PSI), 1.5)
        assertEquals(24.3, value(Channel.OIL_PSI), 2.0)
        assertEquals(176.0, value(Channel.COOLANT_F), 3.0)
        assertEquals(16.5, value(Channel.ETHANOL), 0.6) // sensor flickers 16-17 in the capture
        shootTabs("${size}_replay")
    }
}
