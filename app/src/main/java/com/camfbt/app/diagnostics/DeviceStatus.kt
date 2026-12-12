package com.camfbt.app.diagnostics

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat

/** Bateria e temperatura do celular (sem permissão nenhuma: usa o aviso "fixo" de bateria do Android). */
data class DeviceSnapshot(
    val batteryPercent: Int,
    val batteryTempC: Float,
    val charging: Boolean,
    /** Estado térmico do Android: 0 = normal ... 6 = desligando (ver PowerManager.THERMAL_STATUS_*). */
    val thermalStatus: Int,
)

object DeviceStatus {

    fun read(context: Context): DeviceSnapshot {
        val intent: Intent? = ContextCompat.registerReceiver(
            context.applicationContext,
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val temp = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val pct = if (level >= 0 && scale > 0) level * 100 / scale else -1
        val thermal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            (context.getSystemService(Context.POWER_SERVICE) as PowerManager).currentThermalStatus
        } else {
            0
        }
        return DeviceSnapshot(
            batteryPercent = pct,
            batteryTempC = temp / 10f,
            charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL,
            thermalStatus = thermal,
        )
    }
}
