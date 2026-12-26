package com.z32.dash.data

import android.content.Context
import com.z32.dash.core.WaveshareParser
import kotlin.concurrent.thread

/**
 * Plays back assets/capture.csv (a RealDash CAN monitor capture from the car, 46 s at hot
 * idle) at its recorded speed, on a loop. Line format:
 *   Index,System Time,Channel,Direction,Frame ID,Data
 *   1,3:41:04.656,ch1,R,0x03e5,x| 01 00 00 00 00 00 00 00
 */
class ReplaySource(private val context: Context) : CanSource {
    @Volatile private var running = false
    private var worker: Thread? = null

    override fun start(sink: WaveshareParser.Listener) {
        running = true
        worker = thread(name = "can-replay") {
            try {
                val times = ArrayList<Long>()
                val ids = ArrayList<Int>()
                val payloads = ArrayList<ByteArray>()
                context.assets.open("capture.csv").bufferedReader().useLines { lines ->
                    for (line in lines.drop(1)) {
                        val cols = line.split(',')
                        if (cols.size < 6) continue
                        val time = parseTimeMs(cols[1]) ?: continue
                        val id = cols[4].trim().removePrefix("0x").toIntOrNull(16) ?: continue
                        val hex = cols[5].substringAfter('|').trim().split(' ').filter { it.isNotEmpty() }
                        times.add(time)
                        ids.add(id)
                        payloads.add(ByteArray(hex.size) { hex[it].toInt(16).toByte() })
                    }
                }
                while (running && ids.isNotEmpty()) {
                    val started = System.currentTimeMillis()
                    val first = times[0]
                    for (i in ids.indices) {
                        if (!running) break
                        val wait = (times[i] - first) - (System.currentTimeMillis() - started)
                        if (wait > 0) Thread.sleep(wait)
                        sink.onFrame(ids[i], payloads[i], payloads[i].size)
                    }
                }
            } catch (e: InterruptedException) {
            } catch (e: Exception) {
            }
        }
    }

    override fun stop() {
        running = false
        worker?.interrupt()
        worker = null
    }

    /** "3:41:04.656" to milliseconds. */
    private fun parseTimeMs(text: String): Long? {
        val parts = text.trim().split(':')
        if (parts.size != 3) return null
        val h = parts[0].toLongOrNull() ?: return null
        val m = parts[1].toLongOrNull() ?: return null
        val s = parts[2].toDoubleOrNull() ?: return null
        return h * 3_600_000 + m * 60_000 + (s * 1000).toLong()
    }
}
