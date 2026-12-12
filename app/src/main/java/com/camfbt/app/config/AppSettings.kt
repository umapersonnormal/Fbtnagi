package com.camfbt.app.config

import com.camfbt.app.pose.SimMotion
import com.camfbt.app.trackers.TrackerId

/** Câmera frontal ou traseira. */
enum class CameraFacing { FRONT, BACK }

/** Resolução pedida à câmera (o celular escolhe a mais próxima que tiver). */
enum class CameraResolution(val width: Int, val height: Int) {
    LOW(480, 360),
    MEDIUM(640, 480),
    HIGH(1280, 960),
}

/** Modelo de IA do MediaPipe: lite (rápido), full (equilibrado), heavy (preciso e pesado). */
enum class PoseModel(val assetName: String) {
    LITE("pose_landmarker_lite.task"),
    FULL("pose_landmarker_full.task"),
    HEAVY("pose_landmarker_heavy.task"),
}

/** De onde vem o movimento. */
enum class DataSource { CAMERA, SIMULATION }

/** Para onde vão os pacotes OSC. */
enum class Destination { VRCHAT, LOOPBACK }

/** Idioma do app. */
enum class AppLanguage(val tag: String) { SYSTEM(""), PT_BR("pt-BR"), EN("en") }

/**
 * Parâmetros de suavização e estabilidade.
 * One Euro: min_cutoff = quanto suaviza parado (menor = mais suave, mais atraso);
 * beta = quanto "solta" a suavização em movimento rápido (maior = responde mais rápido).
 */
data class FilterSettings(
    val posMinCutoff: Float = 1.0f,
    val posBeta: Float = 0.8f,
    val rotMinCutoff: Float = 1.2f,
    val rotBeta: Float = 0.4f,
    val deadzoneMm: Float = 4f,
    val deadzoneDeg: Float = 1.0f,
    val maxSpeedMps: Float = 6f,
    val predictionMs: Float = 25f,
) {
    companion object {
        val SMOOTH = FilterSettings(0.5f, 0.4f, 0.6f, 0.2f, 6f, 1.5f, 5f, 35f)
        val BALANCED = FilterSettings()
        val RESPONSIVE = FilterSettings(2.0f, 1.5f, 2.5f, 0.8f, 2f, 0.5f, 8f, 15f)
    }
}

/** Todas as configurações do app (salvas no celular por [SettingsStore]). */
data class AppSettings(
    // Conexão
    val targetIp: String = "",
    val targetPort: Int = 9000,
    val destination: Destination = Destination.VRCHAT,
    val sendRateHz: Int = 45,
    // Fonte
    val source: DataSource = DataSource.CAMERA,
    val simMotion: SimMotion = SimMotion.MIXED,
    // Câmera
    val facing: CameraFacing = CameraFacing.FRONT,
    val resolution: CameraResolution = CameraResolution.MEDIUM,
    val cameraFps: Int = 30,
    val mirrorPreview: Boolean = true,
    val swapLeftRight: Boolean = false,
    // IA
    val model: PoseModel = PoseModel.FULL,
    val useGpu: Boolean = true,
    val economyMode: Boolean = false,
    // Trackers
    val enabledTrackers: Set<TrackerId> = TrackerId.entries.filter { it.defaultEnabled }.toSet(),
    val sendHeadPosition: Boolean = true,
    val sendHeadRotationOnCalibrate: Boolean = true,
    val trackRootMotion: Boolean = false,
    val groundLock: Boolean = true,
    val visibilityThreshold: Float = 0.5f,
    // Corpo e calibração
    val userHeightM: Float = 1.68f,
    val calibrationDelaySec: Int = 5,
    val voiceCues: Boolean = true,
    val vibration: Boolean = true,
    // Suavização
    val filter: FilterSettings = FilterSettings(),
    // Interface
    val keepScreenOn: Boolean = true,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val wizardDone: Boolean = false,
) {
    /** Modelo efetivo (o modo econômico força o lite). */
    val effectiveModel: PoseModel get() = if (economyMode) PoseModel.LITE else model

    /** FPS efetivo da câmera (econômico: 20). */
    val effectiveCameraFps: Int get() = if (economyMode) minOf(cameraFps, 20) else cameraFps

    /** Resolução efetiva (econômico: baixa). */
    val effectiveResolution: CameraResolution get() = if (economyMode) CameraResolution.LOW else resolution

    /** Taxa de envio efetiva (econômico: 30 Hz). */
    val effectiveSendRateHz: Int get() = if (economyMode) 30 else sendRateHz
}
