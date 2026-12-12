package com.camfbt.app.osc

import java.io.Closeable
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketException

/** Um pacote OSC recebido pelo receptor interno. */
data class ReceivedOsc(
    /** Momento da chegada (System.nanoTime). */
    val timestampNanos: Long,
    /** Mensagem decodificada. */
    val message: OscMessage,
    /** Tamanho do pacote em bytes. */
    val sizeBytes: Int,
)

/**
 * Receptor UDP interno em 127.0.0.1 (só o próprio celular alcança).
 * Usado no "Teste local (loopback)" para conferir se os pacotes OSC estão bem formados.
 *
 * @param onPacket chamado na thread do receptor para cada pacote válido.
 * @param onError chamado quando chega um pacote inválido ou há erro de rede.
 */
class OscLoopbackReceiver(
    private val onPacket: (ReceivedOsc) -> Unit,
    private val onError: (String) -> Unit,
) : Closeable {

    @Volatile
    private var socket: DatagramSocket? = null
    private var thread: Thread? = null

    /** Porta em que o receptor está ouvindo, ou null se parado. */
    val port: Int? get() = socket?.localPort

    /**
     * Abre o receptor numa porta livre escolhida pelo sistema (porta 0 = "qualquer livre").
     * @return a porta aberta.
     */
    @Synchronized
    @Throws(IOException::class)
    fun start(): Int {
        socket?.let { return it.localPort }
        val s = DatagramSocket(InetSocketAddress(InetAddress.getLoopbackAddress(), 0))
        socket = s
        thread = Thread({ receiveLoop(s) }, "osc-loopback").apply {
            isDaemon = true
            start()
        }
        return s.localPort
    }

    private fun receiveLoop(s: DatagramSocket) {
        val buffer = ByteArray(4096)
        val packet = DatagramPacket(buffer, buffer.size)
        while (!s.isClosed) {
            try {
                packet.length = buffer.size
                s.receive(packet) // fica esperando até chegar um pacote
                val now = System.nanoTime()
                try {
                    val msg = OscMessage.decode(packet.data, packet.length)
                    onPacket(ReceivedOsc(now, msg, packet.length))
                } catch (e: OscFormatException) {
                    onError("Pacote OSC inválido (${packet.length} bytes): ${e.message}")
                }
            } catch (_: SocketException) {
                break // socket fechado pelo close(): fim normal
            } catch (e: IOException) {
                onError("Erro no receptor: ${e.message}")
            }
        }
    }

    @Synchronized
    override fun close() {
        socket?.close()
        socket = null
        thread?.join(500)
        thread = null
    }
}
