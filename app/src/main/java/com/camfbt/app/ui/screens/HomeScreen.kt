package com.camfbt.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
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
import com.camfbt.app.service.TrackingEngine
import com.camfbt.app.ui.components.AppButton
import com.camfbt.app.ui.components.AppOutlinedButton
import com.camfbt.app.ui.components.CameraPreview
import com.camfbt.app.ui.components.Hint
import com.camfbt.app.ui.components.MetricChip
import com.camfbt.app.ui.components.SectionCard
import com.camfbt.app.ui.components.SegmentedChoice
import com.camfbt.app.ui.components.StatusDot
import com.camfbt.app.ui.theme.ErrorColor
import com.camfbt.app.ui.theme.Faint
import com.camfbt.app.ui.theme.Hairline
import com.camfbt.app.ui.theme.Muted
import com.camfbt.app.ui.theme.OkColor
import com.camfbt.app.ui.theme.Paper
import com.camfbt.app.ui.theme.WarnColor

/** Tela principal: câmera + esqueleto, estado, números ao vivo, conexão, Calibrar e dicas. */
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
    Column {
        Spacer(Modifier.height(8.dp))
        CameraPreview(
            frame = preview,
            mirror = settings.mirrorPreview && preview?.frontCamera == true,
            placeholder = stringResource(R.string.preview_placeholder),
        )
        Spacer(Modifier.height(16.dp))
        StatusLine(session, metrics)
        Spacer(Modifier.height(16.dp))

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val normal = Paper
            MetricChip(stringResource(R.string.m_camera_fps), "%.0f".format(metrics.cameraFps))
            MetricChip(stringResource(R.string.m_pose_fps), "%.0f".format(metrics.poseFps), if (running && metrics.poseFps in 0.1f..19.9f) WarnColor else normal)
            MetricChip(stringResource(R.string.m_latency), if (metrics.latencyMs > 0) "%.0f".format(metrics.latencyMs) else "–", if (metrics.latencyMs > 100f) WarnColor else normal)
            MetricChip(stringResource(R.string.m_osc), "%.0f".format(metrics.oscPacketsPerSec))
            MetricChip(stringResource(R.string.m_temp), if (metrics.batteryTempC > 0) "%.0f°".format(metrics.batteryTempC) else "–", if (metrics.batteryTempC >= 42f) WarnColor else normal)
            MetricChip(
                stringResource(if (metrics.charging) R.string.m_battery_charging else R.string.m_battery),
                if (metrics.batteryPercent >= 0) "${metrics.batteryPercent}%" else "–",
            )
        }

        if (metrics.thermalStatus >= 3 || metrics.batteryTempC >= 43f) {
            Spacer(Modifier.height(12.dp))
            Hint(stringResource(R.string.warn_hot), WarnColor)
        }
        if (localNetworkProblem && settings.destination == Destination.VRCHAT) {
            Spacer(Modifier.height(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Hint(stringResource(R.string.local_network_denied), ErrorColor)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppButton(onClick = onAllowLocalNetwork) { Text(stringResource(R.string.btn_allow_local_network)) }
                    AppOutlinedButton(onClick = onOpenAppSettings) { Text(stringResource(R.string.btn_open_settings)) }
                }
            }
        }
        if (cameraDenied) {
            Spacer(Modifier.height(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Hint(stringResource(R.string.camera_denied), ErrorColor)
                AppOutlinedButton(onClick = onOpenAppSettings) { Text(stringResource(R.string.btn_open_settings)) }
            }
        }

        SectionCard(stringResource(R.string.connection_title)) {
            FieldLabel(stringResource(R.string.label_source))
            SegmentedChoice(
                options = DataSource.entries,
                selected = settings.source,
                label = { stringResource(if (it == DataSource.CAMERA) R.string.source_camera else R.string.source_sim) },
                onSelect = { v -> if (!running) onUpdate { it.copy(source = v) } },
            )
            FieldLabel(stringResource(R.string.label_destination))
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
                AppButton(
                    onClick = onConnect,
                    enabled = settings.destination == Destination.LOOPBACK || NetValidation.isValidIpv4(settings.targetIp),
                    modifier = Modifier.fillMaxWidth(),
                    height = 52.dp,
                ) { Text(stringResource(R.string.btn_connect), fontSize = 16.sp) }
            } else {
                AppOutlinedButton(
                    onClick = onDisconnect,
                    danger = true,
                    modifier = Modifier.fillMaxWidth(),
                    height = 52.dp,
                ) { Text(stringResource(R.string.btn_disconnect), fontSize = 16.sp) }
            }
        }

        // Calibrar: botão grande (você estará longe do celular; há voz e vibração).
        SectionCard(stringResource(R.string.tab_calibration)) {
            val canCalibrate = session.status == SessionStatus.RUNNING &&
                calState !is CalibrationState.Countdown && calState != CalibrationState.Capturing
            if (canCalibrate) {
                AppButton(onClick = onCalibrate, modifier = Modifier.fillMaxWidth(), height = 56.dp) {
                    Text(stringResource(R.string.btn_calibrate_in, settings.calibrationDelaySec), fontSize = 16.sp)
                }
            } else {
                AppOutlinedButton(onClick = onCalibrate, enabled = false, modifier = Modifier.fillMaxWidth(), height = 56.dp) {
                    Text(stringResource(R.string.btn_calibrate_in, settings.calibrationDelaySec), fontSize = 16.sp)
                }
            }
            CalibrationStatusText(calState)
        }

        SectionCard(stringResource(R.string.tips_title)) {
            Hint(stringResource(R.string.tips_body))
            if (settings.facing == CameraFacing.FRONT) Hint(stringResource(R.string.tips_front))
        }
    }
}

