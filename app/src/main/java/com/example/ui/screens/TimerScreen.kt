package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.camera.CameraManager
import com.example.camera.CameraUiStatus
import com.example.camera.VideoRecordingManager
import com.example.data.AppSettings
import com.example.data.PenaltyType
import com.example.data.SolveRecord
import com.example.domain.Rubik3x3Stats
import com.example.domain.TimeFormatter
import com.example.domain.TimerPhase
import com.example.ui.PbCelebrationState
import com.example.ui.TimerUiState
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.DualCameraStage
import com.example.ui.components.PbCelebrationBanner
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.RecordAmber
import com.example.ui.theme.RecordGold
import com.example.ui.theme.SignalRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun TimerScreen(
    settings: AppSettings,
    timerState: TimerUiState,
    stats: Rubik3x3Stats,
    pbCelebration: PbCelebrationState?,
    cameraStatus: CameraUiStatus,
    lowStorageWarning: Boolean,
    cameraManager: CameraManager,
    videoManager: VideoRecordingManager,
    onRefreshScramble: () -> Unit,
    onPadPressDown: () -> Unit,
    onPadRelease: () -> Unit,
    onCancelInspection: () -> Unit,
    onToggleAutoCamera: (Boolean) -> Unit,
    onSetCameraVisible: (Boolean) -> Unit,
    onMarkPermissionRequested: () -> Unit,
    onToggleDualMode: () -> Unit,
    onSwapPrimaryLens: () -> Unit,
    onSetPenalty: (SolveRecord, PenaltyType) -> Unit,
    onDeleteSolve: (SolveRecord) -> Unit,
    onDismissPbCelebration: () -> Unit,
    onWatchPbVideo: (Long) -> Unit,
    onWatchLastSolveVideo: (SolveRecord) -> Unit,
    onNotifyMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val focusRequester = remember { FocusRequester() }
    var showPermissionDeniedDialog by remember { mutableStateOf(false) }
    var solvePendingDelete by remember { mutableStateOf<SolveRecord?>(null) }
    var spaceHeld by remember { mutableStateOf(false) }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val camGranted = grants[Manifest.permission.CAMERA] == true
        hasCameraPermission = camGranted
        if (camGranted) {
            onSetCameraVisible(true)
        } else {
            showPermissionDeniedDialog = true
        }
    }

    // Auto-request CAMERA permission on first launch when auto-camera is enabled
    LaunchedEffect(settings.autoStartCamera, settings.cameraPermissionRequestedOnce) {
        hasCameraPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (settings.autoStartCamera && !hasCameraPermission && !settings.cameraPermissionRequestedOnce) {
            onMarkPermissionRequested()
            val perms = buildList {
                add(Manifest.permission.CAMERA)
                if (settings.recordAudioEnabled) add(Manifest.permission.RECORD_AUDIO)
            }.toTypedArray()
            permissionLauncher.launch(perms)
        }
        runCatching { focusRequester.requestFocus() }
    }

    val isRunning = timerState.phase == TimerPhase.RUNNING
    val isInspecting = timerState.phase == TimerPhase.INSPECTION
    val chromeAlpha by animateFloatAsState(
        targetValue = if (isRunning) 0.16f else 1f,
        animationSpec = spring(),
        label = "chrome_alpha",
    )

    val timerColor by animateColorAsState(
        targetValue = when (timerState.phase) {
            TimerPhase.IDLE -> MaterialTheme.colorScheme.onBackground
            TimerPhase.INSPECTION -> when (timerState.inspectionPenaltyPreview) {
                PenaltyType.DNF -> SignalRed
                PenaltyType.PLUS_TWO -> RecordAmber
                PenaltyType.NONE -> if (timerState.inspectionRemainingSec <= 3) RecordAmber else NeonCyan
            }
            TimerPhase.HOLDING -> SignalRed
            TimerPhase.READY -> NeonGreen
            TimerPhase.RUNNING -> NeonCyan
            TimerPhase.STOPPED_LOCKED -> when {
                timerState.lastSolve?.isPersonalBest == true -> RecordGold
                timerState.lastSolve?.isNearPbVideo == true -> NeonGreen
                else -> NeonCyan
            }
        },
        label = "timer_color",
    )

    val glowColor by animateColorAsState(
        targetValue = when (timerState.phase) {
            TimerPhase.HOLDING -> SignalRed.copy(alpha = 0.28f)
            TimerPhase.READY -> NeonGreen.copy(alpha = 0.34f)
            TimerPhase.RUNNING -> NeonCyan.copy(alpha = 0.22f)
            TimerPhase.INSPECTION -> RecordAmber.copy(alpha = 0.18f)
            TimerPhase.STOPPED_LOCKED -> if (timerState.lastSolve?.isPersonalBest == true) RecordGold.copy(alpha = 0.26f) else NeonCyan.copy(alpha = 0.12f)
            TimerPhase.IDLE -> NeonCyan.copy(alpha = 0.08f)
        },
        label = "glow_color",
    )

    val displayedText = when {
        timerState.phase == TimerPhase.INSPECTION -> when (timerState.inspectionPenaltyPreview) {
            PenaltyType.DNF -> "DNF"
            PenaltyType.PLUS_TWO -> "+2"
            PenaltyType.NONE -> "${timerState.inspectionRemainingSec.coerceAtLeast(0)}"
        }
        timerState.phase == TimerPhase.HOLDING || timerState.phase == TimerPhase.READY -> "0.000"
        timerState.phase == TimerPhase.RUNNING -> TimeFormatter.formatMillis(timerState.displayMillis)
        timerState.displayPenalty == PenaltyType.DNF -> "DNF"
        timerState.displayPenalty == PenaltyType.PLUS_TWO -> "${TimeFormatter.formatMillis(timerState.displayMillis + 2_000L)}+"
        else -> TimeFormatter.formatMillis(timerState.displayMillis)
    }

    val hintText = when (timerState.phase) {
        TimerPhase.IDLE -> if (settings.inspectionEnabled) "Chạm kiểm tra 15s" else "Chạm giữ (${settings.holdDelayMillis}ms) • Space"
        TimerPhase.INSPECTION -> "Đang kiểm tra • Giữ để bắt đầu"
        TimerPhase.HOLDING -> "Tiếp tục giữ…"
        TimerPhase.READY -> "Thả tay để bắt đầu!"
        TimerPhase.RUNNING -> "Chạm để dừng"
        TimerPhase.STOPPED_LOCKED -> "Đã lưu lượt giải"
    }

    val showCameraStage = settings.autoStartCamera && settings.cameraVisible && hasCameraPermission

    Box(
        modifier = modifier
            .fillMaxSize()
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.key == Key.Spacebar && solvePendingDelete == null && !showPermissionDeniedDialog) {
                    when (event.type) {
                        KeyEventType.KeyDown -> {
                            if (!spaceHeld) {
                                spaceHeld = true
                                onPadPressDown()
                            }
                            true
                        }
                        KeyEventType.KeyUp -> {
                            spaceHeld = false
                            onPadRelease()
                            true
                        }
                        else -> false
                    }
                } else false
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // 1. Compact Header
            Row(
                modifier = Modifier.fillMaxWidth().alpha(chromeAlpha),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        color = NeonCyan.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(9.dp),
                        border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.45f)),
                        modifier = Modifier.size(30.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Speed, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(17.dp))
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "Rubik Timer Pro",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Surface(
                            color = if (showCameraStage) NeonGreen.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(6.dp),
                        ) {
                            Text(
                                text = when {
                                    showCameraStage && settings.dualCameraEnabled -> "3x3 • Kép"
                                    showCameraStage -> "3x3 • Đơn"
                                    else -> "3x3"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = if (showCameraStage) NeonGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }

                // Quick Camera Control Pill
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (settings.autoStartCamera && hasCameraPermission && !settings.cameraVisible) {
                        Surface(
                            onClick = { onSetCameraVisible(true) },
                            shape = RoundedCornerShape(10.dp),
                            color = NeonCyan.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.5f)),
                            modifier = Modifier.height(48.dp).testTag("show_camera_button"),
                        ) {
                            Box(modifier = Modifier.padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Visibility, contentDescription = "Hiện camera", tint = NeonCyan, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    Surface(
                        onClick = {
                            if (isRunning) return@Surface
                            if (settings.autoStartCamera && hasCameraPermission) {
                                onToggleAutoCamera(false)
                            } else if (!hasCameraPermission) {
                                val perms = buildList {
                                    add(Manifest.permission.CAMERA)
                                    if (settings.recordAudioEnabled) add(Manifest.permission.RECORD_AUDIO)
                                }.toTypedArray()
                                permissionLauncher.launch(perms)
                            } else {
                                onToggleAutoCamera(true)
                                onSetCameraVisible(true)
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = if (settings.autoStartCamera && hasCameraPermission) NeonGreen.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (settings.autoStartCamera && hasCameraPermission) NeonGreen.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline,
                        ),
                        modifier = Modifier.height(48.dp).testTag("toggle_camera_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = if (settings.autoStartCamera && hasCameraPermission) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                                contentDescription = "Bật/tắt camera",
                                tint = if (settings.autoStartCamera && hasCameraPermission) NeonGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = if (settings.autoStartCamera && hasCameraPermission) "CAM" else "TẮT",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (settings.autoStartCamera && hasCameraPermission) NeonGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // 2. TOP TIMER HERO PAD (maximum visibility, right at the top!)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (showCameraStage) Modifier.height(142.dp) else Modifier.weight(1f))
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.35f),
                            )
                        )
                    )
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            onPadPressDown()
                            waitForUpOrCancellation()
                            onPadRelease()
                        }
                    }
                    .testTag("timer_touch_pad"),
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(glowColor, Color.Transparent),
                            center = center,
                            radius = size.maxDimension * 0.55f,
                        ),
                        center = center,
                        radius = size.maxDimension * 0.55f,
                    )
                }

                Column(
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (isInspecting) {
                        Surface(
                            color = RecordAmber.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.padding(bottom = 2.dp),
                        ) {
                            Text(
                                text = "KIỂM TRA 15 GIÂY",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = RecordAmber,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }

                    Text(
                        text = displayedText,
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontSize = when {
                                isInspecting -> 68.sp
                                displayedText.length >= 8 -> 48.sp
                                else -> 62.sp
                            },
                            letterSpacing = (-2.2).sp,
                        ),
                        color = if (timerState.displayPenalty == PenaltyType.DNF && !isRunning && !isInspecting) SignalRed else timerColor,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.testTag("timer_readout_text"),
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                            shape = CircleShape,
                            border = BorderStroke(
                                1.dp,
                                when (timerState.phase) {
                                    TimerPhase.HOLDING -> SignalRed.copy(alpha = 0.55f)
                                    TimerPhase.READY -> NeonGreen.copy(alpha = 0.65f)
                                    TimerPhase.RUNNING -> NeonCyan.copy(alpha = 0.45f)
                                    TimerPhase.INSPECTION -> RecordAmber.copy(alpha = 0.55f)
                                    else -> MaterialTheme.colorScheme.outline
                                },
                            ),
                        ) {
                            Text(
                                text = hintText,
                                style = MaterialTheme.typography.labelSmall,
                                color = when (timerState.phase) {
                                    TimerPhase.HOLDING -> SignalRed
                                    TimerPhase.READY -> NeonGreen
                                    TimerPhase.RUNNING -> NeonCyan
                                    TimerPhase.INSPECTION -> RecordAmber
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                            )
                        }
                        if (isInspecting) {
                            TextButton(onClick = onCancelInspection) {
                                Icon(Icons.Rounded.Close, contentDescription = null, tint = SignalRed, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(2.dp))
                                Text("Hủy", color = SignalRed, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }

            // Quick post-solve controls (compact single row, right under timer)
            AnimatedVisibility(
                visible = !isRunning && !isInspecting && timerState.phase != TimerPhase.HOLDING &&
                    timerState.phase != TimerPhase.READY && timerState.lastSolve != null,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                val lastSolve = timerState.lastSolve
                if (lastSolve != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilterChip(
                            selected = lastSolve.penaltyEnum == PenaltyType.PLUS_TWO,
                            onClick = { onSetPenalty(lastSolve, PenaltyType.PLUS_TWO) },
                            label = { Text("+2", style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = RecordGold.copy(alpha = 0.22f),
                                selectedLabelColor = RecordGold,
                            ),
                            modifier = Modifier.testTag("penalty_plus2_chip"),
                        )
                        FilterChip(
                            selected = lastSolve.penaltyEnum == PenaltyType.DNF,
                            onClick = { onSetPenalty(lastSolve, PenaltyType.DNF) },
                            label = { Text("DNF", style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SignalRed.copy(alpha = 0.22f),
                                selectedLabelColor = SignalRed,
                            ),
                            modifier = Modifier.testTag("penalty_dnf_chip"),
                        )
                        if (lastSolve.hasSavedVideo) {
                            FilterChip(
                                selected = true,
                                onClick = { onWatchLastSolveVideo(lastSolve) },
                                leadingIcon = { Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(15.dp)) },
                                label = {
                                    Text(
                                        if (lastSolve.isPersonalBest) "Video PB" else "Video gần PB",
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = if (lastSolve.isPersonalBest) RecordGold.copy(alpha = 0.22f) else NeonGreen.copy(alpha = 0.2f),
                                    selectedLabelColor = if (lastSolve.isPersonalBest) RecordGold else NeonGreen,
                                    selectedLeadingIconColor = if (lastSolve.isPersonalBest) RecordGold else NeonGreen,
                                ),
                            )
                        }
                        IconButton(
                            onClick = { solvePendingDelete = lastSolve },
                            modifier = Modifier.testTag("delete_last_solve_button"),
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Xóa kết quả gần nhất", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }

            // 3. Optional Scramble (HIDDEN by default to save space — no U2, B2 shown unless enabled in Settings!)
            if (settings.showScrambleOnTimer) {
                Surface(
                    modifier = Modifier.fillMaxWidth().alpha(chromeAlpha).testTag("scramble_card"),
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = timerState.scramble,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = {
                                val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cb.setPrimaryClip(ClipData.newPlainText("Scramble 3x3", timerState.scramble))
                                onNotifyMessage("Đã sao chép công thức Scramble 3x3.")
                            },
                            enabled = !isRunning,
                            modifier = Modifier.testTag("copy_scramble_button"),
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Sao chép scramble", tint = TextSecondary, modifier = Modifier.size(16.dp))
                        }
                        IconButton(
                            onClick = onRefreshScramble,
                            enabled = !isRunning,
                            modifier = Modifier.testTag("refresh_scramble_button"),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Tạo scramble mới", tint = NeonCyan, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            // 4. Compact 6-metric strip (ultra-slim inline pills — leaves huge space for Timer + Dual Camera!)
            Column(
                modifier = Modifier.fillMaxWidth().alpha(chromeAlpha),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    CompactStatPill(
                        label = "PB",
                        value = stats.bestMillis?.let { TimeFormatter.formatMillis(it) } ?: "--",
                        accent = RecordGold,
                        modifier = Modifier.weight(1f),
                    )
                    CompactStatPill(
                        label = "Nay",
                        value = stats.todayBestMillis?.let { TimeFormatter.formatMillis(it) } ?: "--",
                        accent = NeonGreen,
                        modifier = Modifier.weight(1f),
                    )
                    CompactStatPill(
                        label = "Ao5",
                        value = TimeFormatter.formatAverage(stats.currentAo5Millis, stats.currentAo5IsDnf),
                        accent = if (stats.currentAo5IsDnf) SignalRed else NeonCyan,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    CompactStatPill(
                        label = "Ao12",
                        value = TimeFormatter.formatAverage(stats.currentAo12Millis, stats.currentAo12IsDnf),
                        accent = if (stats.currentAo12IsDnf) SignalRed else NeonCyan,
                        modifier = Modifier.weight(1f),
                    )
                    CompactStatPill(
                        label = "Hôm nay",
                        value = "${stats.todayCount}",
                        accent = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f),
                    )
                    CompactStatPill(
                        label = "Tổng",
                        value = "${stats.totalSolves}",
                        accent = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // PB / Near-PB celebration banner
            PbCelebrationBanner(
                celebration = pbCelebration,
                onWatchVideo = onWatchPbVideo,
                onDismiss = onDismissPbCelebration,
            )

            // Inline permission hint banner if denied (timer stays fully usable!)
            AnimatedVisibility(visible = settings.autoStartCamera && !hasCameraPermission && !isRunning) {
                Surface(
                    color = RecordAmber.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, RecordAmber.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth().clickable {
                        val perms = buildList {
                            add(Manifest.permission.CAMERA)
                            if (settings.recordAudioEnabled) add(Manifest.permission.RECORD_AUDIO)
                        }.toTypedArray()
                        permissionLauncher.launch(perms)
                    },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = RecordAmber, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Nhấn để cấp quyền Camera (hỗ trợ cam kép & tự lưu PB / gần PB +3s).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Low storage alert
            AnimatedVisibility(visible = lowStorageWarning && settings.autoStartCamera && !isRunning) {
                Surface(
                    color = SignalRed.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, SignalRed.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = SignalRed, modifier = Modifier.size(16.dp))
                        Text("Dung lượng trống thấp (<100MB). Đã tạm ngừng quay video.", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                    }
                }
            }

            // 5. FULL-STAGE DUAL CAMERA below the top timer & compact stats!
            if (showCameraStage) {
                DualCameraStage(
                    cameraManager = cameraManager,
                    videoManager = videoManager,
                    cameraStatus = cameraStatus,
                    videoQuality = settings.videoQuality,
                    dualCameraEnabled = settings.dualCameraEnabled,
                    dualSwapPrimary = settings.dualSwapPrimary,
                    isRunning = isRunning,
                    onToggleDualMode = onToggleDualMode,
                    onSwapPrimary = onSwapPrimaryLens,
                    onHidePreview = { onSetCameraVisible(false) },
                    onTurnOffCamera = { onToggleAutoCamera(false) },
                    onStagePressDown = onPadPressDown,
                    onStageRelease = onPadRelease,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                )
            }
        }
    }

    solvePendingDelete?.let { solve ->
        ConfirmDeleteDialog(
            title = "Xóa lần giải?",
            message = "Xóa kết quả ${TimeFormatter.formatSolve(solve)}s (#${solve.solveNumber})? Thống kê và kỷ lục sẽ được tính lại.",
            onConfirm = {
                onDeleteSolve(solve)
                solvePendingDelete = null
            },
            onDismiss = { solvePendingDelete = null },
        )
    }

    if (showPermissionDeniedDialog) {
        AlertDialog(
            onDismissRequest = { showPermissionDeniedDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            title = { Text("Hướng dẫn cấp quyền Camera") },
            text = {
                Text(
                    "Bạn đã từ chối quyền Camera. Để tự bật camera kép và tự lưu video khi phá PB hoặc tiệm cận PB (+≤3s), hãy vào Cài đặt → Quyền → Camera (và Micro nếu muốn ghi âm). Đồng hồ bấm giờ vẫn hoạt động đầy đủ."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showPermissionDeniedDialog = false
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", context.packageName, null)
                    }
                    runCatching { context.startActivity(intent) }
                }) {
                    Text("Mở Cài đặt", color = NeonCyan)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPermissionDeniedDialog = false }) {
                    Text("Để sau", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
        )
    }
}

@Composable
private fun CompactStatPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
        shape = RoundedCornerShape(9.dp),
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 7.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(3.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                ),
                color = if (value == "--") MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f) else accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
