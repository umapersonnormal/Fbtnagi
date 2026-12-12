package com.camfbt.app.osc

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** Testes da montagem e leitura de pacotes OSC. */
class OscMessageTest {

    private fun bytes(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }

    /** Exemplo clássico da especificação OSC 1.0: "/oscillator/4/frequency" com 440.0. */
    @Test
    fun encode_matchesOscSpecExample() {
        val msg = OscMessage("/oscillator/4/frequency", listOf(440.0f))
        val expected = "/oscillator/4/frequency".toByteArray() + bytes(0) + // 23 + 1 = 24
            ",f".toByteArray() + bytes(0, 0) + // 4
            bytes(0x43, 0xDC, 0x00, 0x00) // 440.0f em big-endian
        assertArrayEquals(expected, msg.encode())
    }

    /** Pacote do VRChat: 3 floats, total 52 bytes, valores conferidos byte a byte. */
    @Test
    fun encode_vrchatTrackerPosition() {
        val msg = OscMessage.vector3(VrcOsc.trackerPosition(1), 0.1f, 1.0f, -0.25f)
        val data = msg.encode()
        assertEquals(",fff", msg.typeTags)
        assertEquals(52, data.size)
        // "/tracking/trackers/1/position" tem 29 letras -> 32 bytes com o preenchimento
        assertArrayEquals("/tracking/trackers/1/position".toByteArray() + bytes(0, 0, 0), data.copyOfRange(0, 32))
        assertArrayEquals(",fff".toByteArray() + bytes(0, 0, 0, 0), data.copyOfRange(32, 40))
        assertArrayEquals(bytes(0x3D, 0xCC, 0xCC, 0xCD), data.copyOfRange(40, 44)) // 0.1f
        assertArrayEquals(bytes(0x3F, 0x80, 0x00, 0x00), data.copyOfRange(44, 48)) // 1.0f
        assertArrayEquals(bytes(0xBE, 0x80, 0x00, 0x00), data.copyOfRange(48, 52)) // -0.25f
    }

    /** Texto com tamanho múltiplo de 4 precisa de 4 zeros (sempre há terminador). */
    @Test
    fun encode_stringMultipleOfFourGetsFourZeros() {
        val data = OscMessage("/abc", emptyList()).encode()
        assertArrayEquals("/abc".toByteArray() + bytes(0, 0, 0, 0) + ",".toByteArray() + bytes(0, 0, 0), data)
    }

    @Test
    fun decode_roundTripAllTypes() {
        val original = OscMessage("/teste/tipos", listOf(1.5f, -42, "olá", 0f))
        val decoded = OscMessage.decode(original.encode())
        assertEquals(original, decoded)
        assertEquals(",fisf", decoded.typeTags)
    }

    @Test
    fun decode_headAddresses() {
        val m = OscMessage.vector3(VrcOsc.HEAD_ROTATION, 0f, 90f, 0f)
        assertEquals(m, OscMessage.decode(m.encode()))
    }

    @Test
    fun decode_rejectsTruncatedFloat() {
        val good = OscMessage.vector3("/a", 1f, 2f, 3f).encode()
        val cut = good.copyOf(good.size - 4)
        assertThrows(OscFormatException::class.java) { OscMessage.decode(cut) }
    }

    @Test
    fun decode_rejectsMissingComma() {
        val data = "/a".toByteArray() + bytes(0, 0) + "fff".toByteArray() + bytes(0) + ByteArray(12)
        assertThrows(OscFormatException::class.java) { OscMessage.decode(data) }
    }

    @Test
    fun decode_rejectsMissingTerminator() {
        assertThrows(OscFormatException::class.java) { OscMessage.decode("/abc".toByteArray()) }
    }

    @Test
    fun decode_rejectsBundle() {
        val data = "#bundle".toByteArray() + bytes(0) + ByteArray(8)
        assertThrows(OscFormatException::class.java) { OscMessage.decode(data) }
    }

    @Test
    fun decode_rejectsLengthNotMultipleOfFour() {
        assertThrows(OscFormatException::class.java) { OscMessage.decode(ByteArray(5)) }
    }

    @Test
    fun constructor_rejectsBadAddress() {
        assertThrows(IllegalArgumentException::class.java) { OscMessage("sem/barra", emptyList()) }
    }

    @Test
    fun vrcAddresses_followDocumentation() {
        assertEquals("/tracking/trackers/1/position", VrcOsc.trackerPosition(1))
        assertEquals("/tracking/trackers/8/rotation", VrcOsc.trackerRotation(8))
        assertEquals("/tracking/trackers/head/position", VrcOsc.HEAD_POSITION)
        assertEquals(9000, VrcOsc.DEFAULT_PORT)
        assertThrows(IllegalArgumentException::class.java) { VrcOsc.trackerPosition(0) }
        assertThrows(IllegalArgumentException::class.java) { VrcOsc.trackerRotation(9) }
    }
}
