package com.camfbt.app.ui.components

import android.content.ClipData
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.camfbt.app.BuildConfig
import com.camfbt.app.R
import com.camfbt.app.diagnostics.AppLog
import com.camfbt.app.diagnostics.LogLevel
import com.camfbt.app.ui.theme.WarnColor
import kotlinx.coroutines.launch

/** Cartão com título, usado em todas as telas. */
@Composable
fun SectionCard(title: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

/** Texto de explicação pequeno, em cinza. */
@Composable
fun Hint(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = color)
}

/** Interruptor com título e explicação. */
@Composable
fun SettingSwitch(title: String, description: String?, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (description != null) Hint(description)
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

/** Controle deslizante com título, valor e explicação. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SliderSetting(
    title: String,
    description: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String,
    onChange: (Float) -> Unit,
    steps: Int = 0,
) {
    Column {
        Row(Modifier.fillMaxWidth()) {
            Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(valueText, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
        }
        val state = remember(range, steps) { SliderState(value.coerceIn(range), steps, range) }
        // Mantém o controle igual à configuração salva (ex.: quando uma predefinição muda o valor).
        LaunchedEffect(value) { if (state.value != value.coerceIn(range)) state.value = value.coerceIn(range) }
        Slider(state = state, onValueChange = { v -> state.value = v; onChange(v) })
        Hint(description)
    }
}

/** Escolha de uma opção entre poucas (botões lado a lado). */
@Composable
fun <T> SegmentedChoice(options: List<T>, selected: T, label: @Composable (T) -> String, onSelect: (T) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { i, opt ->
            SegmentedButton(
                selected = opt == selected,
                onClick = { onSelect(opt) },
                shape = SegmentedButtonDefaults.itemShape(i, options.size),
            ) {
                Text(label(opt), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
            }
        }
    }
}

/** "Etiqueta" com um número ao vivo (FPS, latência...). */
@Composable
fun MetricChip(label: String, value: String, color: Color = MaterialTheme.colorScheme.onSurface) {
    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.small) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, color = color, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
        }
    }
}

/** Painel de logs com o botão "Copiar logs" (cole o texto na conversa quando algo der errado). */
@Composable
fun LogsPanel(onCopied: () -> Unit, maxLines: Int = 60) {
    val logs by AppLog.entries.collectAsStateWithLifecycle()
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    SectionCard(stringResource(R.string.logs_title)) {
        Button(
            onClick = {
                val header = "CamFBT ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) | " +
                    "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} | " +
                    "Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})"
                scope.launch {
                    clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("CamFBT logs", AppLog.exportText(header))))
                    onCopied()
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.btn_copy_logs)) }
        if (logs.isEmpty()) {
            Hint(stringResource(R.string.logs_empty))
        } else {
            logs.asReversed().take(maxLines).forEach { e ->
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
