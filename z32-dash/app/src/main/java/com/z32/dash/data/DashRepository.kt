package com.z32.dash.data

import android.content.Context
import android.os.SystemClock
import com.z32.dash.core.DashState
import com.z32.dash.core.HaltechDecoder
import com.z32.dash.core.WaveshareParser

/** Owns the current data source and the decoded values. */
object DashRepository {
    enum class Mode { CAR, DEMO, REPLAY }

    val state = DashState()

    @Volatile var status: String = "STARTING"
        private set

    @Volatile var mode: Mode = Mode.CAR
        private set

    private var source: CanSource? = null
    private var appContext: Context? = null

    private val sink = WaveshareParser.Listener { id, data, len ->
        HaltechDecoder.decode(id, data, len, state, SystemClock.elapsedRealtime())
    }

    @Synchronized
    fun start(context: Context) {
        appContext = context.applicationContext
        restart()
    }

    @Synchronized
    fun stop() {
        source?.stop()
        source = null
    }

    /** Tap on the status label: car -> demo -> replay -> car. */
    @Synchronized
    fun nextMode() {
        mode = Mode.values()[(mode.ordinal + 1) % Mode.values().size]
        restart()
    }

    private fun restart() {
        val context = appContext ?: return
        source?.stop()
        state.clear()
        val next: CanSource = when (mode) {
            Mode.CAR -> {
                status = "STARTING"
                UsbCanSource(context) { status = it }
            }
            Mode.DEMO -> {
                status = "DEMO DATA"
                DemoSource()
            }
            Mode.REPLAY -> {
                status = "REPLAY"
                ReplaySource(context)
            }
        }
        source = next
        next.start(sink)
    }
}
