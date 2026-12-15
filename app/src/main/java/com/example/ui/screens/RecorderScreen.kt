package com.example.ui.screens

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HeadsetMic
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AudioSourceOption
import com.example.model.FrameRateOption
import com.example.model.LiveRecordingState
import com.example.model.RecorderSettings
import com.example.model.RecordingPhase
import com.example.recorder.formatElapsedTime
import com.example.ui.theme.AmberPaused
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonDeep
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.ObsidianContainer
import com.example.ui.theme.ObsidianContainerHigh
import com.example.ui.theme.ObsidianVoid

@Composable
fun RecorderScreen(
    settings: RecorderSettings,
    liveState: LiveRecordingState,
    hasOverlayPermission: Boolean,
    deviceMaxRefreshHz: Int,
    onStartClick: () -> Unit,
    onPauseClick: () -> Unit,
    onResumeClick: () -> Unit,
    onStopClick: () -> Unit,
    onStartOverClick: () -> Unit,
    onResetDefaultsClick: () -> Unit,
    onSelectFrameRate: (FrameRateOption) -> Unit,
    onSelectAudioSource: (AudioSourceOption) -> Unit,
    onToggleOverlayClick: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onOpenBoosterClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showStartOverDialog by remember { mutableStateOf(false) }
    var showIdleResetDialog by remember { mutableStateOf(false) }

    val scrollState = rememberScrollState()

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
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            TopBrandHeader(
                liveState = liveState,
                deviceMaxRefreshHz = deviceMaxRefreshHz,
                onOpenBoosterClick = onOpenBoosterClick
            )

            HeroCaptureDeck(
                settings = settings,
                liveState = liveState,
                onStartClick = onStartClick,
                onPauseClick = onPauseClick,
                onResumeClick = onResumeClick,
                onStopClick = onStopClick,
                onStartOverRequest = {
                    if (liveState.isSessionActive) {
                        showStartOverDialog = true
                    } else {
                        showIdleResetDialog = true
                    }
                }
            )

            FrameRateSelectorSection(
                selectedFps = settings.frameRate,
                deviceMaxRefreshHz = deviceMaxRefreshHz,
                lockedDuringRecording = liveState.isSessionActive,
                onSelectFrameRate = onSelectFrameRate
            )

            AudioEngineSection(
                selectedAudio = settings.audioSource,
                lockedDuringRecording = liveState.isSessionActive,
                onSelectAudioSource = onSelectAudioSource
            )

            FloatingControlsCard(
                hasOverlayPermission = hasOverlayPermission,
                isOverlayVisible = liveState.isOverlayVisible,
                activeFps = liveState.activeFps,
                onToggleOverlay = onToggleOverlayClick,
                onRequestPermission = onRequestOverlayPermission
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showStartOverDialog) {
        AlertDialog(
            onDismissRequest = { showStartOverDialog = false },
            containerColor = ObsidianContainer,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.RestartAlt,
                    contentDescription = null,
                    tint = CrimsonBright
                )
            },
            title = {
                Text(
                    text = stringResource(R.string.start_over_dialog_title),
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.start_over_dialog_message),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showStartOverDialog = false
                        onStartOverClick()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                    modifier = Modifier.testTag("confirm_start_over_button")
                ) {
                    Text(stringResource(R.string.action_start_over))
                }
            },
            dismissButton = {
                TextButton(onClick = { showStartOverDialog = false }) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        )
    }

    if (showIdleResetDialog) {
        AlertDialog(
            onDismissRequest = { showIdleResetDialog = false },
            containerColor = ObsidianContainer,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    tint = CrimsonBright
                )
            },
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
                        showIdleResetDialog = false
                        onResetDefaultsClick()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                    modifier = Modifier.testTag("confirm_reset_defaults_button")
                ) {
                    Text(stringResource(R.string.action_start_over))
                }
            },
            dismissButton = {
                TextButton(onClick = { showIdleResetDialog = false }) {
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
private fun TopBrandHeader(
    liveState: LiveRecordingState,
    deviceMaxRefreshHz: Int,
    onOpenBoosterClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(CrimsonPrimary, CrimsonDeep)
                        )
                    )
                    .border(1.dp, CrimsonBright.copy(alpha = 0.55f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.SportsEsports,
                    contentDescription = stringResource(R.string.app_name),
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column {
                Text(
                    text = stringResource(R.string.app_name).uppercase(),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = stringResource(R.string.app_subtitle),
                    style = MaterialTheme.typography.labelSmall,
                    color = CrimsonBright
                )
            }
        }

        Surface(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .clickable(onClick = onOpenBoosterClick)
                .testTag("header_thermal_booster_chip"),
            shape = RoundedCornerShape(50),
            color = ObsidianContainer,
            border = BorderStroke(
                1.dp,
                if (liveState.liveTempCelsius >= 40f) CrimsonBright else EmeraldReady.copy(alpha = 0.7f)
            )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (liveState.liveTempCelsius >= 40f) CrimsonBright else EmeraldReady)
                )
                Text(
                    text = String.format(java.util.Locale.US, "%.0f°C • %dHz", liveState.liveTempCelsius, deviceMaxRefreshHz),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun HeroCaptureDeck(
    settings: RecorderSettings,
    liveState: LiveRecordingState,
    onStartClick: () -> Unit,
    onPauseClick: () -> Unit,
    onResumeClick: () -> Unit,
    onStopClick: () -> Unit,
    onStartOverRequest: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "rec_pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(750, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    val phase = liveState.phase
    val borderColor = when (phase) {
        is RecordingPhase.Recording -> CrimsonBright
        is RecordingPhase.Paused -> AmberPaused
        is RecordingPhase.Countdown -> CrimsonPrimary
        else -> CrimsonPrimary.copy(alpha = 0.75f)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = ObsidianContainer),
        border = BorderStroke(1.3.dp, borderColor)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // Free Fire-inspired Battle Royale tactical poster background
            Image(
                painter = painterResource(id = R.drawable.img_battle_royale_poster_1797341010984),
                contentDescription = "Battle Royale Tactical Poster",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .alpha(0.45f)
            )

            // Deep obsidian + subtle crimson radial glow scrim
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawBehind {
                        val glowColor = when (phase) {
                            is RecordingPhase.Recording -> CrimsonPrimary.copy(alpha = 0.24f * pulseAlpha)
                            is RecordingPhase.Paused -> AmberPaused.copy(alpha = 0.16f)
                            else -> CrimsonPrimary.copy(alpha = 0.14f)
                        }
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(glowColor, Color.Transparent),
                                center = Offset(size.width * 0.5f, size.height * 0.32f),
                                radius = size.maxDimension * 0.72f
                            )
                        )
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    ObsidianVoid.copy(alpha = 0.48f),
                                    ObsidianVoid.copy(alpha = 0.90f)
                                )
                            )
                        )
                    }
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Status Pill Row
                val statusLabel = when (phase) {
                    is RecordingPhase.Idle -> stringResource(R.string.status_ready)
                    is RecordingPhase.Countdown -> stringResource(R.string.status_countdown, phase.secondsRemaining)
                    is RecordingPhase.Recording -> stringResource(R.string.status_recording)
                    is RecordingPhase.Paused -> stringResource(R.string.status_paused)
                    is RecordingPhase.Saving -> stringResource(R.string.status_saving)
                }
                val dotColor = when (phase) {
                    is RecordingPhase.Recording -> CrimsonBright.copy(alpha = pulseAlpha)
                    is RecordingPhase.Paused -> AmberPaused
                    is RecordingPhase.Countdown -> CrimsonPrimary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = ObsidianVoid.copy(alpha = 0.75f),
                    border = BorderStroke(1.dp, borderColor.copy(alpha = 0.7f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // Giant Monospace Timer or Countdown
                AnimatedContent(targetState = phase, label = "timer_display") { targetPhase ->
                    when (targetPhase) {
                        is RecordingPhase.Countdown -> {
                            Text(
                                text = "0${targetPhase.secondsRemaining}",
                                style = MaterialTheme.typography.displayLarge,
                                color = CrimsonBright
                            )
                        }
                        else -> {
                            Text(
                                text = formatElapsedTime(liveState.elapsedMs),
                                style = MaterialTheme.typography.displayLarge,
                                color = when (targetPhase) {
                                    is RecordingPhase.Paused -> AmberPaused
                                    is RecordingPhase.Recording -> Color.White
                                    else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f)
                                }
                            )
                        }
                    }
                }

                // Live Telemetry Specs Strip
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TelemetryChip(
                        text = "${if (liveState.isSessionActive) liveState.activeFps else settings.frameRate.fps} FPS",
                        highlighted = settings.frameRate == FrameRateOption.FPS_120
                    )
                    TelemetryChip(text = settings.resolution.badge)
                    TelemetryChip(text = settings.audioSource.shortLabel.uppercase())
                }

                // Transport Controls
                when (phase) {
                    is RecordingPhase.Idle -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = onStartClick,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(56.dp)
                                    .testTag("start_recording_button"),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CrimsonPrimary,
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 20.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FiberManualRecord,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "START RECORDING",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }

                            OutlinedButton(
                                onClick = onStartOverRequest,
                                modifier = Modifier
                                    .height(56.dp)
                                    .testTag("idle_start_over_button"),
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RestartAlt,
                                    contentDescription = stringResource(R.string.action_start_over),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }

                    is RecordingPhase.Countdown -> {
                        OutlinedButton(
                            onClick = onStopClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("cancel_countdown_button"),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.2.dp, CrimsonBright),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonBright)
                        ) {
                            Icon(imageVector = Icons.Rounded.Stop, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.action_cancel).uppercase(), style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    is RecordingPhase.Recording, is RecordingPhase.Paused -> {
                        val isPaused = phase is RecordingPhase.Paused
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = if (isPaused) onResumeClick else onPauseClick,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(54.dp)
                                        .testTag("pause_resume_button"),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = if (isPaused) AmberPaused else ObsidianContainerHigh,
                                        contentColor = if (isPaused) ObsidianVoid else Color.White
                                    )
                                ) {
                                    Icon(
                                        imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                        contentDescription = null
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(
                                            if (isPaused) R.string.action_resume else R.string.action_pause
                                        ).uppercase(),
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }

                                Button(
                                    onClick = onStopClick,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(54.dp)
                                        .testTag("stop_recording_button"),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CrimsonPrimary,
                                        contentColor = Color.White
                                    )
                                ) {
                                    Icon(imageVector = Icons.Rounded.Stop, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.action_stop).uppercase(),
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = onStartOverRequest,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("start_over_recording_button"),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, CrimsonPrimary.copy(alpha = 0.65f)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = CrimsonContainer.copy(alpha = 0.45f),
                                    contentColor = CrimsonBright
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RestartAlt,
                                    contentDescription = null,
                                    modifier = Modifier.size(19.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.action_start_over).uppercase(),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }

                    is RecordingPhase.Saving -> {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp),
                            shape = RoundedCornerShape(16.dp),
                            color = ObsidianContainerHigh
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = stringResource(R.string.status_saving),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = CrimsonBright
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryChip(text: String, highlighted: Boolean = false) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (highlighted) CrimsonContainer else ObsidianContainerHigh.copy(alpha = 0.85f),
        border = BorderStroke(
            1.dp,
            if (highlighted) CrimsonPrimary else MaterialTheme.colorScheme.outline
        )
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = if (highlighted) CrimsonBright else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun FrameRateSelectorSection(
    selectedFps: FrameRateOption,
    deviceMaxRefreshHz: Int,
    lockedDuringRecording: Boolean,
    onSelectFrameRate: (FrameRateOption) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Speed,
                    contentDescription = null,
                    tint = CrimsonBright,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.section_frame_rate),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = if (deviceMaxRefreshHz >= 120) "120Hz Panel Ready" else "Panel: ${deviceMaxRefreshHz}Hz",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            FpsOptionCard(
                option = FrameRateOption.FPS_60,
                subtitle = stringResource(R.string.fps_60_desc),
                badge = "STABLE",
                selected = selectedFps == FrameRateOption.FPS_60,
                enabled = !lockedDuringRecording,
                onClick = { onSelectFrameRate(FrameRateOption.FPS_60) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("fps_60_card")
            )
            FpsOptionCard(
                option = FrameRateOption.FPS_120,
                subtitle = stringResource(R.string.fps_120_desc),
                badge = "PRO",
                selected = selectedFps == FrameRateOption.FPS_120,
                enabled = !lockedDuringRecording,
                onClick = { onSelectFrameRate(FrameRateOption.FPS_120) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("fps_120_card")
            )
        }
    }
}

