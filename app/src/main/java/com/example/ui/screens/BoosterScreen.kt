package com.example.ui.screens

import android.text.format.Formatter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.boost.InstalledAppInfo
import com.example.model.CrosshairStyle
import com.example.model.LiveRecordingState
import com.example.model.RecorderSettings
import com.example.model.ThermalLevel
import com.example.ui.BoosterUiState
import com.example.ui.theme.AmberPaused
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.ObsidianContainer
import com.example.ui.theme.ObsidianContainerHigh
import com.example.ui.theme.ObsidianVoid
import java.util.Locale

@Composable
fun BoosterScreen(
    boosterState: BoosterUiState,
    settings: RecorderSettings,
    liveState: LiveRecordingState,
    hasOverlayPermission: Boolean,
    onCleanPhoneNow: () -> Unit,
    onOpenSystemStorage: () -> Unit,
    onToggleNoHeatGuard: (Boolean) -> Unit,
    onToggleAutoCloseBgApps: (Boolean) -> Unit,
    onToggleAutoDnd: (Boolean) -> Unit,
    onRequestDndAccess: () -> Unit,
    onBoostAndLaunchGame: (InstalledAppInfo) -> Unit,
    onTogglePinnedGame: (String) -> Unit,
    onToggleCrosshair: (Boolean) -> Unit,
    onSelectCrosshairStyle: (CrosshairStyle) -> Unit,
    onRequestOverlayPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showAddGameDialog by remember { mutableStateOf(false) }

    val featuredGames = remember(boosterState.allLaunchableApps, settings.pinnedGamePackages) {
        boosterState.allLaunchableApps.filter { app ->
            app.isGame || app.packageName in settings.pinnedGamePackages
        }
    }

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
            Column {
                Text(
                    text = stringResource(R.string.booster_title).uppercase(),
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White
                )
                Text(
                    text = stringResource(R.string.booster_subtitle),
                    style = MaterialTheme.typography.labelSmall,
                    color = CrimsonBright
                )
            }

            // Free Fire-style Battle Royale Tactical Poster Card
            BattleRoyaleHeroPoster(
                boosterState = boosterState,
                isThermalThrottling = liveState.isThermalThrottlingActive
            )

            // No-Heat Thermal Guard Card
            NoHeatThermalCard(
                boosterState = boosterState,
                noHeatGuardEnabled = settings.noHeatGuardEnabled,
                isThermalThrottling = liveState.isThermalThrottlingActive,
                onToggleNoHeatGuard = onToggleNoHeatGuard,
                onCoolAndTrimNow = onCleanPhoneNow
            )

            // Real Phone Cleaner Card
            RealPhoneCleanerCard(
                boosterState = boosterState,
                onCleanNow = onCleanPhoneNow,
                onOpenSystemStorage = onOpenSystemStorage
            )

            // Game Launcher • Auto-Close Background Apps
            GameLauncherCard(
                games = featuredGames,
                isLoading = boosterState.isLoadingApps,
                autoCloseBgApps = settings.autoCloseBgAppsOnLaunch,
                autoDnd = settings.autoDndOnGameLaunch,
                hasDndAccess = boosterState.hasDndAccess,
                onToggleAutoCloseBgApps = onToggleAutoCloseBgApps,
                onToggleAutoDnd = onToggleAutoDnd,
                onRequestDndAccess = onRequestDndAccess,
                onOpenAddGame = { showAddGameDialog = true },
                onBoostAndLaunch = onBoostAndLaunchGame
            )

            // Pro Aim Crosshair HUD Card
            ProCrosshairCard(
                crosshairEnabled = settings.crosshairEnabled && liveState.isCrosshairVisible,
                selectedStyle = settings.crosshairStyle,
                hasOverlayPermission = hasOverlayPermission,
                onToggleCrosshair = onToggleCrosshair,
                onSelectStyle = onSelectCrosshairStyle,
                onRequestOverlayPermission = onRequestOverlayPermission
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showAddGameDialog) {
        AddGamePickerDialog(
            apps = boosterState.allLaunchableApps,
            pinnedPackages = settings.pinnedGamePackages,
            onTogglePin = onTogglePinnedGame,
            onDismiss = { showAddGameDialog = false }
        )
    }
}

