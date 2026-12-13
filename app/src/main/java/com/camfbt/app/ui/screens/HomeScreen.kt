package com.camfbt.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.camfbt.app.R
import com.camfbt.app.config.AppSettings
import com.camfbt.app.config.CameraFacing
import com.camfbt.app.config.DataSource
import com.camfbt.app.config.Destination
import com.camfbt.app.config.Ipv4Hint
import com.camfbt.app.config.NetValidation
import com.camfbt.app.service.CalibrationState
import com.camfbt.app.service.Metrics
import com.camfbt.app.service.PreviewFrame
import com.camfbt.app.service.SessionState
import com.camfbt.app.service.SessionStatus
import com.camfbt.app.ui.components.CameraPreview
import com.camfbt.app.ui.components.Hint
import com.camfbt.app.ui.components.MetricChip
import com.camfbt.app.ui.components.SectionCard
import com.camfbt.app.ui.components.SegmentedChoice
import com.camfbt.app.ui.theme.OkColor
import com.camfbt.app.ui.theme.WarnColor

/** Tela principal: câmera + esqueleto, IP, porta, Conectar, Calibrar e números ao vivo. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    settings: AppSettings,
    session: SessionState,
    metrics: Metrics,
    preview: PreviewFrame?,
    calState: CalibrationState,
    cameraDenied: Boolean,
    localNetworkProblem: Boolean,
    onAllowLocalNetwork: () -> Unit,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onCalibrate: () -> Unit,
    onOpenAppSettings: () -> Unit,
) {
    val running = session.status == SessionStatus.RUNNING || session.status == SessionStatus.STARTING
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CameraPreview(
            frame = preview,
            mirror = settings.mirrorPreview && preview?.frontCamera == true,
            placeholder = stringResource(R.string.preview_placeholder),
        )

        StatusLine(session, metrics)

        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            MetricChip(stringResource(R.string.m_camera_fps), "%.0f".format(metrics.cameraFps))
            MetricChip(stringResource(R.string.m_pose_fps), "%.0f".format(metrics.poseFps), if (running && metrics.poseFps in 0.1f..19.9f) WarnColor else MaterialTheme.colorScheme.onSurface)
            MetricChip(stringResource(R.string.m_latency), if (metrics.latencyMs > 0) "%.0f ms".format(metrics.latencyMs) else "–", if (metrics.latencyMs > 100f) WarnColor else MaterialTheme.colorScheme.onSurface)
            MetricChip(stringResource(R.string.m_osc), "%.0f/s".format(metrics.oscPacketsPerSec))
            MetricChip(stringResource(R.string.m_temp), if (metrics.batteryTempC > 0) "%.0f °C".format(metrics.batteryTempC) else "–", if (metrics.batteryTempC >= 42f) WarnColor else MaterialTheme.colorScheme.onSurface)
            MetricChip(stringResource(R.string.m_battery), if (metrics.batteryPercent >= 0) "${metrics.batteryPercent}%${if (metrics.charging) "⚡" else ""}" else "–")
        }

        if (metrics.thermalStatus >= 3 || metrics.batteryTempC >= 43f) {
            Hint(stringResource(R.string.warn_hot), WarnColor)
        }
        if (localNetworkProblem && settings.destination == Destination.VRCHAT) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Hint(stringResource(R.string.local_network_denied), MaterialTheme.colorScheme.error)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onAllowLocalNetwork) { Text(stringResource(R.string.btn_allow_local_network)) }
                    OutlinedButton(onClick = onOpenAppSettings) { Text(stringResource(R.string.btn_open_settings)) }
                }
            }
        }
        if (cameraDenied) {
            Column {
                Hint(stringResource(R.string.camera_denied), MaterialTheme.colorScheme.error)
                OutlinedButton(onClick = onOpenAppSettings) { Text(stringResource(R.string.btn_open_settings)) }
            }
        }

        SectionCard(stringResource(R.string.connection_title)) {
            Text(stringResource(R.string.label_source), style = MaterialTheme.typography.labelLarge)
            SegmentedChoice(
                options = DataSource.entries,
                selected = settings.source,
                label = { stringResource(if (it == DataSource.CAMERA) R.string.source_camera else R.string.source_sim) },
                onSelect = { v -> if (!running) onUpdate { it.copy(source = v) } },
            )
            Text(stringResource(R.string.label_destination), style = MaterialTheme.typography.labelLarge)
            SegmentedChoice(
                options = Destination.entries,
                selected = settings.destination,
                label = { stringResource(if (it == Destination.VRCHAT) R.string.dest_vrchat else R.string.dest_loopback) },
                onSelect = { v -> onUpdate { it.copy(destination = v) } },
            )
            if (settings.destination == Destination.VRCHAT) {
                IpPortFields(settings, onUpdate)
            } else {
                Hint(stringResource(R.string.loopback_explain))
            }
            if (!running) {
                Button(
                    onClick = onConnect,
                    enabled = settings.destination == Destination.LOOPBACK || NetValidation.isValidIpv4(settings.targetIp),
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                ) { Text(stringResource(R.string.btn_connect), fontSize = 18.sp) }
            } else {
                Button(
                    onClick = onDisconnect,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                ) { Text(stringResource(R.string.btn_disconnect), fontSize = 18.sp) }
            }
        }

        // Botão grande de calibrar (você estará longe do celular: há voz e vibração).
        Button(
            onClick = onCalibrate,
            enabled = session.status == SessionStatus.RUNNING &&
                calState !is CalibrationState.Countdown && calState != CalibrationState.Capturing,
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
            modifier = Modifier.fillMaxWidth().height(64.dp),
        ) {
            Text(
                stringResource(R.string.btn_calibrate_in, settings.calibrationDelaySec),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        CalibrationStatusText(calState)

        SectionCard(stringResource(R.string.tips_title)) {
            Hint(stringResource(R.string.tips_body))
            if (settings.facing == CameraFacing.FRONT) Hint(stringResource(R.string.tips_front))
        }
    }
}

@Composable
private fun StatusLine(session: SessionState, metrics: Metrics) {
    val (text, color) = when {
        session.status == SessionStatus.ERROR -> stringResource(R.string.status_error, session.message ?: "?") to MaterialTheme.colorScheme.error
        session.status == SessionStatus.STOPPED -> stringResource(R.string.status_stopped) to MaterialTheme.colorScheme.onSurfaceVariant
        session.status == SessionStatus.STARTING -> stringResource(R.string.status_starting) to MaterialTheme.colorScheme.primary
        metrics.localNetworkBlocked -> stringResource(R.string.err_local_network) to MaterialTheme.colorScheme.error
        metrics.oscError != null -> stringResource(R.string.status_osc_error, metrics.oscError) to MaterialTheme.colorScheme.error
        !metrics.bodyVisible -> stringResource(R.string.status_no_body) to WarnColor
        else -> stringResource(R.string.status_sending, session.target) to OkColor
    }
    Column {
        Text(text, color = color, fontWeight = FontWeight.SemiBold)
        if (session.status == SessionStatus.RUNNING && session.message != null) Hint(session.message, WarnColor)
        if (session.usingGpu != null && session.status == SessionStatus.RUNNING) {
            Hint(stringResource(if (session.usingGpu) R.string.ai_on_gpu else R.string.ai_on_cpu))
        }
    }
}

/** Campos de IP e porta com validação (IPv4 e porta de 1 a 65535). */
@Composable
fun IpPortFields(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    var ipText by remember { mutableStateOf(settings.targetIp) }
    var portText by remember { mutableStateOf(settings.targetPort.toString()) }
    val ipValid = NetValidation.isValidIpv4(ipText)
    val hint = if (ipValid) NetValidation.hintFor(ipText) else null
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = ipText,
            onValueChange = { t ->
                val clean = t.replace(',', '.').filter { it.isDigit() || it == '.' }.take(15)
                ipText = clean
                if (NetValidation.isValidIpv4(clean)) onUpdate { it.copy(targetIp = clean) }
            },
            label = { Text(stringResource(R.string.label_ip)) },
            placeholder = { Text("192.168.0.15") },
            singleLine = true,
            isError = ipText.isNotEmpty() && !ipValid,
            supportingText = {
                when {
                    ipText.isNotEmpty() && !ipValid -> Text(stringResource(R.string.ip_error_invalid))
                    hint != null && hint != Ipv4Hint.OK -> Text(stringResource(ipHintText(hint)), color = WarnColor)
                }
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
            modifier = Modifier.weight(1f),
        )
        OutlinedTextField(
            value = portText,
            onValueChange = { t ->
                val clean = t.filter { it.isDigit() }.take(5)
                portText = clean
                NetValidation.parsePort(clean)?.let { p -> onUpdate { it.copy(targetPort = p) } }
            },
            label = { Text(stringResource(R.string.label_port)) },
            singleLine = true,
            isError = NetValidation.parsePort(portText) == null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            modifier = Modifier.width(110.dp),
        )
    }
}

