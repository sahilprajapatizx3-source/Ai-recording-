package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AudioBitrateOption
import com.example.model.AudioSourceOption
import com.example.model.BitrateOption
import com.example.model.CountdownOption
import com.example.model.FrameRateOption
import com.example.model.RecorderSettings
import com.example.model.ResolutionOption
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.ObsidianContainer
import com.example.ui.theme.ObsidianContainerHigh
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: RecorderSettings,
    isRecordingActive: Boolean,
    onSelectFrameRate: (FrameRateOption) -> Unit,
    onSelectResolution: (ResolutionOption) -> Unit,
    onSelectVideoBitrate: (BitrateOption) -> Unit,
    onSelectAudioSource: (AudioSourceOption) -> Unit,
    onSelectAudioBitrate: (AudioBitrateOption) -> Unit,
    onSelectCountdown: (CountdownOption) -> Unit,
    onToggleAutoOverlay: (Boolean) -> Unit,
    onChangeOverlayOpacity: (Float) -> Unit,
    onResetDefaults: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showResetConfirm by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_title).uppercase(),
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White
            )

            // Video Encoder Settings
            SettingsGroupCard(
                title = stringResource(R.string.settings_video_section),
                icon = Icons.Rounded.Videocam
            ) {
                SettingLabel(stringResource(R.string.section_frame_rate))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FrameRateOption.entries.forEach { option ->
                        CrimsonChoiceChip(
                            label = option.label,
                            selected = settings.frameRate == option,
                            enabled = !isRecordingActive,
                            onClick = { onSelectFrameRate(option) },
                            tag = "settings_fps_${option.fps}"
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                SettingLabel(stringResource(R.string.settings_resolution))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ResolutionOption.entries.forEach { option ->
                        CrimsonChoiceChip(
                            label = option.label,
                            selected = settings.resolution == option,
                            enabled = !isRecordingActive,
                            onClick = { onSelectResolution(option) },
                            tag = "settings_res_${option.name.lowercase()}"
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                SettingLabel(stringResource(R.string.settings_bitrate))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BitrateOption.entries.forEach { option ->
                        CrimsonChoiceChip(
                            label = option.label,
                            selected = settings.videoBitrate == option,
                            enabled = !isRecordingActive,
                            onClick = { onSelectVideoBitrate(option) },
                            tag = "settings_bitrate_${option.mbps}"
                        )
                    }
                }
            }

            // Audio Capture Settings
            SettingsGroupCard(
                title = stringResource(R.string.settings_audio_section),
                icon = Icons.Rounded.GraphicEq
            ) {
                SettingLabel(stringResource(R.string.section_audio_engine))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AudioSourceOption.entries.forEach { option ->
                        CrimsonChoiceChip(
                            label = option.shortLabel,
                            selected = settings.audioSource == option,
                            enabled = !isRecordingActive,
                            onClick = { onSelectAudioSource(option) },
                            tag = "settings_audio_${option.name.lowercase()}"
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                SettingLabel(stringResource(R.string.settings_audio_bitrate))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AudioBitrateOption.entries.forEach { option ->
                        CrimsonChoiceChip(
                            label = option.label,
                            selected = settings.audioBitrate == option,
                            enabled = !isRecordingActive && settings.audioSource != AudioSourceOption.MUTE,
                            onClick = { onSelectAudioBitrate(option) },
                            tag = "settings_audio_bitrate_${option.kbps}"
                        )
                    }
                }
            }

            // Floating HUD & Session Settings
            SettingsGroupCard(
                title = stringResource(R.string.settings_hud_section),
                icon = Icons.Rounded.Layers
            ) {
                SettingLabel(stringResource(R.string.settings_countdown))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CountdownOption.entries.forEach { option ->
                        CrimsonChoiceChip(
                            label = option.label,
                            selected = settings.countdown == option,
                            enabled = !isRecordingActive,
                            onClick = { onSelectCountdown(option) },
                            tag = "settings_countdown_${option.seconds}"
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = stringResource(R.string.settings_auto_overlay),
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                        Text(
                            text = stringResource(R.string.settings_auto_overlay_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.autoShowFloatingControls,
                        onCheckedChange = onToggleAutoOverlay,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = CrimsonPrimary,
                            uncheckedTrackColor = ObsidianContainerHigh
                        ),
                        modifier = Modifier.testTag("settings_auto_overlay_switch")
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.settings_overlay_opacity),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    Text(
                        text = "${(settings.overlayOpacity * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = CrimsonBright
                    )
                }
                Slider(
                    value = settings.overlayOpacity,
                    onValueChange = onChangeOverlayOpacity,
                    valueRange = 0.45f..1.0f,
                    colors = SliderDefaults.colors(
                        thumbColor = CrimsonBright,
                        activeTrackColor = CrimsonPrimary,
                        inactiveTrackColor = ObsidianContainerHigh
                    ),
                    modifier = Modifier.testTag("settings_overlay_opacity_slider")
                )
            }

            // Start Over & Reset Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = ObsidianContainer),
                border = BorderStroke(1.dp, CrimsonPrimary.copy(alpha = 0.55f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_start_over_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White
                    )
                    Text(
                        text = stringResource(R.string.settings_start_over_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = { showResetConfirm = true },
                        enabled = !isRecordingActive,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_reset_defaults_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.2.dp, CrimsonPrimary),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonBright)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.action_start_over).uppercase(),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            containerColor = ObsidianContainer,
            titleContentColor = Color.White,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            title = {
                Text(
                    text = stringResource(R.string.settings_reset_confirm_title),
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.settings_reset_confirm_msg),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetConfirm = false
                        onResetDefaults()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                    modifier = Modifier.testTag("confirm_settings_reset_button")
                ) {
                    Text(stringResource(R.string.action_start_over))
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        )
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = ObsidianContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = CrimsonBright,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = CrimsonBright
                )
            }
            content()
        }
    }
}

@Composable
private fun SettingLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun CrimsonChoiceChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    Surface(
        modifier = Modifier
            .alpha(if (enabled) 1f else 0.55f)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .minimumInteractiveComponentSize()
            .testTag(tag),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) CrimsonContainer else ObsidianContainerHigh,
        border = BorderStroke(
            width = if (selected) 1.3.dp else 1.dp,
            color = if (selected) CrimsonBright else MaterialTheme.colorScheme.outline
        )
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
