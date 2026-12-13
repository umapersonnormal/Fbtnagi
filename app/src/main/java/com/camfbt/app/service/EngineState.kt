package com.camfbt.app.service

import android.graphics.Bitmap
import com.camfbt.app.calibration.Calibration
import com.camfbt.app.calibration.CalibrationError
import com.camfbt.app.config.DataSource
import com.camfbt.app.config.Destination
import com.camfbt.app.diagnostics.AddressStats
import com.camfbt.app.math3d.Vec3
import com.camfbt.app.osc.ReceivedOsc

/** Situação da sessão de rastreamento. */
enum class SessionStatus { STOPPED, STARTING, RUNNING, ERROR }

/** O que a tela mostra sobre a sessão. */
data class SessionState(
    val status: SessionStatus = SessionStatus.STOPPED,
    val source: DataSource? = null,
    val destination: Destination? = null,
    val target: String = "",
    /** Aviso ou erro atual (ex.: câmera ocupada), ou null. */
    val message: String? = null,
    val usingGpu: Boolean? = null,
)

/** Números ao vivo (atualizados 2 vezes por segundo). */
data class Metrics(
    val cameraFps: Float = 0f,
    val poseFps: Float = 0f,
    val inferenceMs: Float = 0f,
    /** Captura da câmera até o envio do pacote (ms). */
    val latencyMs: Float = 0f,
    val oscPacketsPerSec: Float = 0f,
    val oscPacketsTotal: Long = 0,
    val oscError: String? = null,
    /** true se o Android 17+ bloqueou o envio à rede local (falta a permissão de rede local). */
    val localNetworkBlocked: Boolean = false,
    val bodyVisible: Boolean = false,
    val avgVisibility: Float = 0f,
    val rejectedJumps: Long = 0,
    val batteryPercent: Int = -1,
    val batteryTempC: Float = 0f,
    val charging: Boolean = false,
    val thermalStatus: Int = 0,
    /** Eventos de estatística do MediaPipe descartados (prova de que nada foi enviado). */
    val telemetryDiscarded: Long = 0,
)

/** Uma imagem analisada + os pontos 2D, para desenhar o esqueleto por cima. */
class PreviewFrame(
    val bitmap: Bitmap?,
    /** 33 pontos normalizados (0..1) na imagem sem espelho, ou null se não achou pessoa. */
    val landmarks: Array<Vec3>?,
    val visibility: FloatArray?,
    val width: Int,
    val height: Int,
    val frontCamera: Boolean,
    val seq: Long,
)

/** Um ponto do gráfico de desempenho (1 por segundo). */
data class PerfSample(val tSec: Long, val cameraFps: Float, val poseFps: Float, val latencyMs: Float)

/** Etapas da calibração. */
sealed class CalibrationState {
    data object Idle : CalibrationState()
    data class Countdown(val secondsLeft: Int) : CalibrationState()
    data object Capturing : CalibrationState()
    data class Success(val calibration: Calibration) : CalibrationState()
    data class Failed(val error: CalibrationError?, val detail: String) : CalibrationState()
}

/** Situação do botão "Enviar tracker de teste". */
data class TestTrackerState(
    val running: Boolean = false,
    val secondsLeft: Int = 0,
    val packets: Long = 0,
    val error: String? = null,
    val finished: Boolean = false,
)

/** O que o receptor interno (loopback) já recebeu. */
data class LoopbackSnapshot(
    val port: Int? = null,
    val stats: List<AddressStats> = emptyList(),
    val recent: List<ReceivedOsc> = emptyList(),
    val received: Long = 0,
)
