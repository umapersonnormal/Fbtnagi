package com.camfbt.app.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Testes da validação de IP e porta. */
class NetValidationTest {

    @Test
    fun validIps() {
        listOf("192.168.0.15", "10.0.0.1", "172.16.5.4", "0.0.0.0", "255.255.255.255", "1.2.3.4")
            .forEach { assertTrue(it, NetValidation.isValidIpv4(it)) }
    }

    @Test
    fun invalidIps() {
        listOf(
            "", "192.168.0", "192.168.0.1.5", "256.1.1.1", "192.168.01.5", "a.b.c.d",
            "192.168.0.", ".192.168.0.1", "192..168.1", "1234.1.1.1", " 192.168.0.1", "192.168.0.-1",
        ).forEach { assertFalse("'$it' deveria ser inválido", NetValidation.isValidIpv4(it)) }
    }

    @Test
    fun ports() {
        assertEquals(9000, NetValidation.parsePort("9000"))
        assertEquals(1, NetValidation.parsePort("1"))
        assertEquals(65535, NetValidation.parsePort("65535"))
        assertNull(NetValidation.parsePort("0"))
        assertNull(NetValidation.parsePort("65536"))
        assertNull(NetValidation.parsePort(""))
        assertNull(NetValidation.parsePort("90a0"))
    }

    @Test
    fun hints() {
        assertEquals(Ipv4Hint.OK, NetValidation.hintFor("192.168.1.20"))
        assertEquals(Ipv4Hint.OK, NetValidation.hintFor("10.0.0.5"))
        assertEquals(Ipv4Hint.OK, NetValidation.hintFor("172.20.10.2"))
        assertEquals(Ipv4Hint.LOOPBACK, NetValidation.hintFor("127.0.0.1"))
        assertEquals(Ipv4Hint.UNSPECIFIED, NetValidation.hintFor("0.0.0.0"))
        assertEquals(Ipv4Hint.BROADCAST, NetValidation.hintFor("255.255.255.255"))
        assertEquals(Ipv4Hint.MULTICAST, NetValidation.hintFor("239.1.1.1"))
        assertEquals(Ipv4Hint.PUBLIC, NetValidation.hintFor("8.8.8.8"))
        assertEquals(Ipv4Hint.PUBLIC, NetValidation.hintFor("172.32.0.1"))
    }
}
