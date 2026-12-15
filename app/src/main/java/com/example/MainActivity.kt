package com.example

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.FiberManualRecord
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.RecordedClip
import com.example.overlay.FloatingControlService
import com.example.ui.AppDestination
import com.example.ui.RecorderViewModel
import com.example.ui.screens.BoosterScreen
import com.example.ui.screens.ClipsScreen
import com.example.ui.screens.RecorderScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.GameRecorderTheme
import com.example.ui.theme.ObsidianContainer
import com.example.ui.theme.ObsidianSurface
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    private val viewModel: RecorderViewModel by viewModels()
    private val autoTriggerStartFlow = MutableStateFlow(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb())
        )
        handleIncomingIntent(intent)

        setContent {
            GameRecorderTheme {
                No1RecorderApp(
                    viewModel = viewModel,
                    autoTriggerStartFlow = autoTriggerStartFlow,
                    onPlayClip = ::openClipInPlayer,
                    onShareClip = ::shareClip,
                    onOpenSystemStorage = ::openSystemStorageSettings,
                    onRequestDndAccess = ::openDndPolicySettings
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshSystemStatus()
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(FloatingControlService.EXTRA_AUTO_TRIGGER_START, false) == true) {
            intent.removeExtra(FloatingControlService.EXTRA_AUTO_TRIGGER_START)
            autoTriggerStartFlow.value = true
        }
    }

    private fun openClipInPlayer(clip: RecordedClip) {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(clip.uri, "video/mp4")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            startActivity(Intent.createChooser(intent, clip.displayName))
        }.onFailure {
            viewModel.showTransientMessage("No video player app found to open ${clip.displayName}")
        }
    }

    private fun shareClip(clip: RecordedClip) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, clip.uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            startActivity(Intent.createChooser(intent, getString(R.string.action_share)))
        }
    }

    private fun openSystemStorageSettings() {
        runCatching {
            startActivity(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS))
        }.onFailure {
            runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) }
        }
    }

    private fun openDndPolicySettings() {
        runCatching {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
        }.onFailure {
            viewModel.showTransientMessage("Open Android Settings to allow Do Not Disturb access.")
        }
    }
}

