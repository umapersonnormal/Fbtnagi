package com.camfbt.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.camfbt.app.R
import com.camfbt.app.ui.components.AppButton
import com.camfbt.app.ui.components.AppOutlinedButton
import com.camfbt.app.config.AppSettings
import com.camfbt.app.service.LoopbackSnapshot
import com.camfbt.app.service.Metrics
import com.camfbt.app.service.PerfSample
import com.camfbt.app.trackers.BodyFrame
import com.camfbt.app.trackers.TrackerId
import com.camfbt.app.ui.components.ChartCameraColor
import com.camfbt.app.ui.components.ChartLatencyColor
import com.camfbt.app.ui.components.ChartPoseColor
import com.camfbt.app.ui.components.Hint
import com.camfbt.app.ui.components.LeftColor
import com.camfbt.app.ui.components.LogsPanel
import com.camfbt.app.ui.components.PerfChart
import com.camfbt.app.ui.components.RightColor
import com.camfbt.app.ui.components.SectionCard
import com.camfbt.app.ui.components.SegmentedChoice
import com.camfbt.app.ui.components.Skeleton3D
import com.camfbt.app.ui.components.View3D
import com.camfbt.app.ui.theme.OkColor

/** Tela Diagnóstico: esqueleto 3D com eixos, valores ao vivo, gráfico, loopback e logs. */
@Composable
fun DiagnosticsScreen(
    settings: AppSettings,
    body: BodyFrame?,
    metrics: Metrics,
    perf: List<PerfSample>,
    loopback: LoopbackSnapshot,
    onSendLoopbackPacket: () -> Unit,
    onClearLoopback: () -> Unit,
    onLogsCopied: () -> Unit,
) {
    var view by remember { mutableStateOf(View3D.MIRROR) }
    var yaw by remember { mutableFloatStateOf(0f) }

    Column {
        SectionCard(stringResource(R.string.diag_3d)) {
            SegmentedChoice(View3D.entries, view, {
                stringResource(
                    when (it) {
                        View3D.MIRROR -> R.string.view_mirror
                        View3D.SIDE -> R.string.view_side
                        View3D.TOP -> R.string.view_top
                    },
                )
            }) { view = it; yaw = 0f }
            Skeleton3D(body, view, yaw, { yaw += it }, settings.enabledTrackers)
            Hint(stringResource(R.string.diag_3d_desc))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.legend_left), color = LeftColor, fontSize = 12.sp)
                Text(stringResource(R.string.legend_right), color = RightColor, fontSize = 12.sp)
            }
            if (body != null) {
                Hint(
                    stringResource(
                        R.string.diag_contacts,
                        stringResource(if (body.leftFootContact) R.string.yes else R.string.no),
                        stringResource(if (body.rightFootContact) R.string.yes else R.string.no),
                        stringResource(if (body.calibrated) R.string.yes else R.string.no),
                    ),
                )
            }
        }

        SectionCard(stringResource(R.string.diag_values)) {
            if (body == null) {
                Hint(stringResource(R.string.diag_no_data))
            } else {
                Text(stringResource(R.string.diag_values_header), fontFamily = FontFamily.Monospace, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                for (id in TrackerId.entries) {
                    val p = body.trackers[id] ?: continue
                    val e = p.rotation.toEulerUnityDegrees()
                    val on = id in settings.enabledTrackers
                    Text(
                        "%s%-2d %6.2f %6.2f %6.2f | %5.0f %5.0f %5.0f | %3.0f%%".format(
                            if (on) "●" else "○", id.oscIndex, nz(p.position.x, 0.005f), nz(p.position.y, 0.005f), nz(p.position.z, 0.005f),
                            nz(e.x, 0.5f), nz(e.y, 0.5f), nz(e.z, 0.5f), p.confidence * 100,
                        ),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                body.head?.let {
                    Text("H  %6.2f %6.2f %6.2f".format(nz(it.x, 0.005f), nz(it.y, 0.005f), nz(it.z, 0.005f)), fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                }
                Hint(stringResource(R.string.diag_values_desc))
            }
        }

        SectionCard(stringResource(R.string.diag_perf)) {
            PerfChart(perf)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.legend_camera), color = ChartCameraColor, fontSize = 12.sp)
                Text(stringResource(R.string.legend_pose), color = ChartPoseColor, fontSize = 12.sp)
                Text(stringResource(R.string.legend_latency), color = ChartLatencyColor, fontSize = 12.sp)
            }
            Hint(
                stringResource(
                    R.string.diag_numbers,
                    metrics.cameraFps, metrics.poseFps, metrics.inferenceMs, metrics.latencyMs,
                    metrics.oscPacketsPerSec, metrics.oscPacketsTotal, metrics.rejectedJumps, metrics.avgVisibility * 100,
                ),
            )
        }

        SectionCard(stringResource(R.string.loopback_title)) {
            Hint(stringResource(R.string.loopback_desc))
            Text(
                loopback.port?.let { stringResource(R.string.loopback_receiver_port, it) } ?: stringResource(R.string.loopback_receiver_off),
                style = MaterialTheme.typography.bodySmall,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppButton(onClick = onSendLoopbackPacket, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.btn_send_one)) }
                AppOutlinedButton(onClick = onClearLoopback) { Text(stringResource(R.string.btn_clear)) }
            }
            Text(stringResource(R.string.loopback_received, loopback.received), color = if (loopback.received > 0) OkColor else MaterialTheme.colorScheme.onSurface)
            if (loopback.stats.isNotEmpty()) {
                HorizontalDivider()
                Text(stringResource(R.string.loopback_stats_title), fontWeight = FontWeight.SemiBold)
                loopback.stats.forEach { s ->
                    Text(stringResource(R.string.stat_line, s.address, s.hz, s.total), fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                }
                HorizontalDivider()
                Text(stringResource(R.string.loopback_recent_title), fontWeight = FontWeight.SemiBold)
                loopback.recent.take(10).forEach { p ->
                    Text(
                        stringResource(R.string.packet_line, p.message.address, p.message.typeTags, p.message.argsToDisplay(), p.sizeBytes),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        LogsPanel(onCopied = onLogsCopied)
    }
}

/** Evita "-0" na tela: valores menores que [eps] viram 0. */
private fun nz(v: Float, eps: Float): Float = if (kotlin.math.abs(v) < eps) 0f else v