fun ipHintText(hint: Ipv4Hint): Int = when (hint) {
    Ipv4Hint.LOOPBACK -> R.string.ip_hint_loopback
    Ipv4Hint.UNSPECIFIED -> R.string.ip_hint_unspecified
    Ipv4Hint.BROADCAST -> R.string.ip_hint_broadcast
    Ipv4Hint.MULTICAST -> R.string.ip_hint_multicast
    Ipv4Hint.PUBLIC, Ipv4Hint.OK -> R.string.ip_hint_public
}

/** Texto da etapa atual da calibração. */
@Composable
fun CalibrationStatusText(state: CalibrationState) {
    when (state) {
        CalibrationState.Idle -> Unit
        is CalibrationState.Countdown -> Text(
            stringResource(R.string.cal_countdown, state.secondsLeft),
            fontSize = 28.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.padding(vertical = 4.dp),
        )
        CalibrationState.Capturing -> Text(stringResource(R.string.cal_capturing), fontSize = 22.sp, color = MaterialTheme.colorScheme.primary)
        is CalibrationState.Success -> Text(stringResource(R.string.cal_success), color = OkColor, fontWeight = FontWeight.SemiBold)
        is CalibrationState.Failed -> Text(
            stringResource(R.string.cal_failed, stringResource(com.camfbt.app.service.TrackingEngine.calibrationErrorText(state.error))),
            color = Color(0xFFFF6B6B),
        )
    }
}
