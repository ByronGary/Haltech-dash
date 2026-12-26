package com.z32.dash.ui

import android.view.WindowManager
import com.z32.dash.data.DashRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Activity lifecycle on the head unit's Android version: start, sleep (stop), wake (start). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w1024dp-h600dp-land-mdpi")
class MainActivityTest {
    private fun waitForStatus(expected: String) {
        val deadline = System.currentTimeMillis() + 10_000
        while (DashRepository.status != expected && System.currentTimeMillis() < deadline) Thread.sleep(20)
        assertEquals(expected, DashRepository.status)
    }

    @Test
    fun startsStopsAndRestarts() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        assertTrue(activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0)
        assertEquals(DashRepository.Mode.CAR, DashRepository.mode)
        waitForStatus("NO ADAPTER")

        // Head unit sleeps and wakes: the source must stop and come back.
        controller.pause().stop()
        controller.restart().start().resume()
        waitForStatus("NO ADAPTER")

        // The chosen mode survives a sleep.
        DashRepository.nextMode()
        controller.pause().stop()
        controller.restart().start().resume()
        assertEquals(DashRepository.Mode.DEMO, DashRepository.mode)
        assertEquals("DEMO DATA", DashRepository.status)

        while (DashRepository.mode != DashRepository.Mode.CAR) DashRepository.nextMode()
        controller.pause().stop().destroy()
    }
}
