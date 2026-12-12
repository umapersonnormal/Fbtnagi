package com.camfbt.app.ui

import android.content.ClipData
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.camfbt.app.BuildConfig
import com.camfbt.app.R
import com.camfbt.app.config.Ipv4Hint
import com.camfbt.app.diagnostics.AppLog
import com.camfbt.app.diagnostics.LogEntry
import com.camfbt.app.diagnostics.LogLevel
import com.camfbt.app.ui.theme.OkColor
import com.camfbt.app.ui.theme.WarnColor
import kotlinx.coroutines.launch

/** Tela principal da Fase 1. */
@Composable
fun MainScreen(vm: MainViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val logs by AppLog.entries.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboard.current
    val copiedText = stringResource(R.string.logs_copied)

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { inner ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = inner.calculateTopPadding() + 12.dp,
                bottom = inner.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Header() }
            item {
                LoopbackCard(
                    state = state,
                    onSendOne = vm::sendOneLoopback,
                    onToggleContinuous = vm::toggleContinuousLoopback,
                    onClear = vm::clearLoopback,
                )
            }
            item {
                VrchatCard(
                    state = state,
                    onIpChange = vm::onIpChange,
                    onPortChange = vm::onPortChange,
                    onSend = vm::sendVrchatTest,
                    onStop = vm::stopVrchatTest,
                )
            }
            item {
                LogsCard(
                    logs = logs,
                    onCopy = {
                        scope.launch {
                            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("CamFBT logs", vm.exportLogs())))
                            snackbar.showSnackbar(copiedText)
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun Header() {
    Column {
        Text(
            stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            stringResource(R.string.phase_label) + "  ·  " +
                stringResource(R.string.version_label, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
private fun LoopbackCard(
    state: MainUiState,
    onSendOne: () -> Unit,
    onToggleContinuous: () -> Unit,
    onClear: () -> Unit,
) {
    SectionCard(stringResource(R.string.loopback_title)) {
        Text(stringResource(R.string.loopback_desc), style = MaterialTheme.typography.bodySmall)
        Text(
            state.loopbackPort?.let { stringResource(R.string.loopback_receiver_port, it) }
                ?: stringResource(R.string.loopback_receiver_off),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(onClick = onSendOne, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.btn_send_one))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onToggleContinuous, modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(
                        if (state.continuousLoopback) R.string.btn_continuous_stop else R.string.btn_continuous_start,
                    ),
                )
            }
            OutlinedButton(onClick = onClear) { Text(stringResource(R.string.btn_clear)) }
        }
        Text(
            stringResource(R.string.loopback_totals, state.loopbackSent, state.loopbackReceived),
            style = MaterialTheme.typography.bodyMedium,
            color = if (state.loopbackReceived > 0 && state.loopbackReceived == state.loopbackSent) {
                OkColor
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        )

        if (state.recent.isEmpty()) {
            Text(
                stringResource(R.string.loopback_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            HorizontalDivider()
            Text(stringResource(R.string.loopback_stats_title), fontWeight = FontWeight.SemiBold)
            state.stats.forEach { s ->
                Text(
                    stringResource(R.string.stat_line, s.address, s.hz, s.total),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                )
            }
            HorizontalDivider()
            Text(stringResource(R.string.loopback_recent_title), fontWeight = FontWeight.SemiBold)
            state.recent.take(12).forEach { p ->
                Text(
                    stringResource(
                        R.string.packet_line,
                        p.message.address,
                        p.message.typeTags,
                        p.message.argsToDisplay(),
                        p.sizeBytes,
                    ),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                )
            }
        }
    }
}

@Composable
private fun VrchatCard(
    state: MainUiState,
    onIpChange: (String) -> Unit,
    onPortChange: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
) {
    SectionCard(stringResource(R.string.vrchat_title)) {
        Text(stringResource(R.string.vrchat_desc), style = MaterialTheme.typography.bodySmall)

        val ipError = state.ipText.isNotEmpty() && !state.ipValid
        OutlinedTextField(
            value = state.ipText,
            onValueChange = onIpChange,
            label = { Text(stringResource(R.string.label_ip)) },
            placeholder = { Text("192.168.0.15") },
            singleLine = true,
            isError = ipError,
            supportingText = {
                when {
                    ipError -> Text(stringResource(R.string.ip_error_invalid))
                    state.ipHint != null && state.ipHint != Ipv4Hint.OK ->
                        Text(stringResource(hintText(state.ipHint)), color = WarnColor)
                }
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
        val portError = !state.portValid
        OutlinedTextField(
            value = state.portText,
            onValueChange = onPortChange,
            label = { Text(stringResource(R.string.label_port)) },
            singleLine = true,
            isError = portError,
            supportingText = { if (portError) Text(stringResource(R.string.port_error_invalid)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            modifier = Modifier.width(160.dp),
        )

        val sending = state.vrchatStatus == SendStatus.SENDING
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onSend,
                enabled = !sending && state.ipValid && state.portValid,
                modifier = Modifier.weight(1f),
            ) { Text(stringResource(R.string.btn_send_vrchat)) }
            if (sending) {
                Button(
                    onClick = onStop,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text(stringResource(R.string.btn_stop)) }
            }
        }
        if (sending) {
            LinearProgressIndicator(
                progress = { 1f - state.vrchatSecondsLeft / 10f },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        val (statusText, statusColor) = when (state.vrchatStatus) {
            SendStatus.STOPPED -> stringResource(R.string.status_stopped) to MaterialTheme.colorScheme.onSurfaceVariant
            SendStatus.SENDING -> stringResource(
                R.string.status_sending,
                state.vrchatSecondsLeft,
                state.vrchatPacketsSent,
            ) to MaterialTheme.colorScheme.primary
            SendStatus.DONE -> stringResource(R.string.status_done, state.vrchatPacketsSent) to OkColor
            SendStatus.ERROR -> stringResource(R.string.status_error, state.lastError ?: "?") to
                MaterialTheme.colorScheme.error
        }
        Text(statusText, color = statusColor, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.vrchat_what_to_see),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun hintText(hint: Ipv4Hint): Int = when (hint) {
    Ipv4Hint.LOOPBACK -> R.string.ip_hint_loopback
    Ipv4Hint.UNSPECIFIED -> R.string.ip_hint_unspecified
    Ipv4Hint.BROADCAST -> R.string.ip_hint_broadcast
    Ipv4Hint.MULTICAST -> R.string.ip_hint_multicast
    Ipv4Hint.PUBLIC -> R.string.ip_hint_public
    Ipv4Hint.OK -> R.string.ip_hint_public // nunca usado (OK não mostra dica)
}

@Composable
private fun LogsCard(logs: List<LogEntry>, onCopy: () -> Unit) {
    SectionCard(stringResource(R.string.logs_title)) {
        Button(onClick = onCopy, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.btn_copy_logs))
        }
        if (logs.isEmpty()) {
            Text(stringResource(R.string.logs_empty), style = MaterialTheme.typography.bodySmall)
        } else {
            // Mais novos em cima; mostra os últimos 60 (o botão copia todos).
            logs.asReversed().take(60).forEach { e ->
                Text(
                    e.format(),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = when (e.level) {
                        LogLevel.INFO -> MaterialTheme.colorScheme.onSurfaceVariant
                        LogLevel.WARN -> WarnColor
                        LogLevel.ERROR -> MaterialTheme.colorScheme.error
                    },
                )
            }
        }
    }
}
