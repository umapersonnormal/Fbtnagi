package com.camfbt.app.osc

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

/**
 * Envia mensagens OSC por UDP numa thread própria ("osc-sender").
 *
 * Todo acesso ao socket acontece nessa única thread, então não há disputa entre threads.
 */
class OscSender : Closeable {

    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "osc-sender").apply { isDaemon = true }
    }

    /** Dispatcher de coroutine que roda na thread de envio. */
    val dispatcher: CoroutineDispatcher = executor.asCoroutineDispatcher()

    private var socket: DatagramSocket? = null

    private val packets = AtomicLong(0)
    private val bytes = AtomicLong(0)

    /** Total de pacotes enviados desde que o app abriu. */
    val packetsSent: Long get() = packets.get()

    /** Total de bytes enviados desde que o app abriu. */
    val bytesSent: Long get() = bytes.get()

    /**
     * Envia as mensagens, uma por pacote UDP. Bloqueia: use [send] em código de coroutine.
     * Em caso de erro de rede, recria o socket na próxima tentativa.
     */
    @Throws(IOException::class)
    fun sendBlocking(target: InetSocketAddress, messages: List<OscMessage>) {
        val s = socket ?: DatagramSocket().also { socket = it }
        try {
            for (m in messages) {
                val data = m.encode()
                s.send(DatagramPacket(data, data.size, target))
                packets.incrementAndGet()
                bytes.addAndGet(data.size.toLong())
            }
        } catch (e: IOException) {
            s.close()
            socket = null
            throw e
        }
    }

    /** Versão para coroutines: troca para a thread de envio e envia. */
    suspend fun send(target: InetSocketAddress, messages: List<OscMessage>) =
        withContext(dispatcher) { sendBlocking(target, messages) }

    override fun close() {
        executor.execute {
            socket?.close()
            socket = null
        }
        executor.shutdown()
    }
}
