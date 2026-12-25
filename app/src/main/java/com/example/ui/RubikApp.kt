package com.example.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.SolveRecord
import com.example.domain.TimerPhase
import com.example.ui.components.VideoPlayerDialog
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StatsScreen
import com.example.ui.screens.TimerScreen
import com.example.ui.screens.VideosScreen
import com.example.ui.theme.NeonCyan

enum class RubikDestination(
    val route: String,
    val label: String,
    val activeIcon: ImageVector,
    val inactiveIcon: ImageVector,
    val testTag: String,
) {
    Timer(
        route = "timer",
        label = "Bấm giờ",
        activeIcon = Icons.Rounded.Timer,
        inactiveIcon = Icons.Outlined.Timer,
        testTag = "nav_timer",
    ),
    History(
        route = "history",
        label = "Lịch sử",
        activeIcon = Icons.Rounded.History,
        inactiveIcon = Icons.Outlined.History,
        testTag = "nav_history",
    ),
    Videos(
        route = "videos",
        label = "Video PB",
        activeIcon = Icons.Rounded.VideoLibrary,
        inactiveIcon = Icons.Outlined.VideoLibrary,
        testTag = "nav_videos",
    ),
    Stats(
        route = "stats",
        label = "Thống kê",
        activeIcon = Icons.Rounded.BarChart,
        inactiveIcon = Icons.Outlined.BarChart,
        testTag = "nav_stats",
    ),
    Settings(
        route = "settings",
        label = "Cài đặt",
        activeIcon = Icons.Rounded.Settings,
        inactiveIcon = Icons.Outlined.Settings,
        testTag = "nav_settings",
    ),
}

