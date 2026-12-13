package com.camfbt.app.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.camfbt.app.R
import com.camfbt.app.config.AppLanguage
import com.camfbt.app.service.TrackingEngine
import com.camfbt.app.ui.screens.AdvancedScreen
import com.camfbt.app.ui.screens.CalibrationScreen
import com.camfbt.app.ui.screens.DiagnosticsScreen
import com.camfbt.app.ui.screens.HomeScreen
import com.camfbt.app.ui.screens.SmoothingScreen
import com.camfbt.app.ui.screens.TrackersScreen
import com.camfbt.app.ui.screens.WizardScreen
import kotlinx.coroutines.launch

/** Ações que precisam da Activity (permissões, serviço, idioma). */
interface AppActions {
    fun connect()
    fun disconnect()
    fun requestCameraPermission()
    fun requestLocalNetworkPermission()
    fun sendTestTracker()
    fun openAppSettings()
    fun setLanguage(language: AppLanguage)
}

/** Raiz da interface: assistente na primeira vez; depois, as 6 abas. */
@Composable
fun AppRoot(actions: AppActions, cameraDenied: Boolean, localNetworkDenied: Boolean) {
    val engine = TrackingEngine
    val settings by engine.settings.collectAsStateWithLifecycle()
    val session by engine.session.collectAsStateWithLifecycle()
    val metrics by engine.metrics.collectAsStateWithLifecycle()
    val preview by engine.preview.collectAsStateWithLifecycle()
    val body by engine.body.collectAsStateWithLifecycle()
    val calibration by engine.calibration.collectAsStateWithLifecycle()
    val calState by engine.calibrationState.collectAsStateWithLifecycle()
    val perf by engine.perf.collectAsStateWithLifecycle()
    val loopback by engine.loopback.collectAsStateWithLifecycle()
    val test by engine.testTracker.collectAsStateWithLifecycle()
    val update: ((com.camfbt.app.config.AppSettings) -> com.camfbt.app.config.AppSettings) -> Unit = { engine.settingsStore.update(it) }

    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val copiedText = stringResource(R.string.logs_copied)

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { inner ->
        if (!settings.wizardDone) {
            WizardScreen(
                settings = settings,
                onUpdate = update,
                onRequestCamera = actions::requestCameraPermission,
                onRequestLocalNetwork = actions::requestLocalNetworkPermission,
                onFinish = { update { it.copy(wizardDone = true) } },
                modifier = Modifier.padding(inner),
            )
            return@Scaffold
        }

        var tab by rememberSaveable { mutableIntStateOf(0) }
        val tabs = listOf(
            R.string.tab_home, R.string.tab_calibration, R.string.tab_trackers,
            R.string.tab_smoothing, R.string.tab_advanced, R.string.tab_diagnostics,
        )
        androidx.compose.foundation.layout.Column(Modifier.padding(top = inner.calculateTopPadding()).fillMaxSize()) {
            PrimaryScrollableTabRow(selectedTabIndex = tab, edgePadding = 8.dp) {
                tabs.forEachIndexed { i, res ->
                    Tab(selected = tab == i, onClick = { tab = i }, text = { Text(stringResource(res)) })
                }
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = inner.calculateBottomPadding() + 24.dp),
            ) {
                item {
                    when (tab) {
                        0 -> HomeScreen(
                            settings = settings,
                            session = session,
                            metrics = metrics,
                            preview = preview,
                            calState = calState,
                            cameraDenied = cameraDenied,
                            localNetworkProblem = localNetworkDenied || metrics.localNetworkBlocked,
                            onAllowLocalNetwork = actions::requestLocalNetworkPermission,
                            onUpdate = update,
                            onConnect = actions::connect,
                            onDisconnect = actions::disconnect,
                            onCalibrate = engine::calibrate,
                            onOpenAppSettings = actions::openAppSettings,
                        )
                        1 -> CalibrationScreen(
                            settings = settings,
                            sessionStatus = session.status,
                            calibration = calibration,
                            calState = calState,
                            onUpdate = update,
                            onCalibrate = engine::calibrate,
                            onReset = engine::resetCalibration,
                        )
                        2 -> TrackersScreen(
                            settings = settings,
                            sessionStatus = session.status,
                            test = test,
                            onUpdate = update,
                            onSendTest = actions::sendTestTracker,
                            onStopTest = engine::stopTestTracker,
                        )
                        3 -> SmoothingScreen(settings, update)
                        4 -> AdvancedScreen(
                            settings = settings,
                            metrics = metrics,
                            onUpdate = update,
                            onCameraSettingChanged = engine::applyCameraSettings,
                            onLanguage = actions::setLanguage,
                            onRunWizard = { update { it.copy(wizardDone = false) } },
                            onResetSettings = { engine.settingsStore.resetToDefaults() },
                        )
                        else -> DiagnosticsScreen(
                            settings = settings,
                            body = body,
                            metrics = metrics,
                            perf = perf,
                            loopback = loopback,
                            onSendLoopbackPacket = engine::sendLoopbackTestPacket,
                            onClearLoopback = engine::clearLoopback,
                            onLogsCopied = { scope.launch { snackbar.showSnackbar(copiedText) } },
                        )
                    }
                }
            }
        }
    }
}