/** Rótulo pequeno acima de um grupo de opções. */
@Composable
fun FieldLabel(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = Muted)
}

/** Linha de estado: bolinha colorida + texto. Cor só quando significa algo. */
@Composable
private fun StatusLine(session: SessionState, metrics: Metrics) {
    val (text, color) = when {
        session.status == SessionStatus.ERROR -> stringResource(R.string.status_error, session.message ?: "?") to ErrorColor
        session.status == SessionStatus.STOPPED -> stringResource(R.string.status_stopped) to Faint
        session.status == SessionStatus.STARTING -> stringResource(R.string.status_starting) to Muted
        metrics.localNetworkBlocked -> stringResource(R.string.err_local_network) to ErrorColor
        metrics.oscError != null -> stringResource(R.string.status_osc_error, metrics.oscError) to ErrorColor
        !metrics.bodyVisible -> stringResource(R.string.status_no_body) to WarnColor
        else -> stringResource(R.string.status_sending, session.target) to OkColor
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusDot(color)
            Spacer(Modifier.width(10.dp))
            Text(text, style = MaterialTheme.typography.bodyLarge, color = Paper)
        }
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
    val colors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = Paper,
        unfocusedBorderColor = Hairline,
        focusedLabelColor = Paper,
        unfocusedLabelColor = Muted,
        cursorColor = Paper,
        errorBorderColor = ErrorColor,
        errorLabelColor = ErrorColor,
    )
    val numbers = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = ipText,
            onValueChange = { t ->
                val clean = t.replace(',', '.').filter { it.isDigit() || it == '.' }.take(15)
                ipText = clean
                if (NetValidation.isValidIpv4(clean)) onUpdate { it.copy(targetIp = clean) }
            },
            label = { Text(stringResource(R.string.label_ip)) },
            placeholder = { Text("192.168.0.15", color = Faint) },
            singleLine = true,
            textStyle = numbers,
            shape = MaterialTheme.shapes.medium,
            colors = colors,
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
            textStyle = numbers,
            shape = MaterialTheme.shapes.medium,
            colors = colors,
            isError = NetValidation.parsePort(portText) == null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            modifier = Modifier.width(104.dp),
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
            style = MaterialTheme.typography.headlineSmall.copy(fontFamily = FontFamily.Monospace),
            color = Paper,
            modifier = Modifier.padding(vertical = 4.dp),
        )
        CalibrationState.Capturing -> Text(stringResource(R.string.cal_capturing), style = MaterialTheme.typography.titleLarge, color = Paper)
        is CalibrationState.Success -> Row(verticalAlignment = Alignment.CenterVertically) {
            StatusDot(OkColor)
            Spacer(Modifier.width(10.dp))
            Text(stringResource(R.string.cal_success), color = Paper)
        }
        is CalibrationState.Failed -> Text(
            stringResource(R.string.cal_failed, stringResource(TrackingEngine.calibrationErrorText(state.error))),
            color = ErrorColor,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
