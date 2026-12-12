package com.camfbt.app.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import com.camfbt.app.MainActivity
import com.camfbt.app.R
import com.camfbt.app.config.DataSource
import com.camfbt.app.diagnostics.AppLog

/**
 * Serviço em primeiro plano ("foreground service") com notificação fixa.
 *
 * Por que existe: sem ele, o Android pode matar o app ou parar a câmera quando a tela apaga ou você troca de app.
 * - A câmera fica presa ao ciclo de vida DESTE serviço (tipo "camera"), então continua funcionando
 *   com a tela apagada, desde que o serviço tenha sido iniciado com o app aberto (regra do Android).
 * - Trava de processador (WakeLock parcial) e de Wi-Fi de baixa latência enquanto rastreia.
 * Limitação: alguns celulares (economia de bateria agressiva) ainda podem pausar a câmera com a tela apagada;
 * por isso o app também oferece manter a tela ligada.
 */
class TrackingService : LifecycleService() {

    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        TrackingEngine.init(this)
        val s = TrackingEngine.settings.value
        val useCamera = s.source == DataSource.CAMERA
        if (useCamera && ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            TrackingEngine.reportError(getString(R.string.err_no_camera_permission))
            stopSelf()
            return START_NOT_STICKY
        }
        try {
            // Tipos de serviço: "camera" existe a partir do Android 11; "connectedDevice" do Android 10.
            val type = when {
                useCamera && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
                !useCamera && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
                else -> 0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), type)
        } catch (e: Exception) {
            TrackingEngine.reportError(getString(R.string.err_service, e.message ?: e::class.java.simpleName))
            stopSelf()
            return START_NOT_STICKY
        }
        acquireLocks()
        TrackingEngine.start(this)
        // Se a sessão nem conseguiu começar (ex.: IP inválido), não deixa a notificação presa.
        if (TrackingEngine.session.value.status == SessionStatus.ERROR) stopSelf()
        return START_NOT_STICKY
    }

    private fun buildNotification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, getString(R.string.notif_channel), NotificationManager.IMPORTANCE_LOW),
            )
        }
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, TrackingService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val s = TrackingEngine.settings.value
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(getString(R.string.notif_text, if (s.destination.name == "LOOPBACK") "127.0.0.1" else "${s.targetIp}:${s.targetPort}"))
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(0, getString(R.string.notif_stop), stop)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    @Suppress("DEPRECATION")
    private fun acquireLocks() {
        if (wakeLock == null) {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "CamFBT:tracking").apply {
                setReferenceCounted(false)
                acquire(6 * 60 * 60 * 1000L) // no máximo 6 h, por segurança
            }
        }
        if (wifiLock == null) {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            wifiLock = wm.createWifiLock(mode, "CamFBT:osc").apply {
                setReferenceCounted(false)
                acquire()
            }
        }
    }

    override fun onDestroy() {
        TrackingEngine.stop()
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
        wifiLock?.takeIf { it.isHeld }?.release()
        wifiLock = null
        AppLog.i("Serviço", "Serviço encerrado")
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "tracking"
        private const val NOTIFICATION_ID = 42
        const val ACTION_START = "com.camfbt.app.START"
        const val ACTION_STOP = "com.camfbt.app.STOP"

        /** Inicia o rastreamento (chamar com o app aberto). */
        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context, Intent(context, TrackingService::class.java).setAction(ACTION_START),
            )
        }

        /** Para o rastreamento. */
        fun stop(context: Context) {
            context.stopService(Intent(context, TrackingService::class.java))
        }
    }
}