@Composable
fun RubikApp(
    viewModel: RubikViewModel,
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: RubikDestination.Timer.route

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val timerState by viewModel.timerState.collectAsStateWithLifecycle()
    val allSolves by viewModel.allSolves.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val badges by viewModel.badges.collectAsStateWithLifecycle()
    val pbVideos by viewModel.pbVideos.collectAsStateWithLifecycle()
    val pbCelebration by viewModel.pbCelebration.collectAsStateWithLifecycle()
    val cameraStatus by viewModel.cameraStatus.collectAsStateWithLifecycle()
    val lowStorageWarning by viewModel.lowStorageWarning.collectAsStateWithLifecycle()
    val storageStats by viewModel.storageStats.collectAsStateWithLifecycle()
    val activeVideoToPlay by viewModel.activeVideoToPlay.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg -> snackbarHostState.showSnackbar(msg) }
    }

    val currentView = LocalView.current
    val shouldKeepOn = currentRoute == RubikDestination.Timer.route && settings.keepScreenOn
    DisposableEffect(currentView, shouldKeepOn) {
        val prev = currentView.keepScreenOn
        currentView.keepScreenOn = shouldKeepOn
        onDispose { currentView.keepScreenOn = prev }
    }

    val navigateTo: (RubikDestination) -> Unit = { dest ->
        if (timerState.phase != TimerPhase.RUNNING && timerState.phase != TimerPhase.HOLDING) {
            navController.navigate(dest.route) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    val shareVideo: (SolveRecord) -> Unit = { solve ->
        val path = solve.videoPath
        if (!path.isNullOrBlank()) {
            val intent = viewModel.videoManager.createShareIntent(
                videoPath = path,
                title = solve.videoTitle ?: "PB 3x3 #${solve.solveNumber}",
            )
            if (intent != null) {
                runCatching {
                    context.startActivity(Intent.createChooser(intent, "Chia sẻ video kỷ lục"))
                }.onFailure {
                    viewModel.notifyMessage("Không tìm thấy ứng dụng để chia sẻ video.")
                }
            } else {
                viewModel.notifyMessage("Không tìm thấy tệp video để chia sẻ.")
            }
        }
    }

    val hideBottomNav = currentRoute == RubikDestination.Timer.route && timerState.phase == TimerPhase.RUNNING

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail && !hideBottomNav) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp,
                        windowInsets = WindowInsets.navigationBars,
                    ) {
                        RubikDestination.entries.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(dest) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.activeIcon else dest.inactiveIcon,
                                        contentDescription = dest.label,
                                    )
                                },
                                label = {
                                    Text(
                                        text = dest.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = NeonCyan,
                                    selectedTextColor = NeonCyan,
                                    indicatorColor = MaterialTheme.colorScheme.surfaceVariant,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                modifier = Modifier.testTag(dest.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                if (useRail && !hideBottomNav) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                    ) {
                        RubikDestination.entries.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(dest) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.activeIcon else dest.inactiveIcon,
                                        contentDescription = dest.label,
                                    )
                                },
                                label = { Text(dest.label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = NeonCyan,
                                    selectedTextColor = NeonCyan,
                                    indicatorColor = MaterialTheme.colorScheme.surfaceVariant,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                modifier = Modifier.testTag(dest.testTag),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = RubikDestination.Timer.route,
                    ) {
                        composable(RubikDestination.Timer.route) {
                            TimerScreen(
                                settings = settings,
                                timerState = timerState,
                                stats = stats,
                                pbCelebration = pbCelebration,
                                cameraStatus = cameraStatus,
                                lowStorageWarning = lowStorageWarning,
                                cameraManager = viewModel.cameraManager,
                                videoManager = viewModel.videoManager,
                                onRefreshScramble = viewModel::generateNewScramble,
                                onPadPressDown = viewModel::onPadPressDown,
                                onPadRelease = viewModel::onPadRelease,
                                onCancelInspection = viewModel::cancelInspection,
                                onToggleAutoCamera = viewModel::setAutoStartCamera,
                                onSetCameraVisible = viewModel::setCameraVisible,
                                onMarkPermissionRequested = viewModel::markCameraPermissionRequested,
                                onToggleDualMode = { viewModel.setDualCameraEnabled(!settings.dualCameraEnabled) },
                                onSwapPrimaryLens = viewModel::toggleDualSwapPrimary,
                                onSetPenalty = viewModel::setSolvePenalty,
                                onDeleteSolve = viewModel::deleteSolve,
                                onDismissPbCelebration = viewModel::dismissPbCelebration,
                                onWatchPbVideo = { solveId ->
                                    val match = pbVideos.firstOrNull { it.id == solveId }
                                        ?: allSolves.firstOrNull { it.id == solveId }
                                    if (match != null) viewModel.openVideoPlayer(match)
                                },
                                onWatchLastSolveVideo = viewModel::openVideoPlayer,
                                onNotifyMessage = viewModel::notifyMessage,
                            )
                        }
                        composable(RubikDestination.History.route) {
                            HistoryScreen(
                                solves = allSolves,
                                onTogglePenalty = viewModel::setSolvePenalty,
                                onUpdateDuration = viewModel::updateSolveDuration,
                                onUpdateNotes = viewModel::updateSolveNotes,
                                onDeleteSolve = viewModel::deleteSolve,
                                onWatchVideo = viewModel::openVideoPlayer,
                                onNotifyMessage = viewModel::notifyMessage,
                            )
                        }
                        composable(RubikDestination.Videos.route) {
                            VideosScreen(
                                pbVideos = pbVideos,
                                videoManager = viewModel.videoManager,
                                onPlayVideo = viewModel::openVideoPlayer,
                                onRenameVideo = viewModel::renamePbVideo,
                                onShareVideo = shareVideo,
                                onDeleteVideo = viewModel::deletePbVideoOnly,
                            )
                        }
                        composable(RubikDestination.Stats.route) {
                            StatsScreen(
                                solves = allSolves,
                                stats = stats,
                                badges = badges,
                            )
                        }
                        composable(RubikDestination.Settings.route) {
                            SettingsScreen(
                                settings = settings,
                                storageStats = storageStats,
                                onRefreshStorage = viewModel::refreshStorageStats,
                                onSetAutoStartCamera = viewModel::setAutoStartCamera,
                                onSetAutoSavePbVideo = viewModel::setAutoSavePbVideo,
                                onSetRecordAudio = viewModel::setRecordAudioEnabled,
                                onSetVideoQuality = viewModel::setVideoQuality,
                                onSetCameraPreviewSize = viewModel::setCameraPreviewSize,
                                onSetInspectionEnabled = viewModel::setInspectionEnabled,
                                onSetInspectionSoundEnabled = viewModel::setInspectionSoundEnabled,
                                onSetHoldDelay = viewModel::setHoldDelayMillis,
                                onSetHaptic = viewModel::setHapticEnabled,
                                onSetTimerSound = viewModel::setTimerSoundEnabled,
                                onSetPbSound = viewModel::setPbSoundEnabled,
                                onSetDarkMode = viewModel::setDarkMode,
                                onSetKeepScreenOn = viewModel::setKeepScreenOn,
                                onSetShowScrambleOnTimer = viewModel::setShowScrambleOnTimer,
                                onSetDualCameraEnabled = viewModel::setDualCameraEnabled,
                                onCleanTempCache = viewModel::cleanTempCache,
                                onDeleteAllData = viewModel::deleteAllData,
                                onBuildBackupJson = viewModel::buildBackupJson,
                                onBuildBackupCsv = viewModel::buildBackupCsv,
                                onRestoreBackupJson = viewModel::restoreFromBackupJson,
                                onMessage = viewModel::notifyMessage,
                            )
                        }
                    }
                }
            }
        }
    }

    activeVideoToPlay?.let { solve ->
        VideoPlayerDialog(
            solve = solve,
            onDismiss = viewModel::closeVideoPlayer,
            onShare = { shareVideo(solve) },
            onExportGallery = { viewModel.exportVideoToGallery(solve) },
        )
    }
}
