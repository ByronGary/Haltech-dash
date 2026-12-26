package com.z32.dash.data

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import com.hoho.android.usbserial.driver.UsbSerialPort
import com.hoho.android.usbserial.driver.UsbSerialProber
import com.z32.dash.core.WaveshareParser
import kotlin.concurrent.thread

/**
 * Reads the Waveshare USB-CAN-A (CH340 serial at 2,000,000 baud). The app only ever reads
 * CAN frames; the single write is the adapter's own setup command.
 * Reconnects by itself if the adapter is unplugged or the head unit sleeps.
 */
class UsbCanSource(
    private val context: Context,
    private val onStatus: (String) -> Unit,
) : CanSource {

    @Volatile internal var running = false
    private var worker: Thread? = null
    private var permissionAskedFor: String? = null

    override fun start(sink: WaveshareParser.Listener) {
        running = true
        worker = thread(name = "can-usb") {
            while (running) {
                try {
                    runOnce(sink)
                } catch (e: Exception) {
                    report("USB ERROR")
                }
                try {
                    if (running) Thread.sleep(1000)
                } catch (e: InterruptedException) {
                    return@thread
                }
            }
        }
    }

    override fun stop() {
        running = false
        worker?.interrupt()
        worker = null
    }

    /** A source that has been stopped must not overwrite the next source's status. */
    private fun report(text: String) {
        if (running) onStatus(text)
    }

    private fun findAdapter(manager: UsbManager): UsbDevice? =
        manager.deviceList.values.firstOrNull { it.vendorId == VENDOR_ID && it.productId == PRODUCT_ID }

    private fun runOnce(sink: WaveshareParser.Listener) {
        val manager = context.getSystemService(Context.USB_SERVICE) as UsbManager
        val device = findAdapter(manager)
        if (device == null) {
            permissionAskedFor = null
            report("NO ADAPTER")
            return
        }
        if (!manager.hasPermission(device)) {
            report("ALLOW USB")
            if (permissionAskedFor != device.deviceName) {
                permissionAskedFor = device.deviceName
                val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                val intent = Intent(ACTION_USB_PERMISSION).setPackage(context.packageName)
                manager.requestPermission(device, PendingIntent.getBroadcast(context, 0, intent, flags))
            }
            return
        }
        val driver = UsbSerialProber.getDefaultProber().probeDevice(device)
        val connection = manager.openDevice(device)
        if (driver == null || connection == null) {
            report("USB ERROR")
            return
        }
        val port = driver.ports[0]
        port.open(connection)
        pump(port, sink)
    }

    /**
     * Sets up an open port, then reads frames until stopped or the port fails. Always
     * closes the port. Separate from runOnce so tests can drive it with a fake port.
     */
    internal fun pump(port: UsbSerialPort, sink: WaveshareParser.Listener) {
        try {
            port.setParameters(SERIAL_BAUD, 8, UsbSerialPort.STOPBITS_1, UsbSerialPort.PARITY_NONE)
            port.write(WaveshareParser.configCommand1Mbit(SILENT_MODE), 500)
            report("WAITING FOR ECU")
            val parser = WaveshareParser()
            val buffer = ByteArray(4096)
            var live = false
            val liveSink = WaveshareParser.Listener { id, data, len ->
                if (!live) {
                    live = true
                    report("LIVE")
                }
                sink.onFrame(id, data, len)
            }
            while (running) {
                val n = port.read(buffer, 200)
                if (n > 0) parser.feed(buffer, n, liveSink)
            }
        } finally {
            try {
                port.close()
            } catch (e: Exception) {
            }
        }
    }

    companion object {
        const val VENDOR_ID = 0x1A86
        const val PRODUCT_ID = 0x7523
        const val SERIAL_BAUD = 2_000_000
        /** false = normal mode, the same way the adapter ran under RealDash. */
        const val SILENT_MODE = false
        const val ACTION_USB_PERMISSION = "com.z32.dash.USB_PERMISSION"
    }
}
