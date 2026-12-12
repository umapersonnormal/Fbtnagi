package com.camfbt.app.calibration

import android.content.Context
import androidx.core.content.edit
import com.camfbt.app.math3d.CoordinateConversion
import com.camfbt.app.math3d.Quat
import com.camfbt.app.math3d.Vec3

/**
 * Calibração do espaço: como transformar o "espaço da câmera" no espaço do VRChat.
 *
 * @property cameraToWorld rotação câmera -> mundo (corrige inclinação do celular e define a "frente").
 * @property scale fator de escala (sua altura real / altura medida pela câmera).
 * @property originCam posição do quadril no espaço da câmera na hora da calibração (origem do espaço).
 * @property floorOffset altura do quadril acima do chão (usada se a trava no chão estiver desligada).
 * @property measuredHeightM altura medida pela câmera (antes da escala), só informativa.
 * @property calibrated false = valores padrão (sem calibrar).
 * @property timestampMs quando foi calibrado.
 */
data class Calibration(
    val cameraToWorld: Quat = CoordinateConversion.DEFAULT_CAMERA_TO_WORLD,
    val scale: Float = 1f,
    val originCam: Vec3 = Vec3.ZERO,
    val floorOffset: Float = 0.95f,
    val measuredHeightM: Float = 0f,
    val calibrated: Boolean = false,
    val timestampMs: Long = 0L,
) {
    /** Leva um ponto do espaço da câmera (padrão Unity, relativo ao quadril) para o espaço do VRChat (sem o chão). */
    fun toWorld(camPoint: Vec3): Vec3 = (cameraToWorld * camPoint) * scale

    companion object {
        val DEFAULT = Calibration()
    }
}

/** Salva/carrega a calibração no próprio celular. */
class CalibrationStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("camfbt_calibration", Context.MODE_PRIVATE)

    fun load(): Calibration {
        if (!prefs.getBoolean("calibrated", false)) return Calibration.DEFAULT
        return Calibration(
            cameraToWorld = Quat(
                prefs.getFloat("qx", 0f), prefs.getFloat("qy", 0f),
                prefs.getFloat("qz", 0f), prefs.getFloat("qw", 1f),
            ).normalized(),
            scale = prefs.getFloat("scale", 1f),
            originCam = Vec3(prefs.getFloat("ox", 0f), prefs.getFloat("oy", 0f), prefs.getFloat("oz", 0f)),
            floorOffset = prefs.getFloat("floor", 0.95f),
            measuredHeightM = prefs.getFloat("measured", 0f),
            calibrated = true,
            timestampMs = prefs.getLong("time", 0L),
        )
    }

    fun save(c: Calibration) = prefs.edit {
        putBoolean("calibrated", c.calibrated)
        putFloat("qx", c.cameraToWorld.x); putFloat("qy", c.cameraToWorld.y)
        putFloat("qz", c.cameraToWorld.z); putFloat("qw", c.cameraToWorld.w)
        putFloat("scale", c.scale)
        putFloat("ox", c.originCam.x); putFloat("oy", c.originCam.y); putFloat("oz", c.originCam.z)
        putFloat("floor", c.floorOffset)
        putFloat("measured", c.measuredHeightM)
        putLong("time", c.timestampMs)
    }

    fun clear() = prefs.edit { clear() }
}
