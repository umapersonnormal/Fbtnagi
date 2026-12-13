package com.camfbt.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.camfbt.app.R
import com.camfbt.app.ui.components.AppButton
import com.camfbt.app.ui.components.AppOutlinedButton
import com.camfbt.app.config.AppSettings
import com.camfbt.app.ui.components.Hint
import com.camfbt.app.ui.theme.Hairline
import com.camfbt.app.ui.theme.Muted
import com.camfbt.app.ui.theme.Paper

/**
 * Assistente de primeira execução (4 passos):
 * 1. O que é o CamFBT e o que esperar; 2. Ligar o OSC no VRChat;
 * 3. Descobrir o IP do Quest/PC e digitar; 4. Posicionar o celular e permitir a câmera.
 */
@Composable
fun WizardScreen(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onRequestCamera: () -> Unit,
    onRequestLocalNetwork: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    val titles = listOf(R.string.wiz1_title, R.string.wiz2_title, R.string.wiz3_title, R.string.wiz4_title)
    val bodies = listOf(R.string.wiz1_body, R.string.wiz2_body, R.string.wiz3_body, R.string.wiz4_body)

    Column(modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(stringResource(R.string.wiz_step, step + 1, 4), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            TextButton(onClick = onFinish) { Text(stringResource(R.string.wiz_skip), color = Muted) }
        }
        LinearProgressIndicator(
            progress = { (step + 1) / 4f },
            modifier = Modifier.fillMaxWidth(),
            color = Paper,
            trackColor = Hairline,
            gapSize = 0.dp,
            drawStopIndicator = {},
        )
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(titles[step]), style = MaterialTheme.typography.headlineSmall, color = Paper)
            Text(stringResource(bodies[step]), style = MaterialTheme.typography.bodyLarge)
            when (step) {
                2 -> {
                    IpPortFields(settings, onUpdate)
                    Hint(stringResource(R.string.wiz3_note))
                    if (android.os.Build.VERSION.SDK_INT >= 37) {
                        Hint(stringResource(R.string.wiz3_local_network))
                        AppButton(onClick = onRequestLocalNetwork) { Text(stringResource(R.string.btn_allow_local_network)) }
                    }
                }
                3 -> AppButton(onClick = onRequestCamera) { Text(stringResource(R.string.btn_allow_camera)) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (step > 0) AppOutlinedButton(onClick = { step-- }) { Text(stringResource(R.string.wiz_back)) }
            Spacer(Modifier.weight(1f))
            if (step < 3) {
                AppButton(onClick = { step++ }) { Text(stringResource(R.string.wiz_next)) }
            } else {
                AppButton(onClick = onFinish) { Text(stringResource(R.string.wiz_finish)) }
            }
        }
    }
}
