package com.z32.dash.data

import com.z32.dash.core.WaveshareParser

/** Anything that produces CAN frames: the USB adapter, the demo generator, or a replayed capture. */
interface CanSource {
    fun start(sink: WaveshareParser.Listener)
    fun stop()
}
