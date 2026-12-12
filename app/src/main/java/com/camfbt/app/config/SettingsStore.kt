package com.camfbt.app.config

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.camfbt.app.trackers.TrackerId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Guarda todas as configurações no próprio celular (SharedPreferences) e avisa a tela quando mudam.
 * Nada vai para a nuvem (backup desligado no manifesto).
 */
class SettingsStore(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext
        .getSharedPreferences("camfbt_settings", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())

    /** Configurações atuais. */
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    /** Altera e salva: `store.update { it.copy(targetPort = 9000) }`. */
    @Synchronized
    fun update(change: (AppSettings) -> AppSettings) {
        val new = change(_settings.value)
        if (new != _settings.value) {
            _settings.value = new
            save(new)
        }
    }

    /** Volta tudo ao padrão (mantém IP, porta e o assistente já visto). */
    fun resetToDefaults() = update {
        AppSettings(targetIp = it.targetIp, targetPort = it.targetPort, wizardDone = it.wizardDone)
    }

    private fun load(): AppSettings {
        val d = AppSettings()
        val p = prefs
        val df = d.filter
        return AppSettings(
            targetIp = p.getString("target_ip", d.targetIp) ?: d.targetIp,
            targetPort = p.getInt("target_port", d.targetPort),
            destination = enumOr(p.getString("destination", null), d.destination),
            sendRateHz = p.getInt("send_rate_hz", d.sendRateHz),
            source = enumOr(p.getString("source", null), d.source),
            simMotion = enumOr(p.getString("sim_motion", null), d.simMotion),
            facing = enumOr(p.getString("facing", null), d.facing),
            resolution = enumOr(p.getString("resolution", null), d.resolution),
            cameraFps = p.getInt("camera_fps", d.cameraFps),
            mirrorPreview = p.getBoolean("mirror_preview", d.mirrorPreview),
            swapLeftRight = p.getBoolean("swap_lr", d.swapLeftRight),
            model = enumOr(p.getString("model", null), d.model),
            useGpu = p.getBoolean("use_gpu", d.useGpu),
            economyMode = p.getBoolean("economy", d.economyMode),
            enabledTrackers = p.getStringSet("trackers", null)
                ?.mapNotNull { name -> TrackerId.entries.firstOrNull { it.name == name } }?.toSet()
                ?: d.enabledTrackers,
            sendHeadPosition = p.getBoolean("head_pos", d.sendHeadPosition),
            sendHeadRotationOnCalibrate = p.getBoolean("head_rot_cal", d.sendHeadRotationOnCalibrate),
            trackRootMotion = p.getBoolean("root_motion", d.trackRootMotion),
            groundLock = p.getBoolean("ground_lock", d.groundLock),
            visibilityThreshold = p.getFloat("vis_threshold", d.visibilityThreshold),
            userHeightM = p.getFloat("user_height", d.userHeightM),
            calibrationDelaySec = p.getInt("cal_delay", d.calibrationDelaySec),
            voiceCues = p.getBoolean("voice", d.voiceCues),
            vibration = p.getBoolean("vibration", d.vibration),
            filter = FilterSettings(
                posMinCutoff = p.getFloat("f_pos_min", df.posMinCutoff),
                posBeta = p.getFloat("f_pos_beta", df.posBeta),
                rotMinCutoff = p.getFloat("f_rot_min", df.rotMinCutoff),
                rotBeta = p.getFloat("f_rot_beta", df.rotBeta),
                deadzoneMm = p.getFloat("f_dz_mm", df.deadzoneMm),
                deadzoneDeg = p.getFloat("f_dz_deg", df.deadzoneDeg),
                maxSpeedMps = p.getFloat("f_max_speed", df.maxSpeedMps),
                predictionMs = p.getFloat("f_predict", df.predictionMs),
            ),
            keepScreenOn = p.getBoolean("keep_screen_on", d.keepScreenOn),
            language = enumOr(p.getString("language", null), d.language),
            wizardDone = p.getBoolean("wizard_done", d.wizardDone),
        )
    }

    private fun save(s: AppSettings) = prefs.edit {
        putString("target_ip", s.targetIp)
        putInt("target_port", s.targetPort)
        putString("destination", s.destination.name)
        putInt("send_rate_hz", s.sendRateHz)
        putString("source", s.source.name)
        putString("sim_motion", s.simMotion.name)
        putString("facing", s.facing.name)
        putString("resolution", s.resolution.name)
        putInt("camera_fps", s.cameraFps)
        putBoolean("mirror_preview", s.mirrorPreview)
        putBoolean("swap_lr", s.swapLeftRight)
        putString("model", s.model.name)
        putBoolean("use_gpu", s.useGpu)
        putBoolean("economy", s.economyMode)
        putStringSet("trackers", s.enabledTrackers.map { it.name }.toSet())
        putBoolean("head_pos", s.sendHeadPosition)
        putBoolean("head_rot_cal", s.sendHeadRotationOnCalibrate)
        putBoolean("root_motion", s.trackRootMotion)
        putBoolean("ground_lock", s.groundLock)
        putFloat("vis_threshold", s.visibilityThreshold)
        putFloat("user_height", s.userHeightM)
        putInt("cal_delay", s.calibrationDelaySec)
        putBoolean("voice", s.voiceCues)
        putBoolean("vibration", s.vibration)
        putFloat("f_pos_min", s.filter.posMinCutoff)
        putFloat("f_pos_beta", s.filter.posBeta)
        putFloat("f_rot_min", s.filter.rotMinCutoff)
        putFloat("f_rot_beta", s.filter.rotBeta)
        putFloat("f_dz_mm", s.filter.deadzoneMm)
        putFloat("f_dz_deg", s.filter.deadzoneDeg)
        putFloat("f_max_speed", s.filter.maxSpeedMps)
        putFloat("f_predict", s.filter.predictionMs)
        putBoolean("keep_screen_on", s.keepScreenOn)
        putString("language", s.language.name)
        putBoolean("wizard_done", s.wizardDone)
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        if (name == null) default else enumValues<E>().firstOrNull { it.name == name } ?: default
}
