package com.camfbt.app.osc

import com.camfbt.app.calibration.Calibration
import com.camfbt.app.config.FilterSettings
import com.camfbt.app.pose.SimulatedPose
import com.camfbt.app.trackers.SolverConfig
import com.camfbt.app.trackers.TrackerId
import com.camfbt.app.trackers.TrackerPipeline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Testes da montagem das mensagens dos trackers e do envio por UDP em localhost. */
class TrackerOscEncoderTest {

    private fun body() = TrackerPipeline().process(
        SimulatedPose.frame(SimulatedPose.BodyState(), 0L), Calibration.DEFAULT, SolverConfig(), FilterSettings(), 0L,
    )

    @Test
    fun defaultTrackers_hipAndFeetPlusHead() {
        val enabled = TrackerId.entries.filter { it.defaultEnabled }.toSet()
        val msgs = TrackerOscEncoder.encode(body(), enabled, sendHeadPosition = true, aheadSec = 0f)
        assertEquals(
            listOf(
                "/tracking/trackers/1/position", "/tracking/trackers/1/rotation",
                "/tracking/trackers/3/position", "/tracking/trackers/3/rotation",
                "/tracking/trackers/4/position", "/tracking/trackers/4/rotation",
                "/tracking/trackers/head/position",
            ),
            msgs.map { it.address },
        )
        msgs.forEach { assertEquals(",fff", it.typeTags) }
    }

    @Test
    fun allEightTrackers_neverMoreThanEight() {
        val msgs = TrackerOscEncoder.encode(body(), TrackerId.entries.toSet(), sendHeadPosition = false, aheadSec = 0f)
        assertEquals(16, msgs.size)
        val indices = msgs.map { it.address.split('/')[3].toInt() }.toSet()
        assertEquals((1..8).toSet(), indices)
    }

    @Test
    fun noTrackersEnabled_onlyHead() {
        val msgs = TrackerOscEncoder.encode(body(), emptySet(), sendHeadPosition = true, aheadSec = 0f)
        assertEquals(listOf("/tracking/trackers/head/position"), msgs.map { it.address })
    }

    @Test
    fun headYawAlign_isZeroRotation() {
        val m = TrackerOscEncoder.headYawAlignOnce()
        assertEquals("/tracking/trackers/head/rotation", m.address)
        assertEquals(listOf(0f, 0f, 0f), m.args)
    }

    /** Fim a fim: frame simulado -> mensagens -> UDP em 127.0.0.1 -> receptor -> mesmos valores. */
    @Test
    fun endToEnd_overLocalhostUdp() {
        val msgs = TrackerOscEncoder.encode(body(), TrackerId.entries.toSet(), sendHeadPosition = true, aheadSec = 0f)
        val got = Collections.synchronizedList(mutableListOf<OscMessage>())
        val latch = CountDownLatch(msgs.size)
        OscLoopbackReceiver(onPacket = { got += it.message; latch.countDown() }, onError = {}).use { rx ->
            val port = rx.start()
            OscSender().use { it.sendBlocking(InetSocketAddress(InetAddress.getLoopbackAddress(), port), msgs) }
            assertTrue(latch.await(3, TimeUnit.SECONDS))
        }
        assertEquals(msgs, got.toList())
    }
}
