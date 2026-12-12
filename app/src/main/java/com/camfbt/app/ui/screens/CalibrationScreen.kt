package com.camfbt.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.camfbt.app.R
import com.camfbt.app.calibration.Calibration
import com.camfbt.app.config.AppSettings
import com.camfbt.app.service.CalibrationState
import com.camfbt.app.service.SessionStatus
import com.camfbt.app.ui.components.Hint
import com.camfbt.app.ui.components.SectionCard
import com.camfbt.app.ui.components.SegmentedChoice
import com.camfbt.app.ui.components.SettingSwitch
import com.camfbt.app.ui.components.SliderSetting
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt

/** Tela de calibração: altura, contagem, voz/vibração, botão grande e passos no VRChat. */
@Composable
fun CalibrationScreen(
    settings: AppSettings,
    sessionStatus: SessionStatus,
    calibration: Calibration,
    calState: CalibrationState,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onCalibrate: () -> Unit,
    onReset: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard(stringResource(R.string.cal_how_title)) {
            Hint(stringResource(R.string.cal_how_body))
        }

        SectionCard(stringResource(R.string.cal_body_title)) {
            val cm = (settings.userHeightM * 100).roundToInt()
            SliderSetting(
                title = stringResource(R.string.cal_height),
                description = stringResource(R.string.cal_height_desc),
                value = cm.toFloat(),
                range = 120f..220f,
                valueText = "$cm cm",
                onChange = { v -> onUpdate { it.copy(userHeightM = v.roundToInt() / 100f) } },
            )
            Text(stringResource(R.string.cal_delay), style = MaterialTheme.typography.bodyLarge)
            SegmentedChoice(listOf(3, 5, 10), settings.calibrationDelaySec, { "$it s" }) { v -> onUpdate { it.copy(calibrationDelaySec = v) } }
            SettingSwitch(stringResource(R.string.cal_voice), stringResource(R.string.cal_voice_desc), settings.voiceCues, { v -> onUpdate { it.copy(voiceCues = v) } })
            SettingSwitch(stringResource(R.string.cal_vibrate), null, settings.vibration, { v -> onUpdate { it.copy(vibration = v) } })
            SettingSwitch(
                stringResource(R.string.cal_head_align),
                stringResource(R.string.cal_head_align_desc),
                settings.sendHeadRotationOnCalibrate,
                { v -> onUpdate { it.copy(sendHeadRotationOnCalibrate = v) } },
            )
        }

        Button(
            onClick = onCalibrate,
            enabled = sessionStatus == SessionStatus.RUNNING &&
                calState !is CalibrationState.Countdown && calState != CalibrationState.Capturing,
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
            modifier = Modifier.fillMaxWidth().height(72.dp),
        ) {
            Text(stringResource(R.string.btn_calibrate_in, settings.calibrationDelaySec), fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        if (sessionStatus != SessionStatus.RUNNING) Hint(stringResource(R.string.cal_need_session))
        CalibrationStatusText(calState)

        SectionCard(stringResource(R.string.cal_current_title)) {
            if (calibration.calibrated) {
                Hint(
                    stringResource(
                        R.string.cal_current_body,
                        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(calibration.timestampMs)),
                        calibration.measuredHeightM,
                        calibration.scale,
                    ),
                )
            } else {
                Hint(stringResource(R.string.cal_none))
            }
            OutlinedButton(onClick = onReset, enabled = calibration.calibrated) { Text(stringResource(R.string.btn_reset_cal)) }
        }

        SectionCard(stringResource(R.string.cal_vrchat_title)) {
            Hint(stringResource(R.string.cal_vrchat_body))
        }
    }
}
