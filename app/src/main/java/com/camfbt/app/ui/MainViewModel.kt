package com.camfbt.app.ui

import android.app.Application
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.camfbt.app.BuildConfig
import com.camfbt.app.config.Ipv4Hint
import com.camfbt.app.config.NetValidation
import com.camfbt.app.config.SettingsStore
import com.camfbt.app.diagnostics.AddressStats
import com.camfbt.app.diagnostics.AppLog
import com.camfbt.app.diagnostics.PacketRateMeter
import com.camfbt.app.osc.OscLoopbackReceiver
import com.camfbt.app.osc.OscMessage
import com.camfbt.app.osc.OscSender
import com.camfbt.app.osc.ReceivedOsc
import com.camfbt.app.osc.VrcOsc
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.sin

/** Situação do envio de teste ao VRChat. */
enum class SendStatus { STOPPED, SENDING, DONE, ERROR }

/** Tudo o que a tela principal mostra. */
data class MainUiState(
    val ipText: String = "",
    val portText: String = VrcOsc.DEFAULT_PORT.toString(),
    val ipValid: Boolean = false,
    val portValid: Boolean = true,
    val ipHint: Ipv4Hint? = null,
    val loopbackPort: Int? = null,
    val continuousLoopback: Boolean = false,
    val loopbackSent: Long = 0,
    val loopbackReceived: Long = 0,
    val stats: List<AddressStats> = emptyList(),
    val recent: List<ReceivedOsc> = emptyList(),
    val vrchatStatus: SendStatus = SendStatus.STOPPED,
    val vrchatSecondsLeft: Int = 0,
    val vrchatPacketsSent: Long = 0,
    val lastError: String? = null,
)

/**
 * Lógica da tela da Fase 1: teste local (loopback) e tracker de teste para o VRChat.
 * Sobrevive à rotação da tela; fecha os sockets quando o app é fechado.
 */
