package com.z32.dash.data

import com.hoho.android.usbserial.driver.UsbSerialPort
import com.z32.dash.core.Channel
import com.z32.dash.core.DashState
import com.z32.dash.core.HaltechDecoder
import com.z32.dash.core.WaveshareParser
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy

/**
 * Drives UsbCanSource's read loop with a fake serial port that plays the car capture the
 * way the Waveshare adapter would send it, then fails like an unplugged adapter.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UsbCanSourceTest {

    /** The whole capture as adapter bytes, plus the frame count. */
    private fun captureAsAdapterStream(): Pair<ByteArray, Int> {
        val out = ByteArrayOutputStream()
        val frame = ByteArray(16)
        var frames = 0
        File("src/main/assets/capture.csv").useLines { lines ->
            for (line in lines.drop(1)) {
                val cols = line.split(',')
                if (cols.size < 6) continue
                val id = cols[4].trim().removePrefix("0x").toInt(16)
                val hex = cols[5].substringAfter('|').trim().split(' ').filter { it.isNotEmpty() }
                val data = ByteArray(hex.size) { hex[it].toInt(16).toByte() }
                out.write(frame, 0, WaveshareParser.encode(id, data, data.size, frame, 0))
                frames++
            }
        }
        return out.toByteArray() to frames
    }

    private class FakePort(private val stream: ByteArray, private val chunk: Int) {
        val calls = ArrayList<String>()
        val writes = ArrayList<ByteArray>()
        var params: List<Any?> = emptyList()
        var maxReadTimeout = 0
        private var at = 0

        val port: UsbSerialPort = Proxy.newProxyInstance(
            UsbSerialPort::class.java.classLoader, arrayOf(UsbSerialPort::class.java),
        ) { _, method, args ->
            calls.add(method.name)
            when (method.name) {
                "setParameters" -> { params = args.toList(); null }
                "write" -> { writes.add((args[0] as ByteArray).copyOf()); null }
                "read" -> {
                    val buffer = args[0] as ByteArray
                    maxReadTimeout = maxOf(maxReadTimeout, args[1] as Int)
                    if (at >= stream.size) throw IOException("adapter unplugged")
                    val n = minOf(chunk, buffer.size, stream.size - at)
                    System.arraycopy(stream, at, buffer, 0, n)
                    at += n
                    n
                }
                "close" -> null
                else -> throw UnsupportedOperationException(method.name)
            }
        } as UsbSerialPort
    }

    private fun pumpCapture(chunk: Int) {
        val (stream, expectedFrames) = captureAsAdapterStream()
        val statuses = ArrayList<String>()
        val source = UsbCanSource(RuntimeEnvironment.getApplication()) { statuses.add(it) }
        source.running = true
        val state = DashState()
        val fake = FakePort(stream, chunk)
        val started = System.nanoTime()
        try {
            source.pump(fake.port) { id, data, len -> HaltechDecoder.decode(id, data, len, state, 1) }
            fail("pump should end with the unplug error")
        } catch (e: Exception) {
            val cause = if (e is InvocationTargetException) e.targetException else e
            assertTrue("unexpected $cause", generateSequence(cause) { it.cause }.any { it is IOException })
        }
        val seconds = (System.nanoTime() - started) / 1e9
        println("chunk=$chunk: $expectedFrames frames in %.3f s = %.0f frames/s".format(seconds, expectedFrames / seconds))

        // Serial setup: 2,000,000 baud 8N1.
        assertEquals(listOf<Any?>(2_000_000, 8, UsbSerialPort.STOPBITS_1, UsbSerialPort.PARITY_NONE), fake.params)
        // Listen-only: the one and only write is the adapter setup command (1 Mbit, standard, normal).
        assertEquals(1, fake.writes.size)
        assertArrayEquals(
            byteArrayOf(0xAA.toByte(), 0x55, 0x12, 0x01, 0x01, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0x01, 0, 0, 0, 0, 0x15),
            fake.writes[0],
        )
        // Call order, and the port is closed after the failure.
        assertEquals("setParameters", fake.calls[0])
        assertEquals("write", fake.calls[1])
        assertEquals("close", fake.calls.last())
        assertEquals(1, fake.calls.count { it == "write" })
        assertTrue("read timeout must be finite and short so stop() works", fake.maxReadTimeout in 1..1000)
        // Every frame arrived and the status went WAITING FOR ECU -> LIVE exactly once each.
        assertEquals(expectedFrames.toLong(), state.frames())
        assertEquals(listOf("WAITING FOR ECU", "LIVE"), statuses)
        // Last values in the capture are the hot-idle numbers.
        val v = DoubleArray(Channel.COUNT)
        state.snapshot(v, LongArray(Channel.COUNT))
        assertEquals(917.0, v[Channel.RPM.ordinal], 60.0)
        assertEquals(36.1, v[Channel.FUEL_PSI.ordinal], 1.5)
        assertEquals(45.4, v[Channel.FUEL_DIFF_PSI.ordinal], 1.0)
        assertEquals(176.0, v[Channel.COOLANT_F.ordinal], 3.0)
    }

    /** CH340 hands data over in 32-byte USB packets, so frames always straddle reads. */
    @Test fun pumpsCaptureIn32ByteReads() = pumpCapture(32)

    @Test fun pumpsCaptureInFullBufferReads() = pumpCapture(4096)

    @Test fun pumpsCaptureOneByteAtATime() = pumpCapture(1)

    @Test
    fun stoppedSourceDoesNotReportOrRead() {
        val statuses = ArrayList<String>()
        val source = UsbCanSource(RuntimeEnvironment.getApplication()) { statuses.add(it) }
        val fake = FakePort(ByteArray(0), 32)
        source.pump(fake.port) { _, _, _ -> fail("no frames expected") } // running is false
        assertEquals(emptyList<String>(), statuses)
        assertEquals(0, fake.calls.count { it == "read" })
        assertEquals("close", fake.calls.last())
    }
}
