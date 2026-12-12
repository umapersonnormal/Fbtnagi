package com.camfbt.app.config

import android.content.Context
import androidx.core.content.edit
import com.camfbt.app.osc.VrcOsc

/**
 * Guarda as configurações no próprio celular (SharedPreferences).
 * Fica salvo mesmo fechando o app. Nada vai para a nuvem (backup desligado no manifesto).
 */
class SettingsStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("camfbt_settings", Context.MODE_PRIVATE)

    /** Último IP digitado do Quest/PC. */
    var targetIp: String
        get() = prefs.getString(KEY_IP, "") ?: ""
        set(value) = prefs.edit { putString(KEY_IP, value) }

    /** Última porta digitada (padrão 9000). */
    var targetPort: Int
        get() = prefs.getInt(KEY_PORT, VrcOsc.DEFAULT_PORT)
        set(value) = prefs.edit { putInt(KEY_PORT, value) }

    private companion object {
        const val KEY_IP = "target_ip"
        const val KEY_PORT = "target_port"
    }
}
