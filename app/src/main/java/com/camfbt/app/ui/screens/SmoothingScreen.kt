package com.camfbt.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.camfbt.app.R
import com.camfbt.app.config.AppSettings
import com.camfbt.app.config.FilterSettings
import com.camfbt.app.ui.components.Hint
import com.camfbt.app.ui.components.SectionCard
import com.camfbt.app.ui.components.SliderSetting

/** Tela Suavização: predefinições e controles do filtro One Euro, zona morta, previsão e saltos. */
@Composable
fun SmoothingScreen(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    val f = settings.filter
    fun setF(change: (FilterSettings) -> FilterSettings) = onUpdate { it.copy(filter = change(it.filter)) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard(stringResource(R.string.smooth_presets)) {
            Hint(stringResource(R.string.smooth_presets_desc))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { setF { FilterSettings.SMOOTH } }) { Text(stringResource(R.string.preset_smooth)) }
                OutlinedButton(onClick = { setF { FilterSettings.BALANCED } }) { Text(stringResource(R.string.preset_balanced)) }
                OutlinedButton(onClick = { setF { FilterSettings.RESPONSIVE } }) { Text(stringResource(R.string.preset_fast)) }
            }
        }

        SectionCard(stringResource(R.string.smooth_position)) {
            SliderSetting(
                stringResource(R.string.min_cutoff), stringResource(R.string.min_cutoff_desc),
                f.posMinCutoff, 0.05f..5f, "%.2f Hz".format(f.posMinCutoff), { v -> setF { it.copy(posMinCutoff = v) } },
            )
            SliderSetting(
                stringResource(R.string.beta), stringResource(R.string.beta_desc),
                f.posBeta, 0f..5f, "%.2f".format(f.posBeta), { v -> setF { it.copy(posBeta = v) } },
            )
        }
        SectionCard(stringResource(R.string.smooth_rotation)) {
            SliderSetting(
                stringResource(R.string.min_cutoff), stringResource(R.string.min_cutoff_desc),
                f.rotMinCutoff, 0.05f..5f, "%.2f Hz".format(f.rotMinCutoff), { v -> setF { it.copy(rotMinCutoff = v) } },
            )
            SliderSetting(
                stringResource(R.string.beta), stringResource(R.string.beta_desc),
                f.rotBeta, 0f..5f, "%.2f".format(f.rotBeta), { v -> setF { it.copy(rotBeta = v) } },
            )
        }
        SectionCard(stringResource(R.string.smooth_stability)) {
            SliderSetting(
                stringResource(R.string.deadzone_mm), stringResource(R.string.deadzone_desc),
                f.deadzoneMm, 0f..15f, "%.1f mm".format(f.deadzoneMm), { v -> setF { it.copy(deadzoneMm = v) } },
            )
            SliderSetting(
                stringResource(R.string.deadzone_deg), stringResource(R.string.deadzone_desc),
                f.deadzoneDeg, 0f..5f, "%.1f°".format(f.deadzoneDeg), { v -> setF { it.copy(deadzoneDeg = v) } },
            )
            SliderSetting(
                stringResource(R.string.prediction), stringResource(R.string.prediction_desc),
                f.predictionMs, 0f..80f, "%.0f ms".format(f.predictionMs), { v -> setF { it.copy(predictionMs = v) } },
            )
            SliderSetting(
                stringResource(R.string.max_speed), stringResource(R.string.max_speed_desc),
                f.maxSpeedMps, 2f..15f, "%.1f m/s".format(f.maxSpeedMps), { v -> setF { it.copy(maxSpeedMps = v) } },
            )
            SliderSetting(
                stringResource(R.string.vis_threshold), stringResource(R.string.vis_threshold_desc),
                settings.visibilityThreshold, 0.2f..0.9f, "%.2f".format(settings.visibilityThreshold),
                { v -> onUpdate { it.copy(visibilityThreshold = v) } },
            )
        }
    }
}
