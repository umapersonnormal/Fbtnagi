package com.camfbt.app.osc

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Testes com UDP de verdade em 127.0.0.1 (localhost). */
class OscUdpLoopbackTest {

    private val loopback: InetAddress = InetAddress.getLoopbackAddress()

    /** Envia com o OscSender e recebe com um socket UDP "cru": os bytes têm que ser idênticos. */
    @Test
    fun sender_deliversExactBytesToRawUdpSocket() {
        DatagramSocket(InetSocketAddress(loopback, 0)).use { rx ->
            rx.soTimeout = 2000
            val msg = OscMessage.vector3(VrcOsc.trackerPosition(1), 0.1f, 1.0f, -0.25f)
            OscSender().use { tx ->
                tx.sendBlocking(InetSocketAddress(loopback, rx.localPort), listOf(msg))
                assertEquals(1L, tx.packetsSent)
            }
            val buf = ByteArray(1024)
            val packet = DatagramPacket(buf, buf.size)
            rx.receive(packet)
            assertArrayEquals(msg.encode(), buf.copyOf(packet.length))
            assertEquals(msg, OscMessage.decode(buf, packet.length))
        }
    }

    /** O receptor interno do app recebe e decodifica posição e rotação. */
    @Test
    fun loopbackReceiver_decodesPackets() {
        val received = Collections.synchronizedList(mutableListOf<ReceivedOsc>())
        val errors = Collections.synchronizedList(mutableListOf<String>())
        val latch = CountDownLatch(2)
        OscLoopbackReceiver(
            onPacket = { received += it; latch.countDown() },
            onError = { errors += it },
        ).use { rx ->
            val port = rx.start()
            assertTrue(port > 0)
            val pos = OscMessage.vector3(VrcOsc.trackerPosition(3), 0.25f, 0.05f, -0.1f)
            val rot = OscMessage.vector3(VrcOsc.trackerRotation(3), 10f, 20f, 30f)
            OscSender().use { tx -> tx.sendBlocking(InetSocketAddress(loopback, port), listOf(pos, rot)) }
            assertTrue("pacotes não chegaram em 2 s", latch.await(2, TimeUnit.SECONDS))
            assertEquals(listOf(pos, rot), received.map { it.message })
            assertEquals(52, received[0].sizeBytes)
            assertTrue(errors.isEmpty())
        }
    }

    /** Lixo que chega no receptor vira erro, sem derrubar o receptor. */
    @Test
    fun loopbackReceiver_reportsInvalidPacketAndKeepsRunning() {
        val errors = Collections.synchronizedList(mutableListOf<String>())
        val ok = CountDownLatch(1)
        val bad = CountDownLatch(1)
        OscLoopbackReceiver(
            onPacket = { ok.countDown() },
            onError = { errors += it; bad.countDown() },
        ).use { rx ->
            val port = rx.start()
            DatagramSocket().use { raw ->
                val junk = byteArrayOf(1, 2, 3)
                raw.send(DatagramPacket(junk, junk.size, InetSocketAddress(loopback, port)))
            }
            assertTrue(bad.await(2, TimeUnit.SECONDS))
            OscSender().use { tx ->
                tx.sendBlocking(InetSocketAddress(loopback, port), listOf(OscMessage.vector3("/ok", 1f, 2f, 3f)))
            }
            assertTrue(ok.await(2, TimeUnit.SECONDS))
            assertEquals(1, errors.size)
        }
    }
}
