package com.camfbt.app.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.SocketException

/** O erro do Android 17 sem a permissão de rede local é reconhecido (para mostrar o aviso certo). */
class LocalNetworkBlockTest {

    @Test
    fun recognizesEpermFromUserScreenshot() {
        // Mensagem exata que apareceu no Galaxy S24 FE (Android 17).
        val e = SocketException("sendto failed: EPERM (Operation not permitted)")
        assertTrue(TrackingEngine.isLocalNetworkBlock(e))
    }

    @Test
    fun recognizesEpermInCause() {
        val e = IOException("falha", RuntimeException("sendto failed: EPERM (Operation not permitted)"))
        assertTrue(TrackingEngine.isLocalNetworkBlock(e))
    }

    @Test
    fun otherNetworkErrorsAreNotLocalNetworkBlock() {
        assertFalse(TrackingEngine.isLocalNetworkBlock(SocketException("sendto failed: ENETUNREACH (Network is unreachable)")))
        assertFalse(TrackingEngine.isLocalNetworkBlock(IOException()))
    }
}
