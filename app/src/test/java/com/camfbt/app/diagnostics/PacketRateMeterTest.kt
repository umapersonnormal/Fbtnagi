package com.camfbt.app.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Test

/** Testes do medidor de frequência (Hz). */
class PacketRateMeterTest {

    private val second = 1_000_000_000L

    @Test
    fun steady30Hz() {
        val meter = PacketRateMeter()
        val period = second / 30
        var t = 10 * second
        repeat(61) { meter.record("/a", t); t += period }
        assertEquals(30.0, meter.rateHz("/a", t - period), 0.5)
    }

    @Test
    fun dropsToZeroWhenPacketsStop() {
        val meter = PacketRateMeter()
        var t = 0L
        repeat(30) { meter.record("/a", t); t += second / 30 }
        assertEquals(0.0, meter.rateHz("/a", t + 3 * second), 0.0)
    }

    @Test
    fun singlePacketHasZeroRateButCounts() {
        val meter = PacketRateMeter()
        meter.record("/a", 5 * second)
        val snap = meter.snapshot(5 * second)
        assertEquals(1, snap.size)
        assertEquals(1L, snap[0].total)
        assertEquals(0.0, snap[0].hz, 0.0)
    }

    @Test
    fun separateAddresses() {
        val meter = PacketRateMeter()
        var t = 0L
        repeat(21) {
            meter.record("/pos", t)
            if (it % 2 == 0) meter.record("/rot", t)
            t += second / 20
        }
        val now = t - second / 20
        assertEquals(20.0, meter.rateHz("/pos", now), 0.5)
        assertEquals(10.0, meter.rateHz("/rot", now), 0.5)
        assertEquals(listOf("/pos", "/rot"), meter.snapshot(now).map { it.address })
    }
}
