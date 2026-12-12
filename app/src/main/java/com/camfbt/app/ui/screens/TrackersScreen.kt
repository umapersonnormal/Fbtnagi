package com.camfbt.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.camfbt.app.R
import com.camfbt.app.config.AppSettings
import com.camfbt.app.service.SessionStatus
import com.camfbt.app.service.TestTrackerState
import com.camfbt.app.trackers.TrackerId
import com.camfbt.app.ui.components.Hint
import com.camfbt.app.ui.components.SectionCard
import com.camfbt.app.ui.components.SegmentedChoice
import com.camfbt.app.ui.components.SettingSwitch
import com.camfbt.app.ui.theme.OkColor

/** Nome do tracker na tela. */
@Composable
fun trackerName(id: TrackerId): String = stringResource(
    when (id) {
        TrackerId.HIP -> R.string.tr_hip
        TrackerId.CHEST -> R.string.tr_chest
        TrackerId.LEFT_FOOT -> R.string.tr_left_foot
        TrackerId.RIGHT_FOOT -> R.string.tr_right_foot
        TrackerId.LEFT_KNEE -> R.string.tr_left_knee
        TrackerId.RIGHT_KNEE -> R.string.tr_right_knee
        TrackerId.LEFT_ELBOW -> R.string.tr_left_elbow
        TrackerId.RIGHT_ELBOW -> R.string.tr_right_elbow
    },
)

/** Tela Trackers: liga/desliga cada um, cabeça, chão, frequência e tracker de teste. */
@Composable
fun TrackersScreen(
    settings: AppSettings,
    sessionStatus: SessionStatus,
    test: TestTrackerState,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onSendTest: () -> Unit,
    onStopTest: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard(stringResource(R.string.trackers_title)) {
            Hint(stringResource(R.string.trackers_desc, settings.enabledTrackers.size))
            for (id in TrackerId.entries) {
                SettingSwitch(
                    title = "${trackerName(id)}  (#${id.oscIndex})",
                    description = null,
                    checked = id in settings.enabledTrackers,
                    onChange = { on -> onUpdate { s -> s.copy(enabledTrackers = if (on) s.enabledTrackers + id else s.enabledTrackers - id) } },
                )
            }
            OutlinedButton(onClick = { onUpdate { it.copy(enabledTrackers = TrackerId.entries.filter { t -> t.defaultEnabled }.toSet()) } }) {
                Text(stringResource(R.string.trackers_default))
            }
        }

        SectionCard(stringResource(R.string.alignment_title)) {
            SettingSwitch(
                stringResource(R.string.head_pos), stringResource(R.string.head_pos_desc), settings.sendHeadPosition,
                { v -> onUpdate { it.copy(sendHeadPosition = v) } },
            )
            SettingSwitch(
                stringResource(R.string.ground_lock), stringResource(R.string.ground_lock_desc), settings.groundLock,
                { v -> onUpdate { it.copy(groundLock = v) } },
            )
            SettingSwitch(
                stringResource(R.string.root_motion), stringResource(R.string.root_motion_desc), settings.trackRootMotion,
                { v -> onUpdate { it.copy(trackRootMotion = v) } },
            )
        }

        SectionCard(stringResource(R.string.send_rate_title)) {
            SegmentedChoice(listOf(30, 45, 60), settings.sendRateHz, { "$it Hz" }) { v -> onUpdate { it.copy(sendRateHz = v) } }
            Hint(stringResource(R.string.send_rate_desc))
            if (settings.economyMode) Hint(stringResource(R.string.send_rate_economy))
        }

        SectionCard(stringResource(R.string.test_tracker_title)) {
            Hint(stringResource(R.string.test_tracker_desc))
            if (!test.running) {
                Button(onClick = onSendTest, enabled = sessionStatus != SessionStatus.RUNNING, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.btn_test_tracker))
                }
            } else {
                Button(onClick = onStopTest, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.btn_stop_test, test.secondsLeft))
                }
            }
            when {
                test.error != null -> Text(stringResource(R.string.status_error, test.error), color = MaterialTheme.colorScheme.error)
                test.running -> Text(stringResource(R.string.test_running, test.secondsLeft, test.packets), color = MaterialTheme.colorScheme.primary)
                test.finished -> Text(stringResource(R.string.test_done, test.packets), color = OkColor)
            }
        }
    }
}
