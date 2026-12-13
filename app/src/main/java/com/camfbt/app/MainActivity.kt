package com.camfbt.app

import android.Manifest
import android.app.LocaleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.LocaleList
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.camfbt.app.config.AppLanguage
import com.camfbt.app.config.DataSource
import com.camfbt.app.config.Destination
import com.camfbt.app.config.NetValidation
import com.camfbt.app.diagnostics.AppLog
import com.camfbt.app.service.SessionStatus
import com.camfbt.app.service.TrackingEngine
import com.camfbt.app.service.TrackingService
import com.camfbt.app.ui.AppActions
import com.camfbt.app.ui.AppRoot
import com.camfbt.app.ui.theme.CamFbtTheme
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Tela do app. Cuida do que só a Activity pode fazer: pedir permissões (sem fechar o app se você negar),
 * iniciar/parar o serviço, manter a tela ligada durante o rastreamento e trocar o idioma.
 */
class MainActivity : ComponentActivity(), AppActions {

    private val cameraDenied = mutableStateOf(false)
    private val localNetworkDenied = mutableStateOf(false)
    private var afterLocalNetwork: (() -> Unit)? = null
    private var startAfterPermission = false
    private var askedNotifications = false

    private val cameraPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        cameraDenied.value = !granted
        AppLog.i("Permissão", "Câmera ${if (granted) "permitida" else "negada"}")
        if (granted && startAfterPermission) connect()
        startAfterPermission = false
    }

    /** Android 17+: permissão para falar com aparelhos da rede de casa (Quest/PC). */
    private val localNetworkPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        localNetworkDenied.value = !granted
        AppLog.i("Permissão", "Rede local ${if (granted) "permitida" else "negada"}")
        val next = afterLocalNetwork
        afterLocalNetwork = null
        if (granted) next?.invoke()
    }

    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        AppLog.i("Permissão", "Notificações ${if (granted) "permitidas" else "negadas (o rastreamento funciona mesmo assim)"}")
        if (startAfterPermission) {
            startAfterPermission = false
            connect()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Tema sempre escuro: ícones do sistema (relógio, bateria) sempre claros.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        TrackingEngine.init(this)
        setContent {
            CamFbtTheme {
                AppRoot(actions = this, cameraDenied = cameraDenied.value, localNetworkDenied = localNetworkDenied.value)
            }
        }
        // Tela ligada enquanto rastreia (se a opção estiver ativa).
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(TrackingEngine.session, TrackingEngine.settings) { s, st ->
                    st.keepScreenOn && s.status == SessionStatus.RUNNING
                }.collect { keep ->
                    if (keep) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (hasCameraPermission()) cameraDenied.value = false
        if (!needsLocalNetworkPermission()) localNetworkDenied.value = false
    }

    /** true se o Android exige e ainda não foi dada a permissão de rede local (só Android 17+). */
    private fun needsLocalNetworkPermission(): Boolean =
        Build.VERSION.SDK_INT >= 37 &&
            ContextCompat.checkSelfPermission(this, LOCAL_NETWORK_PERMISSION) != PackageManager.PERMISSION_GRANTED

    private fun hasCameraPermission() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    /** Botão "Conectar": confere IP e permissões e liga o serviço. */
    override fun connect() {
        val s = TrackingEngine.settings.value
        if (s.destination == Destination.VRCHAT && !NetValidation.isValidIpv4(s.targetIp)) {
            AppLog.w("Conectar", "IP inválido: '${s.targetIp}'")
            return
        }
        if (s.source == DataSource.CAMERA && !hasCameraPermission()) {
            startAfterPermission = true
            cameraPermission.launch(Manifest.permission.CAMERA)
            return
        }
        if (s.destination == Destination.VRCHAT && needsLocalNetworkPermission()) {
            afterLocalNetwork = ::connect
            localNetworkPermission.launch(LOCAL_NETWORK_PERMISSION)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !askedNotifications &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            askedNotifications = true
            startAfterPermission = true
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        try {
            TrackingService.start(this)
        } catch (e: Exception) {
            TrackingEngine.reportError(getString(R.string.err_service, e.message ?: e::class.java.simpleName))
        }
    }

    override fun disconnect() {
        TrackingService.stop(this)
    }

    override fun requestLocalNetworkPermission() {
        if (needsLocalNetworkPermission()) localNetworkPermission.launch(LOCAL_NETWORK_PERMISSION)
    }

    /** "Enviar tracker de teste": também precisa da permissão de rede local quando vai para o Quest/PC. */
    override fun sendTestTracker() {
        val s = TrackingEngine.settings.value
        if (s.destination == Destination.VRCHAT && needsLocalNetworkPermission()) {
            afterLocalNetwork = { TrackingEngine.sendTestTracker() }
            localNetworkPermission.launch(LOCAL_NETWORK_PERMISSION)
            return
        }
        TrackingEngine.sendTestTracker()
    }

    override fun requestCameraPermission() {
        if (!hasCameraPermission()) cameraPermission.launch(Manifest.permission.CAMERA)
    }

    /** Abre as configurações do app (para permitir a câmera depois de negar "para sempre"). */
    override fun openAppSettings() {
        startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    /** Idioma do app (Android 13+). Em versões antigas, segue o idioma do sistema. */
    override fun setLanguage(language: AppLanguage) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val lm = getSystemService(LocaleManager::class.java)
            lm.applicationLocales = if (language == AppLanguage.SYSTEM) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(language.tag)
        }
    }

    private companion object {
        /** Nome da permissão de rede local (Android 17, API 37). */
        const val LOCAL_NETWORK_PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"
    }
}