class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val settings = SettingsStore(app)
    private val sender = OscSender()
    private val rateMeter = PacketRateMeter()
    private val recentLock = Any()
    private val recentBuffer = ArrayDeque<ReceivedOsc>(MAX_RECENT)
    private val receivedCount = AtomicLong(0)
    private val loopbackSentCount = AtomicLong(0)

    private val receiver = OscLoopbackReceiver(
        onPacket = ::onLoopbackPacket,
        onError = { AppLog.w(TAG, it) },
    )

    private val _state = MutableStateFlow(initialState())
    val state: StateFlow<MainUiState> = _state.asStateFlow()

    private var continuousJob: Job? = null
    private var vrchatJob: Job? = null

    init {
        AppLog.i(TAG, "App aberto. Versão ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        // Atualiza a lista do loopback 4 vezes por segundo (em vez de a cada pacote) para não pesar a tela.
        viewModelScope.launch {
            while (isActive) {
                refreshLoopbackSnapshot()
                delay(250)
            }
        }
    }

    private fun initialState(): MainUiState {
        val ip = settings.targetIp
        val port = settings.targetPort.toString()
        return validated(MainUiState(ipText = ip, portText = port))
    }

    private fun validated(s: MainUiState): MainUiState {
        val ipOk = NetValidation.isValidIpv4(s.ipText)
        return s.copy(
            ipValid = ipOk,
            portValid = NetValidation.parsePort(s.portText) != null,
            ipHint = if (ipOk) NetValidation.hintFor(s.ipText) else null,
        )
    }

    // ---------- Campos de IP e porta ----------

    /** Usuário digitou no campo de IP: aceita só números e pontos (vírgula vira ponto). */
    fun onIpChange(text: String) {
        val clean = text.replace(',', '.').filter { it.isDigit() || it == '.' }.take(15)
        _state.update { validated(it.copy(ipText = clean)) }
        if (NetValidation.isValidIpv4(clean)) settings.targetIp = clean
    }

    /** Usuário digitou no campo de porta: aceita só números. */
    fun onPortChange(text: String) {
        val clean = text.filter { it.isDigit() }.take(5)
        _state.update { validated(it.copy(portText = clean)) }
        NetValidation.parsePort(clean)?.let { settings.targetPort = it }
    }

    // ---------- Teste local (loopback) ----------

    /** Abre o receptor interno se ainda não estiver aberto. Devolve a porta ou null se falhar. */
    private suspend fun ensureReceiver(): Int? = withContext(sender.dispatcher) {
        try {
            val already = receiver.port
            val port = receiver.start()
            if (already == null) AppLog.i(TAG, "Receptor interno aberto em 127.0.0.1:$port")
            _state.update { it.copy(loopbackPort = port) }
            port
        } catch (e: IOException) {
            AppLog.e(TAG, "Não consegui abrir o receptor interno", e)
            null
        }
    }

    /** Envia UM pacote OSC conhecido para o receptor interno. */
    fun sendOneLoopback() {
        viewModelScope.launch {
            val port = ensureReceiver() ?: return@launch
            val msg = OscMessage.vector3(VrcOsc.trackerPosition(1), 0.1f, 1.0f, -0.25f)
            try {
                sender.send(InetSocketAddress(InetAddress.getLoopbackAddress(), port), listOf(msg))
                loopbackSentCount.incrementAndGet()
                AppLog.i(
                    TAG,
                    "Loopback: enviado ${msg.address} ${msg.typeTags} [${msg.argsToDisplay()}] (${msg.encode().size} bytes)",
                )
            } catch (e: IOException) {
                AppLog.e(TAG, "Loopback: falha ao enviar", e)
            }
        }
    }

    /** Liga/desliga o envio contínuo a 30 Hz (posição + rotação do tracker 1, valores mudando). */
    fun toggleContinuousLoopback() {
        if (continuousJob?.isActive == true) {
            continuousJob?.cancel()
            return
        }
        continuousJob = viewModelScope.launch(sender.dispatcher) {
            val port = ensureReceiver() ?: return@launch
            val target = InetSocketAddress(InetAddress.getLoopbackAddress(), port)
            _state.update { it.copy(continuousLoopback = true) }
            AppLog.i(TAG, "Loopback: envio contínuo a $RATE_HZ Hz iniciado")
            val start = System.nanoTime()
            var next = start
            try {
                while (isActive) {
                    val t = (System.nanoTime() - start) / 1e9
                    val wave = sin(2 * PI * 0.5 * t) // vai e volta a cada 2 s
                    val pos = OscMessage.vector3(VrcOsc.trackerPosition(1), (0.2 * wave).toFloat(), 1.0f, 0f)
                    val rot = OscMessage.vector3(VrcOsc.trackerRotation(1), 0f, (30 * wave).toFloat(), 0f)
                    sender.sendBlocking(target, listOf(pos, rot))
                    loopbackSentCount.addAndGet(2)
                    next += PERIOD_NANOS
                    val waitMs = (next - System.nanoTime()) / 1_000_000
                    if (waitMs > 0) delay(waitMs) else next = System.nanoTime()
                }
            } catch (e: IOException) {
                AppLog.e(TAG, "Loopback: falha no envio contínuo", e)
            } finally {
                _state.update { it.copy(continuousLoopback = false) }
                AppLog.i(TAG, "Loopback: envio contínuo parado")
            }
        }
    }

    /** Limpa a lista e os contadores do loopback. */
    fun clearLoopback() {
        rateMeter.clear()
        synchronized(recentLock) { recentBuffer.clear() }
        receivedCount.set(0)
        loopbackSentCount.set(0)
        refreshLoopbackSnapshot()
    }

    private fun onLoopbackPacket(p: ReceivedOsc) {
        rateMeter.record(p.message.address, p.timestampNanos)
        receivedCount.incrementAndGet()
        synchronized(recentLock) {
            if (recentBuffer.size >= MAX_RECENT) recentBuffer.removeLast()
            recentBuffer.addFirst(p)
        }
        if (continuousJob?.isActive != true) {
            AppLog.i(
                TAG,
                "Loopback: recebido ${p.message.address} ${p.message.typeTags} [${p.message.argsToDisplay()}] (${p.sizeBytes} bytes)",
            )
        }
    }

    private fun refreshLoopbackSnapshot() {
        if (_state.value.loopbackPort == null) return
        val now = System.nanoTime()
        val stats = rateMeter.snapshot(now)
        val recent = synchronized(recentLock) { recentBuffer.toList() }
        _state.update {
            it.copy(
                stats = stats,
                recent = recent,
                loopbackSent = loopbackSentCount.get(),
                loopbackReceived = receivedCount.get(),
            )
        }
    }

    // ---------- Tracker de teste para o VRChat ----------

    /**
     * Envia o tracker 1 parado (posição 0, 1, 0 m e rotação 0, 0, 0 graus) por 10 s a 30 Hz
     * para o IP/porta digitados. Serve para ver se o VRChat do Quest recebe os trackers.
     */
    fun sendVrchatTest() {
        val s = _state.value
        val port = NetValidation.parsePort(s.portText)
        if (!s.ipValid || port == null) {
            AppLog.w(TAG, "VRChat: IP ou porta inválidos (IP='${s.ipText}', porta='${s.portText}')")
            return
        }
        if (vrchatJob?.isActive == true) return
        val ip = s.ipText
        settings.targetIp = ip
        settings.targetPort = port

        vrchatJob = viewModelScope.launch(sender.dispatcher) {
            _state.update {
                it.copy(
                    vrchatStatus = SendStatus.SENDING,
                    vrchatSecondsLeft = TEST_SECONDS,
                    vrchatPacketsSent = 0,
                    lastError = null,
                )
            }
            AppLog.i(TAG, "VRChat: enviando tracker 1 para $ip:$port por $TEST_SECONDS s a $RATE_HZ Hz")
            val pos = OscMessage.vector3(VrcOsc.trackerPosition(1), 0f, 1f, 0f)
            val rot = OscMessage.vector3(VrcOsc.trackerRotation(1), 0f, 0f, 0f)
            var sent = 0L
            var iteration = 0
            val durationNanos = TEST_SECONDS * 1_000_000_000L
            try {
                val target = InetSocketAddress(InetAddress.getByName(ip), port)
                val start = System.nanoTime()
                var next = start
                while (isActive) {
                    val elapsed = System.nanoTime() - start
                    if (elapsed >= durationNanos) break
                    sender.sendBlocking(target, listOf(pos, rot))
                    sent += 2
                    if (iteration++ % 10 == 0) {
                        val left = ceil((durationNanos - elapsed) / 1e9).toInt()
                        _state.update { it.copy(vrchatSecondsLeft = left, vrchatPacketsSent = sent) }
                    }
                    next += PERIOD_NANOS
                    val waitMs = (next - System.nanoTime()) / 1_000_000
                    if (waitMs > 0) delay(waitMs) else next = System.nanoTime()
                }
                _state.update {
                    it.copy(vrchatStatus = SendStatus.DONE, vrchatSecondsLeft = 0, vrchatPacketsSent = sent)
                }
                AppLog.i(TAG, "VRChat: teste concluído, $sent pacotes enviados")
            } catch (e: IOException) {
                val reason = e.message ?: e::class.java.simpleName
                _state.update {
                    it.copy(vrchatStatus = SendStatus.ERROR, lastError = reason, vrchatPacketsSent = sent)
                }
                AppLog.e(TAG, "VRChat: falha ao enviar para $ip:$port depois de $sent pacotes", e)
            } catch (e: CancellationException) {
                _state.update {
                    it.copy(vrchatStatus = SendStatus.STOPPED, vrchatSecondsLeft = 0, vrchatPacketsSent = sent)
                }
                AppLog.i(TAG, "VRChat: teste interrompido pelo usuário ($sent pacotes)")
                throw e
            }
        }
    }

    /** Para o envio de teste ao VRChat. */
    fun stopVrchatTest() {
        vrchatJob?.cancel()
    }

    // ---------- Logs ----------

    /** Texto dos logs com informações do aparelho, para colar na conversa. */
    fun exportLogs(): String = AppLog.exportText(
        "CamFBT ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) | " +
            "${Build.MANUFACTURER} ${Build.MODEL} | Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) | " +
            "enviados=${sender.packetsSent} pacotes/${sender.bytesSent} bytes",
    )

    override fun onCleared() {
        continuousJob?.cancel()
        vrchatJob?.cancel()
        receiver.close()
        sender.close()
    }

    private companion object {
        const val TAG = "Fase1"
        const val MAX_RECENT = 30
        const val RATE_HZ = 30
        const val PERIOD_NANOS = 1_000_000_000L / RATE_HZ
        const val TEST_SECONDS = 10
    }
}
