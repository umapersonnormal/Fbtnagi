package com.camfbt.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.camfbt.app.BuildConfig
import com.camfbt.app.R
import com.camfbt.app.config.AppLanguage
import com.camfbt.app.config.AppSettings
import com.camfbt.app.config.CameraFacing
import com.camfbt.app.config.CameraResolution
import com.camfbt.app.config.PoseModel
import com.camfbt.app.pose.SimMotion
import com.camfbt.app.service.Metrics
import com.camfbt.app.ui.components.Hint
import com.camfbt.app.ui.components.SectionCard
import com.camfbt.app.ui.components.SegmentedChoice
import com.camfbt.app.ui.components.SettingSwitch
import com.camfbt.app.ui.theme.WarnColor

/** Tela Avançado: câmera, IA, modo econômico, simulação, idioma, privacidade. */
@Composable
fun AdvancedScreen(
    settings: AppSettings,
    metrics: Metrics,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onCameraSettingChanged: () -> Unit,
    onLanguage: (AppLanguage) -> Unit,
    onRunWizard: () -> Unit,
    onResetSettings: () -> Unit,
) {
    fun cam(change: (AppSettings) -> AppSettings) {
        onUpdate(change)
        onCameraSettingChanged()
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard(stringResource(R.string.adv_camera)) {
            Text(stringResource(R.string.adv_facing), style = MaterialTheme.typography.labelLarge)
            SegmentedChoice(CameraFacing.entries, settings.facing, {
                stringResource(if (it == CameraFacing.FRONT) R.string.facing_front else R.string.facing_back)
            }) { v -> cam { it.copy(facing = v, mirrorPreview = v == CameraFacing.FRONT) } }
            Text(stringResource(R.string.adv_resolution), style = MaterialTheme.typography.labelLarge)
            SegmentedChoice(CameraResolution.entries, settings.resolution, { "${it.width}×${it.height}" }) { v -> cam { it.copy(resolution = v) } }
            Text(stringResource(R.string.adv_fps), style = MaterialTheme.typography.labelLarge)
            SegmentedChoice(listOf(15, 24, 30, 60), settings.cameraFps, { "$it" }) { v -> cam { it.copy(cameraFps = v) } }
            Hint(stringResource(R.string.adv_fps_desc))
            SettingSwitch(stringResource(R.string.adv_mirror), stringResource(R.string.adv_mirror_desc), settings.mirrorPreview, { v -> onUpdate { it.copy(mirrorPreview = v) } })
            SettingSwitch(stringResource(R.string.adv_swap), stringResource(R.string.adv_swap_desc), settings.swapLeftRight, { v -> onUpdate { it.copy(swapLeftRight = v) } })
        }

        SectionCard(stringResource(R.string.adv_ai)) {
            SegmentedChoice(PoseModel.entries, settings.model, {
                stringResource(
                    when (it) {
                        PoseModel.LITE -> R.string.model_lite
                        PoseModel.FULL -> R.string.model_full
                        PoseModel.HEAVY -> R.string.model_heavy
                    },
                )
            }) { v -> onUpdate { it.copy(model = v) } }
            Hint(stringResource(R.string.adv_model_desc))
            SettingSwitch(stringResource(R.string.adv_gpu), stringResource(R.string.adv_gpu_desc), settings.useGpu, { v -> onUpdate { it.copy(useGpu = v) } })
            SettingSwitch(stringResource(R.string.adv_economy), stringResource(R.string.adv_economy_desc), settings.economyMode, { v -> cam { it.copy(economyMode = v) } })
            if (metrics.thermalStatus >= 2 || metrics.batteryTempC >= 40f) Hint(stringResource(R.string.warn_hot), WarnColor)
        }

        SectionCard(stringResource(R.string.adv_sim)) {
            SegmentedChoice(SimMotion.entries, settings.simMotion, {
                stringResource(
                    when (it) {
                        SimMotion.STAND -> R.string.sim_stand
                        SimMotion.SQUAT -> R.string.sim_squat
                        SimMotion.MARCH -> R.string.sim_march
                        SimMotion.MIXED -> R.string.sim_mixed
                    },
                )
            }) { v -> onUpdate { it.copy(simMotion = v) } }
            Hint(stringResource(R.string.adv_sim_desc))
        }

        SectionCard(stringResource(R.string.adv_screen)) {
            SettingSwitch(stringResource(R.string.adv_keep_on), stringResource(R.string.adv_keep_on_desc), settings.keepScreenOn, { v -> onUpdate { it.copy(keepScreenOn = v) } })
            Text(stringResource(R.string.adv_language), style = MaterialTheme.typography.labelLarge)
            SegmentedChoice(AppLanguage.entries, settings.language, {
                stringResource(
                    when (it) {
                        AppLanguage.SYSTEM -> R.string.lang_system
                        AppLanguage.PT_BR -> R.string.lang_pt
                        AppLanguage.EN -> R.string.lang_en
                    },
                )
            }) { v ->
                onUpdate { it.copy(language = v) }
                onLanguage(v)
            }
            OutlinedButton(onClick = onRunWizard) { Text(stringResource(R.string.btn_wizard_again)) }
            OutlinedButton(onClick = onResetSettings) { Text(stringResource(R.string.btn_reset_settings)) }
        }

        SectionCard(stringResource(R.string.adv_privacy)) {
            Hint(stringResource(R.string.privacy_body))
            Hint(stringResource(R.string.privacy_telemetry, metrics.telemetryDiscarded))
            Hint(stringResource(R.string.version_label, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE))
        }
    }
}