@Composable
private fun FpsOptionCard(
    option: FrameRateOption,
    subtitle: String,
    badge: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor = if (selected) CrimsonContainer else ObsidianContainer
    val borderColor = if (selected) CrimsonBright else MaterialTheme.colorScheme.outline

    Card(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.6f)
            .clip(MaterialTheme.shapes.large)
            .clickable(enabled = enabled, onClick = onClick)
            .minimumInteractiveComponentSize(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (selected) CrimsonPrimary else ObsidianContainerHigh
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Selected",
                        tint = CrimsonBright,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Text(
                text = option.label,
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AudioEngineSection(
    selectedAudio: AudioSourceOption,
    lockedDuringRecording: Boolean,
    onSelectAudioSource: (AudioSourceOption) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = CrimsonBright,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.section_audio_engine),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) "Internal Capture Ready" else "Android 10+ for Internal",
                style = MaterialTheme.typography.labelSmall,
                color = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) EmeraldReady else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AudioChoiceTile(
                    title = stringResource(R.string.audio_internal),
                    icon = Icons.Rounded.SportsEsports,
                    selected = selectedAudio == AudioSourceOption.INTERNAL_GAME,
                    enabled = !lockedDuringRecording,
                    onClick = { onSelectAudioSource(AudioSourceOption.INTERNAL_GAME) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("audio_internal_button")
                )
                AudioChoiceTile(
                    title = stringResource(R.string.audio_internal_mic),
                    icon = Icons.Rounded.HeadsetMic,
                    selected = selectedAudio == AudioSourceOption.INTERNAL_AND_MIC,
                    enabled = !lockedDuringRecording,
                    onClick = { onSelectAudioSource(AudioSourceOption.INTERNAL_AND_MIC) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("audio_internal_mic_button")
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AudioChoiceTile(
                    title = stringResource(R.string.audio_mic),
                    icon = Icons.Rounded.Mic,
                    selected = selectedAudio == AudioSourceOption.MIC_ONLY,
                    enabled = !lockedDuringRecording,
                    onClick = { onSelectAudioSource(AudioSourceOption.MIC_ONLY) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("audio_mic_button")
                )
                AudioChoiceTile(
                    title = stringResource(R.string.audio_mute),
                    icon = Icons.Rounded.VolumeOff,
                    selected = selectedAudio == AudioSourceOption.MUTE,
                    enabled = !lockedDuringRecording,
                    onClick = { onSelectAudioSource(AudioSourceOption.MUTE) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("audio_mute_button")
                )
            }
        }
    }
}

@Composable
private fun AudioChoiceTile(
    title: String,
    icon: ImageVector,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.6f)
            .clip(MaterialTheme.shapes.medium)
            .clickable(enabled = enabled, onClick = onClick)
            .minimumInteractiveComponentSize(),
        shape = MaterialTheme.shapes.medium,
        color = if (selected) CrimsonContainer else ObsidianContainer,
        border = BorderStroke(
            width = if (selected) 1.4.dp else 1.dp,
            color = if (selected) CrimsonPrimary else MaterialTheme.colorScheme.outline
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = if (selected) CrimsonBright else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FloatingControlsCard(
    hasOverlayPermission: Boolean,
    isOverlayVisible: Boolean,
    activeFps: Int,
    onToggleOverlay: () -> Unit,
    onRequestPermission: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = ObsidianContainer),
        border = BorderStroke(
            1.dp,
            if (isOverlayVisible) CrimsonPrimary else MaterialTheme.colorScheme.outline
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Layers,
                        contentDescription = null,
                        tint = CrimsonBright,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.floating_enable_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White
                    )
                }

                AnimatedVisibility(
                    visible = isOverlayVisible,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = CrimsonContainer,
                        border = BorderStroke(1.dp, CrimsonPrimary)
                    ) {
                        Text(
                            text = stringResource(R.string.floating_active_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = CrimsonBright,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Text(
                text = stringResource(R.string.floating_enable_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Mini tactile visual preview of the floating pill
            Surface(
                shape = RoundedCornerShape(50),
                color = ObsidianVoid,
                border = BorderStroke(1.dp, CrimsonPrimary.copy(alpha = 0.7f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(CrimsonPrimary),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "$activeFps",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                    PreviewMiniChip("PAUSE")
                    PreviewMiniChip("STOP", isCrimson = true)
                    PreviewMiniChip("RESTART")
                }
            }

            if (hasOverlayPermission) {
                Button(
                    onClick = onToggleOverlay,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("toggle_floating_overlay_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isOverlayVisible) ObsidianContainerHigh else CrimsonPrimary,
                        contentColor = Color.White
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Layers,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(
                            if (isOverlayVisible) R.string.floating_hide else R.string.floating_launch
                        ).uppercase(),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            } else {
                OutlinedButton(
                    onClick = onRequestPermission,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("grant_overlay_permission_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.2.dp, CrimsonPrimary),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonBright)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Layers,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.floating_grant_permission).uppercase(),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewMiniChip(label: String, isCrimson: Boolean = false) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (isCrimson) CrimsonDeep else ObsidianContainerHigh
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}
