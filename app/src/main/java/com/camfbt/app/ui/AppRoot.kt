package com.camfbt.app.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.camfbt.app.R
import com.camfbt.app.config.AppLanguage
import com.camfbt.app.service.Metrics
import com.camfbt.app.service.SessionStatus
import com.camfbt.app.service.TrackingEngine
import com.camfbt.app.ui.components.StatusDot
import com.camfbt.app.ui.theme.ErrorColor
import com.camfbt.app.ui.theme.Faint
import com.camfbt.app.ui.theme.Hairline
import com.camfbt.app.ui.theme.Ink
import com.camfbt.app.ui.theme.Muted
import com.camfbt.app.ui.theme.OkColor
import com.camfbt.app.ui.theme.Paper
import com.camfbt.app.ui.theme.WarnColor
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
@OptIn(ExperimentalMaterial3Api::class)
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
            TopBar(session.status, metrics)
            PrimaryScrollableTabRow(
                selectedTabIndex = tab,
                edgePadding = 12.dp,
                containerColor = Ink,
                contentColor = Paper,
                indicator = {
                    TabRowDefaults.PrimaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(tab, matchContentSize = true),
                        width = Dp.Unspecified,
                        height = 2.dp,
                        color = Paper,
                        shape = RectangleShape,
                    )
                },
                divider = { HorizontalDivider(thickness = 1.dp, color = Hairline) },
            ) {
                tabs.forEachIndexed { i, res ->
                    Tab(
                        selected = tab == i,
                        onClick = { tab = i },
                        selectedContentColor = Paper,
                        unselectedContentColor = Muted,
                        text = { Text(stringResource(res), style = MaterialTheme.typography.labelLarge) },
                    )
                }
            }
            // key(tab): cada aba tem a sua rolagem e abre do topo.
            key(tab) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 0.dp, bottom = inner.calculateBottomPadding() + 32.dp),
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
}

/** Cabeçalho discreto: nome do app à esquerda e o estado (bolinha + palavra) à direita. */
@Composable
private fun TopBar(status: SessionStatus, metrics: Metrics) {
    val (label, color) = when {
        status == SessionStatus.ERROR || metrics.localNetworkBlocked || metrics.oscError != null ->
            stringResource(R.string.top_error) to ErrorColor
        status == SessionStatus.RUNNING && !metrics.bodyVisible -> stringResource(R.string.top_no_body) to WarnColor
        status == SessionStatus.RUNNING -> stringResource(R.string.top_live) to OkColor
        status == SessionStatus.STARTING -> stringResource(R.string.status_starting) to Muted
        else -> stringResource(R.string.top_idle) to Faint
    }
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge, color = Paper)
        Spacer(Modifier.weight(1f))
        StatusDot(color)
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Muted)
    }
}