@Composable
private fun No1RecorderApp(
    viewModel: RecorderViewModel,
    autoTriggerStartFlow: MutableStateFlow<Boolean>,
    onPlayClip: (RecordedClip) -> Unit,
    onShareClip: (RecordedClip) -> Unit,
    onOpenSystemStorage: () -> Unit,
    onRequestDndAccess: () -> Unit
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val liveState by viewModel.liveState.collectAsStateWithLifecycle()
    val clipsState by viewModel.clipsState.collectAsStateWithLifecycle()
    val boosterState by viewModel.boosterState.collectAsStateWithLifecycle()
    val hasOverlayPermission by viewModel.hasOverlayPermission.collectAsStateWithLifecycle()
    val deviceMaxRefreshHz by viewModel.deviceMaxRefreshHz.collectAsStateWithLifecycle()
    val shouldAutoStart by autoTriggerStartFlow.collectAsStateWithLifecycle()

    var currentDestination by rememberSaveable { mutableStateOf(AppDestination.RECORDER) }
    val snackbarHostState = remember { SnackbarHostState() }

    BackHandler(enabled = currentDestination != AppDestination.RECORDER) {
        currentDestination = AppDestination.RECORDER
    }

    val screenCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            val audioGranted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            viewModel.startRecordingSession(
                resultCode = result.resultCode,
                resultData = data,
                audioPermissionGranted = audioGranted
            )
        } else {
            viewModel.showTransientMessage(context.getString(R.string.msg_permission_capture_denied))
        }
    }

    fun launchMediaProjectionConsent() {
        val manager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        screenCaptureLauncher.launch(manager.createScreenCaptureIntent())
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        launchMediaProjectionConsent()
    }

    val overlayPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshSystemStatus()
        if (Settings.canDrawOverlays(context)) {
            FloatingControlService.show(context)
        }
    }

    fun requestPermissionsAndStartRecording() {
        val needed = mutableListOf<String>()
        if (settings.audioSource.requiresAudioPermission &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.RECORD_AUDIO)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }

        if (needed.isNotEmpty()) {
            permissionsLauncher.launch(needed.toTypedArray())
        } else {
            launchMediaProjectionConsent()
        }
    }

    fun openOverlayPermissionSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )
        overlayPermissionLauncher.launch(intent)
    }

    LaunchedEffect(shouldAutoStart) {
        if (shouldAutoStart) {
            autoTriggerStartFlow.value = false
            if (!liveState.isSessionActive) {
                requestPermissionsAndStartRecording()
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = ObsidianContainer,
                        contentColor = Color.White,
                        actionColor = CrimsonBright
                    )
                }
            },
            bottomBar = {
                if (!useNavigationRail) {
                    No1RecorderBottomBar(
                        current = currentDestination,
                        onSelect = { dest ->
                            currentDestination = dest
                            when (dest) {
                                AppDestination.CLIPS -> viewModel.refreshClips()
                                AppDestination.BOOSTER -> viewModel.refreshSystemStatus()
                                else -> Unit
                            }
                        }
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    No1RecorderNavigationRail(
                        current = currentDestination,
                        onSelect = { dest ->
                            currentDestination = dest
                            when (dest) {
                                AppDestination.CLIPS -> viewModel.refreshClips()
                                AppDestination.BOOSTER -> viewModel.refreshSystemStatus()
                                else -> Unit
                            }
                        }
                    )
                }

                when (currentDestination) {
                    AppDestination.RECORDER -> {
                        RecorderScreen(
                            settings = settings,
                            liveState = liveState,
                            hasOverlayPermission = hasOverlayPermission,
                            deviceMaxRefreshHz = deviceMaxRefreshHz,
                            onStartClick = { requestPermissionsAndStartRecording() },
                            onPauseClick = { viewModel.pauseRecording() },
                            onResumeClick = { viewModel.resumeRecording() },
                            onStopClick = { viewModel.stopRecording() },
                            onStartOverClick = { viewModel.startOverRecording() },
                            onResetDefaultsClick = { viewModel.resetSettingsToDefaults() },
                            onSelectFrameRate = viewModel::setFrameRate,
                            onSelectAudioSource = viewModel::setAudioSource,
                            onToggleOverlayClick = { viewModel.toggleFloatingOverlay() },
                            onRequestOverlayPermission = { openOverlayPermissionSettings() },
                            onOpenBoosterClick = { currentDestination = AppDestination.BOOSTER },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    AppDestination.BOOSTER -> {
                        BoosterScreen(
                            boosterState = boosterState,
                            settings = settings,
                            liveState = liveState,
                            hasOverlayPermission = hasOverlayPermission,
                            onCleanPhoneNow = viewModel::cleanPhoneNow,
                            onOpenSystemStorage = onOpenSystemStorage,
                            onToggleNoHeatGuard = viewModel::setNoHeatGuardEnabled,
                            onToggleAutoCloseBgApps = viewModel::setAutoCloseBgAppsOnLaunch,
                            onToggleAutoDnd = viewModel::setAutoDndOnGameLaunch,
                            onRequestDndAccess = onRequestDndAccess,
                            onBoostAndLaunchGame = viewModel::boostAndLaunchGame,
                            onTogglePinnedGame = viewModel::togglePinnedGame,
                            onToggleCrosshair = viewModel::setCrosshairEnabled,
                            onSelectCrosshairStyle = viewModel::setCrosshairStyle,
                            onRequestOverlayPermission = { openOverlayPermissionSettings() },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    AppDestination.CLIPS -> {
                        ClipsScreen(
                            uiState = clipsState,
                            onRefresh = viewModel::refreshClips,
                            onPlayClip = onPlayClip,
                            onShareClip = onShareClip,
                            onDeleteClip = viewModel::deleteClip,
                            onGoToRecorder = { currentDestination = AppDestination.RECORDER },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    AppDestination.SETTINGS -> {
                        SettingsScreen(
                            settings = settings,
                            isRecordingActive = liveState.isSessionActive,
                            onSelectFrameRate = viewModel::setFrameRate,
                            onSelectResolution = viewModel::setResolution,
                            onSelectVideoBitrate = viewModel::setVideoBitrate,
                            onSelectAudioSource = viewModel::setAudioSource,
                            onSelectAudioBitrate = viewModel::setAudioBitrate,
                            onSelectCountdown = viewModel::setCountdown,
                            onToggleAutoOverlay = viewModel::setAutoShowFloatingControls,
                            onChangeOverlayOpacity = viewModel::setOverlayOpacity,
                            onResetDefaults = viewModel::resetSettingsToDefaults,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun No1RecorderBottomBar(
    current: AppDestination,
    onSelect: (AppDestination) -> Unit
) {
    NavigationBar(
        containerColor = ObsidianSurface,
        contentColor = Color.White
    ) {
        AppDestination.entries.forEach { dest ->
            val selected = current == dest
            NavigationBarItem(
                selected = selected,
                onClick = { onSelect(dest) },
                modifier = Modifier.testTag("nav_${dest.route}"),
                icon = {
                    Icon(
                        imageVector = destinationIcon(dest, selected),
                        contentDescription = destinationLabel(dest)
                    )
                },
                label = {
                    Text(
                        text = destinationLabel(dest),
                        style = MaterialTheme.typography.labelSmall
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = CrimsonBright,
                    selectedTextColor = CrimsonBright,
                    indicatorColor = CrimsonContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
        }
    }
}

@Composable
private fun No1RecorderNavigationRail(
    current: AppDestination,
    onSelect: (AppDestination) -> Unit
) {
    NavigationRail(
        containerColor = ObsidianSurface,
        contentColor = Color.White
    ) {
        AppDestination.entries.forEach { dest ->
            val selected = current == dest
            NavigationRailItem(
                selected = selected,
                onClick = { onSelect(dest) },
                modifier = Modifier.testTag("rail_${dest.route}"),
                icon = {
                    Icon(
                        imageVector = destinationIcon(dest, selected),
                        contentDescription = destinationLabel(dest)
                    )
                },
                label = {
                    Text(
                        text = destinationLabel(dest),
                        style = MaterialTheme.typography.labelSmall
                    )
                },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = CrimsonBright,
                    selectedTextColor = CrimsonBright,
                    indicatorColor = CrimsonContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
        }
    }
}

@Composable
private fun destinationLabel(dest: AppDestination): String = when (dest) {
    AppDestination.RECORDER -> stringResource(R.string.nav_recorder)
    AppDestination.BOOSTER -> stringResource(R.string.nav_booster)
    AppDestination.CLIPS -> stringResource(R.string.nav_recordings)
    AppDestination.SETTINGS -> stringResource(R.string.nav_settings)
}

private fun destinationIcon(dest: AppDestination, selected: Boolean) = when (dest) {
    AppDestination.RECORDER -> if (selected) Icons.Rounded.FiberManualRecord else Icons.Outlined.FiberManualRecord
    AppDestination.BOOSTER -> if (selected) Icons.Rounded.Bolt else Icons.Outlined.Bolt
    AppDestination.CLIPS -> if (selected) Icons.Rounded.VideoLibrary else Icons.Outlined.VideoLibrary
    AppDestination.SETTINGS -> if (selected) Icons.Rounded.Tune else Icons.Outlined.Tune
}