@Composable
private fun BattleRoyaleHeroPoster(
    boosterState: BoosterUiState,
    isThermalThrottling: Boolean
) {
    val telemetry = boosterState.telemetry
    val tempColor = when (telemetry.thermalLevel) {
        ThermalLevel.COOL -> EmeraldReady
        ThermalLevel.OPTIMAL -> Color(0xFF4CD964)
        ThermalLevel.WARM -> AmberPaused
        ThermalLevel.HOT -> CrimsonBright
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("battle_royale_poster_card"),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = ObsidianContainer),
        border = BorderStroke(1.3.dp, CrimsonPrimary)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_battle_royale_poster_1797341010984),
                contentDescription = "Battle Royale Gaming Poster",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            // Dramatic dark bottom gradient for crisp text contrast
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                ObsidianVoid.copy(alpha = 0.25f),
                                Color.Transparent,
                                ObsidianVoid.copy(alpha = 0.92f)
                            )
                        )
                    )
            )

            // Top telemetry overlay pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = CrimsonPrimary
                ) {
                    Text(
                        text = stringResource(R.string.poster_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = ObsidianVoid.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, tempColor.copy(alpha = 0.8f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Thermostat,
                            contentDescription = null,
                            tint = tempColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = String.format(Locale.US, "%.1f°C • %s", telemetry.batteryTempCelsius,
                                if (isThermalThrottling) "COOLING" else telemetry.thermalLevel.label),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                }
            }

            // Bottom poster headline
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.poster_headline),
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White
                )
                Text(
                    text = stringResource(R.string.poster_subline),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

@Composable
private fun NoHeatThermalCard(
    boosterState: BoosterUiState,
    noHeatGuardEnabled: Boolean,
    isThermalThrottling: Boolean,
    onToggleNoHeatGuard: (Boolean) -> Unit,
    onCoolAndTrimNow: () -> Unit
) {
    val t = boosterState.telemetry
    val tempColor = when (t.thermalLevel) {
        ThermalLevel.COOL, ThermalLevel.OPTIMAL -> EmeraldReady
        ThermalLevel.WARM -> AmberPaused
        ThermalLevel.HOT -> CrimsonBright
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = ObsidianContainer),
        border = BorderStroke(1.dp, if (isThermalThrottling) CrimsonBright else MaterialTheme.colorScheme.outline)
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
                        imageVector = Icons.Rounded.AcUnit,
                        contentDescription = null,
                        tint = tempColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.thermal_section_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = CrimsonBright
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = ObsidianContainerHigh
                ) {
                    Text(
                        text = "BAT ${t.batteryLevel}%${if (t.isCharging) " ⚡" else ""}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (t.isCharging) AmberPaused else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Live Temperature Gauge Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = String.format(Locale.US, "%.1f°C", t.batteryTempCelsius),
                    style = MaterialTheme.typography.displaySmall,
                    color = tempColor
                )
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (isThermalThrottling) "BITRATE AUTO-COOLED" else t.thermalLevel.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = tempColor
                    )
                    if (t.isCharging) {
                        Text(
                            text = "Unplug charger for lowest heat",
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberPaused
                        )
                    }
                }
            }

            LinearProgressIndicator(
                progress = { ((t.batteryTempCelsius - 25f) / 25f).coerceIn(0.08f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(50)),
                color = tempColor,
                trackColor = ObsidianContainerHigh
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = stringResource(R.string.thermal_guard_toggle),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    Text(
                        text = stringResource(R.string.thermal_guard_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = noHeatGuardEnabled,
                    onCheckedChange = onToggleNoHeatGuard,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = CrimsonPrimary,
                        uncheckedTrackColor = ObsidianContainerHigh
                    ),
                    modifier = Modifier.testTag("no_heat_guard_switch")
                )
            }

            OutlinedButton(
                onClick = onCoolAndTrimNow,
                enabled = !boosterState.isCleaning,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .testTag("cool_and_trim_button"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, tempColor.copy(alpha = 0.7f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = tempColor)
            ) {
                Icon(imageVector = Icons.Rounded.AcUnit, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.thermal_cool_now).uppercase(),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun RealPhoneCleanerCard(
    boosterState: BoosterUiState,
    onCleanNow: () -> Unit,
    onOpenSystemStorage: () -> Unit
) {
    val context = LocalContext.current
    val t = boosterState.telemetry
    val cacheLabel = remember(t.cleanableCacheBytes) {
        Formatter.formatShortFileSize(context, t.cleanableCacheBytes)
    }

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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CleaningServices,
                    contentDescription = null,
                    tint = CrimsonBright,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.cleaner_section_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = CrimsonBright
                )
            }

            // Live RAM Meter
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Memory,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "RAM • ${t.availRamMb} MB free of ${t.totalRamMb} MB",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                    }
                    Text(
                        text = "${t.usedRamPercent}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = CrimsonBright
                    )
                }
                LinearProgressIndicator(
                    progress = { (t.usedRamPercent / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(50)),
                    color = CrimsonPrimary,
                    trackColor = ObsidianContainerHigh
                )
            }

            // Live Storage Meter
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Storage,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = String.format(
                                Locale.US,
                                "Storage • %.1f GB free • Cache %s",
                                t.availStorageGb,
                                cacheLabel
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                    }
                    Text(
                        text = "${t.usedStoragePercent}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                LinearProgressIndicator(
                    progress = { (t.usedStoragePercent / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(50)),
                    color = AmberPaused,
                    trackColor = ObsidianContainerHigh
                )
            }

            boosterState.lastCleanReport?.let { report ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ObsidianContainerHigh,
                    border = BorderStroke(1.dp, EmeraldReady.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = EmeraldReady,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Last clean: ${Formatter.formatShortFileSize(context, report.cacheBytesFreed)} cache cleared • ${report.backgroundAppsTrimmed} bg apps trimmed",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onCleanNow,
                    enabled = !boosterState.isCleaning,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("clean_phone_now_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary)
                ) {
                    if (boosterState.isCleaning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.cleaner_action_clean).uppercase(),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                OutlinedButton(
                    onClick = onOpenSystemStorage,
                    modifier = Modifier
                        .height(50.dp)
                        .testTag("open_system_storage_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Storage,
                        contentDescription = stringResource(R.string.cleaner_system_storage),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun GameLauncherCard(
    games: List<InstalledAppInfo>,
    isLoading: Boolean,
    autoCloseBgApps: Boolean,
    autoDnd: Boolean,
    hasDndAccess: Boolean,
    onToggleAutoCloseBgApps: (Boolean) -> Unit,
    onToggleAutoDnd: (Boolean) -> Unit,
    onRequestDndAccess: () -> Unit,
    onOpenAddGame: () -> Unit,
    onBoostAndLaunch: (InstalledAppInfo) -> Unit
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RocketLaunch,
                        contentDescription = null,
                        tint = CrimsonBright,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.launcher_section_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = CrimsonBright,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = onOpenAddGame,
                    modifier = Modifier.testTag("add_game_button"),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, CrimsonPrimary),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = CrimsonBright,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.launcher_add_game),
                        style = MaterialTheme.typography.labelSmall,
                        color = CrimsonBright
                    )
                }
            }

            // Auto-Close Background Apps Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = stringResource(R.string.launcher_auto_close_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    Text(
                        text = stringResource(R.string.launcher_auto_close_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = autoCloseBgApps,
                    onCheckedChange = onToggleAutoCloseBgApps,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = CrimsonPrimary,
                        uncheckedTrackColor = ObsidianContainerHigh
                    ),
                    modifier = Modifier.testTag("auto_close_bg_apps_switch")
                )
            }

            // Gaming DND Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DoNotDisturbOn,
                            contentDescription = null,
                            tint = CrimsonBright,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.launcher_auto_dnd_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                    }
                    Text(
                        text = stringResource(R.string.launcher_auto_dnd_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (hasDndAccess) {
                    Switch(
                        checked = autoDnd,
                        onCheckedChange = onToggleAutoDnd,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = CrimsonPrimary,
                            uncheckedTrackColor = ObsidianContainerHigh
                        ),
                        modifier = Modifier.testTag("auto_dnd_switch")
                    )
                } else {
                    TextButton(
                        onClick = onRequestDndAccess,
                        modifier = Modifier.testTag("grant_dnd_button")
                    ) {
                        Text(
                            text = stringResource(R.string.launcher_grant_dnd),
                            style = MaterialTheme.typography.labelMedium,
                            color = CrimsonBright
                        )
                    }
                }
            }

            when {
                isLoading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(26.dp), color = CrimsonPrimary)
                    }
                }

                games.isEmpty() -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ObsidianContainerHigh,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SportsEsports,
                                contentDescription = null,
                                tint = CrimsonBright,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = stringResource(R.string.launcher_empty_games),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                else -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        games.forEach { game ->
                            GameLaunchRow(
                                app = game,
                                onBoostAndLaunch = { onBoostAndLaunch(game) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GameLaunchRow(
    app: InstalledAppInfo,
    onBoostAndLaunch: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ObsidianContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                if (app.iconBitmap != null) {
                    Image(
                        bitmap = app.iconBitmap.asImageBitmap(),
                        contentDescription = app.appName,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(CrimsonContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SportsEsports,
                            contentDescription = null,
                            tint = CrimsonBright
                        )
                    }
                }
                Column(modifier = Modifier.padding(end = 8.dp)) {
                    Text(
                        text = app.appName,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Closes bg apps & launches HUD",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Button(
                onClick = onBoostAndLaunch,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.testTag("boost_play_${app.packageName}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.launcher_boost_play),
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}

@Composable
private fun ProCrosshairCard(
    crosshairEnabled: Boolean,
    selectedStyle: CrosshairStyle,
    hasOverlayPermission: Boolean,
    onToggleCrosshair: (Boolean) -> Unit,
    onSelectStyle: (CrosshairStyle) -> Unit,
    onRequestOverlayPermission: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = ObsidianContainer),
        border = BorderStroke(
            1.dp,
            if (crosshairEnabled) CrimsonPrimary else MaterialTheme.colorScheme.outline
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.GpsFixed,
                    contentDescription = null,
                    tint = CrimsonBright,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.crosshair_section_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = CrimsonBright
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = stringResource(R.string.crosshair_toggle_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    Text(
                        text = stringResource(R.string.crosshair_toggle_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (hasOverlayPermission) {
                    Switch(
                        checked = crosshairEnabled,
                        onCheckedChange = onToggleCrosshair,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = CrimsonPrimary,
                            uncheckedTrackColor = ObsidianContainerHigh
                        ),
                        modifier = Modifier.testTag("crosshair_toggle_switch")
                    )
                } else {
                    TextButton(onClick = onRequestOverlayPermission) {
                        Text(
                            text = "Allow",
                            style = MaterialTheme.typography.labelMedium,
                            color = CrimsonBright
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CrosshairStyle.entries.forEach { style ->
                    val selected = selectedStyle == style
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectStyle(style) }
                            .minimumInteractiveComponentSize()
                            .testTag("crosshair_style_${style.name.lowercase()}"),
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) CrimsonContainer else ObsidianContainerHigh,
                        border = BorderStroke(
                            if (selected) 1.3.dp else 1.dp,
                            if (selected) CrimsonBright else MaterialTheme.colorScheme.outline
                        )
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = style.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddGamePickerDialog(
    apps: List<InstalledAppInfo>,
    pinnedPackages: Set<String>,
    onTogglePin: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianContainer,
        titleContentColor = Color.White,
        title = {
            Text(
                text = "Pin Games to Booster",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(apps, key = { it.packageName }) { app ->
                    val pinned = app.packageName in pinnedPackages || app.isGame
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onTogglePin(app.packageName) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (pinned) CrimsonContainer else ObsidianContainerHigh,
                        border = BorderStroke(
                            1.dp,
                            if (pinned) CrimsonPrimary else MaterialTheme.colorScheme.outline
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                if (app.iconBitmap != null) {
                                    Image(
                                        bitmap = app.iconBitmap.asImageBitmap(),
                                        contentDescription = app.appName,
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(ObsidianVoid),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.SportsEsports,
                                            contentDescription = null,
                                            tint = CrimsonBright,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = app.appName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (pinned) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Pinned",
                                    tint = CrimsonBright,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary)
            ) {
                Text("Done")
            }
        }
    )
}
