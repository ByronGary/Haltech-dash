package com.z32.dash.data

import com.z32.dash.core.WaveshareParser
import kotlin.concurrent.thread
import kotlin.math.min

/**
 * Made-up driving data so every gauge moves without the car: a pull through four gears,
 * then a lift. It builds real Haltech frames, so it exercises the same decoder as the car.
 */
class DemoSource : CanSource {
    @Volatile private var running = false
    private var worker: Thread? = null

    override fun start(sink: WaveshareParser.Listener) {
        running = true
        worker = thread(name = "can-demo") {
            val d = ByteArray(8)
            var t = 0.0
            try {
                while (running) {
                    val p = t % 16.0
                    val pulling = p < 12.0
                    val gear = if (pulling) 1 + (p / 3.0).toInt() else 0
                    val f = if (pulling) (p % 3.0) / 3.0 else (p - 12.0) / 4.0
                    val rpm = if (pulling) 3000 + 3800 * f else 2600 - 1700 * f
                    val mapKpa = if (pulling) 101.3 + min(1.0, f * 2.0) * 120.0 else 30.0
                    val mph = if (pulling) 10 + (gear - 1 + f) * 28.0 else 110 - 60 * f
                    val oilPsi = 25 + rpm / 100.0
                    val lambda = if (pulling) 0.79 else 1.0

                    send(sink, 0x360, d, rpm, mapKpa * 10, (if (pulling) 100.0 else 0.0) * 10, 0.0)
                    send(sink, 0x361, d, (mapKpa + 311) * 10, (oilPsi / 0.145038 + 101.3) * 10, 0.0, 0.0)
                    send(sink, 0x362, d, (if (pulling) 20 + 60 * f else 1.5) * 10, 0.0, (if (pulling) 16.6 else 25.0) * 10, 0.0)
                    send(sink, 0x368, d, lambda * 1000, (lambda + 0.01) * 1000, 0.0, 0.0)
                    send(sink, 0x36A, d, (if (pulling) 14.3 else 2.0) * 100, 0.0, 0.0, 0.0)
                    send(sink, 0x370, d, mph / 0.621371 * 10, 0.0, 0.0, 0.0)
                    send(sink, 0x372, d, 138.0, 0.0, 0.0, 0.0)
                    send(sink, 0x3E0, d, 3632.0, 3132.0, 0.0, 0.0)          // 194 F coolant, 104 F intake
                    send(sink, 0x3E1, d, 0.0, 0.0, 100.0, 0.0)              // 10 % ethanol
                    send(sink, 0x3E9, d, 0.0, 0.0, (if (pulling) 0.8 else 1.0) * 1000, 0.0)
                    // 45 psi differential, falling to 28 psi late in the 4th gear pull so the
                    // full-screen fuel warning can be seen without the car.
                    val starving = pulling && gear == 4 && f > 0.6
                    send(sink, 0x471, d, if (starving) 1930.0 else 3110.0, 0.0, 0.0, 0.0)
                    d.fill(0)
                    d[7] = gear.toByte()
                    sink.onFrame(0x470, d, 8)

                    Thread.sleep(20)
                    t += 0.02
                }
            } catch (e: InterruptedException) {
            }
        }
    }

    override fun stop() {
        running = false
        worker?.interrupt()
        worker = null
    }

    private fun send(sink: WaveshareParser.Listener, id: Int, d: ByteArray, a: Double, b: Double, c: Double, e: Double) {
        put(d, 0, a)
        put(d, 2, b)
        put(d, 4, c)
        put(d, 6, e)
        sink.onFrame(id, d, 8)
    }

    private fun put(d: ByteArray, offset: Int, value: Double) {
        val v = value.toInt().coerceIn(0, 65535)
        d[offset] = (v shr 8).toByte()
        d[offset + 1] = v.toByte()
    }
}
