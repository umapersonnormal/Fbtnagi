package com.camfbt.app.ui.components

import android.content.ClipData
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.camfbt.app.BuildConfig
import com.camfbt.app.R
import com.camfbt.app.diagnostics.AppLog
import com.camfbt.app.diagnostics.LogLevel
import com.camfbt.app.ui.theme.ErrorColor
import com.camfbt.app.ui.theme.Faint
import com.camfbt.app.ui.theme.Hairline
import com.camfbt.app.ui.theme.Ink
import com.camfbt.app.ui.theme.Muted
import com.camfbt.app.ui.theme.NumberStyle
import com.camfbt.app.ui.theme.Paper
import com.camfbt.app.ui.theme.Surface2
import com.camfbt.app.ui.theme.WarnColor
import kotlinx.coroutines.launch

/**
 * Seção de uma tela, no estilo minimalista: título pequeno em maiúsculas, conteúdo e uma linha fina embaixo.
 * (Mantém o nome antigo "SectionCard" para não mexer em todas as telas.)
 */
@Composable
fun SectionCard(title: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth()) {
        Spacer(Modifier.height(20.dp))
        Text(title.uppercase(), style = MaterialTheme.typography.labelSmall, color = Muted)
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
        Spacer(Modifier.height(20.dp))
        HorizontalDivider(thickness = 1.dp, color = Hairline)
    }
}

/** Texto de explicação pequeno, em cinza. */
@Composable
fun Hint(text: String, color: Color = Muted) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = color)
}

/** Bolinha de estado (verde = enviando, cinza = parado...). */
@Composable
fun StatusDot(color: Color, size: Dp = 8.dp) {
    Box(Modifier.size(size).background(color, CircleShape))
}

/** Botão principal: branco com texto preto, cantos pouco arredondados. */
@Composable
fun AppButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = 48.dp,
    content: @Composable RowScope.() -> Unit,
) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = height),
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        colors = ButtonDefaults.buttonColors(
            containerColor = Paper,
            contentColor = Ink,
            disabledContainerColor = Surface2,
            disabledContentColor = Faint,
        ),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        content = content,
    )
}

/** Botão secundário: só contorno fino. [danger] = texto vermelho (ex.: Desconectar). */
@Composable
fun AppOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    danger: Boolean = false,
    height: Dp = 48.dp,
    horizontalPadding: Dp = 20.dp,
    content: @Composable RowScope.() -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = height),
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, if (danger) ErrorColor.copy(alpha = 0.6f) else Hairline),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = if (danger) ErrorColor else Paper,
            disabledContentColor = Faint,
        ),
        contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 12.dp),
        content = content,
    )
}

/** Interruptor com título e explicação (preto e branco). */
@Composable
fun SettingSwitch(title: String, description: String?, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = Paper)
            if (description != null) {
                Spacer(Modifier.height(2.dp))
                Hint(description)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Ink,
                checkedTrackColor = Paper,
                checkedBorderColor = Paper,
                uncheckedThumbColor = Muted,
                uncheckedTrackColor = Ink,
                uncheckedBorderColor = Hairline,
            ),
        )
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
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(valueText, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace), color = Paper)
        }
        val state = remember(range, steps) { SliderState(value.coerceIn(range), steps, range) }
        // Mantém o controle igual à configuração salva (ex.: quando uma predefinição muda o valor).
        LaunchedEffect(value) { if (state.value != value.coerceIn(range)) state.value = value.coerceIn(range) }
        Slider(
            state = state,
            onValueChange = { v -> state.value = v; onChange(v) },
            colors = SliderDefaults.colors(
                thumbColor = Paper,
                activeTrackColor = Paper,
                inactiveTrackColor = Hairline,
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent,
            ),
        )
        Hint(description)
    }
}

/** Escolha de uma opção entre poucas (lado a lado), sem ícones e sem cores fortes. */
@Composable
fun <T> SegmentedChoice(options: List<T>, selected: T, label: @Composable (T) -> String, onSelect: (T) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { i, opt ->
            SegmentedButton(
                selected = opt == selected,
                onClick = { onSelect(opt) },
                shape = SegmentedButtonDefaults.itemShape(i, options.size, MaterialTheme.shapes.medium),
                icon = {},
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = Surface2,
                    activeContentColor = Paper,
                    activeBorderColor = Hairline,
                    inactiveContainerColor = Color.Transparent,
                    inactiveContentColor = Muted,
                    inactiveBorderColor = Hairline,
                ),
            ) {
                Text(label(opt), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
            }
        }
    }
}

/** Número ao vivo (FPS, latência...) com legenda pequena embaixo. Sem caixa nem fundo. */
@Composable
fun MetricChip(label: String, value: String, color: Color = Paper) {
    Column(Modifier.width(IntrinsicMetricWidth)) {
        Text(value, style = NumberStyle, color = color, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.6.sp), color = Muted, maxLines = 1)
    }
}

/** Largura de cada número (cabem 3 por linha num celular comum). */
private val IntrinsicMetricWidth = 96.dp

/** Painel de logs com o botão "Copiar logs" (cole o texto na conversa quando algo der errado). */
@Composable
fun LogsPanel(onCopied: () -> Unit, maxLines: Int = 60) {
    val logs by AppLog.entries.collectAsStateWithLifecycle()
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    SectionCard(stringResource(R.string.logs_title)) {
        AppButton(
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
                    lineHeight = 15.sp,
                    color = when (e.level) {
                        LogLevel.INFO -> Muted
                        LogLevel.WARN -> WarnColor
                        LogLevel.ERROR -> ErrorColor
                    },
                )
            }
        }
    }
}
