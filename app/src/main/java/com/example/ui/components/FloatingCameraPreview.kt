package com.example.ui.components

import android.os.SystemClock
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlipCameraAndroid
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.camera.CameraManager
import com.example.camera.CameraUiStatus
import com.example.camera.VideoRecordingManager
import com.example.data.VideoQualityOption
import com.example.ui.theme.BorderFocus
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.RecordAmber
import com.example.ui.theme.SignalRed
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.TextPrimary
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * Full-width CameraX stage that takes the bottom space below the top timer and compact stats.
 * Supports CameraX 1.5.0 ConcurrentCamera dual-video composition:
 *   - Primary layer: full view
 *   - Secondary layer: 1/6 area on the left edge (hands/cube angle)
 * Gracefully shows honest single-camera status if the device lacks hardware concurrent cameras.
 */
@Composable
fun DualCameraStage(
    cameraManager: CameraManager,
    videoManager: VideoRecordingManager,
    cameraStatus: CameraUiStatus,
    videoQuality: VideoQualityOption,
    dualCameraEnabled: Boolean,
    dualSwapPrimary: Boolean,
    isRunning: Boolean,
    onToggleDualMode: () -> Unit,
    onSwapPrimary: () -> Unit,
    onHidePreview: () -> Unit,
    onTurnOffCamera: () -> Unit,
    onStagePressDown: () -> Unit = {},
    onStageRelease: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    // Bind strictly once per foreground start and unbind on stop/destroy.
    // Note: LifecycleRegistry automatically dispatches ON_START when addObserver()
    // is called on an already-started LifecycleOwner, avoiding duplicate bindings.
    DisposableEffect(lifecycleOwner, videoQuality, dualCameraEnabled, dualSwapPrimary) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    cameraManager.bindCamera(
                        lifecycleOwner = lifecycleOwner,
                        previewView = previewView,
                        qualityOption = videoQuality,
                        dualCameraEnabled = dualCameraEnabled,
                        dualSwapPrimary = dualSwapPrimary,
                        onBeforeUnbind = { videoManager.stopStraySessionImmediately() },
                    )
                }
                Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_DESTROY -> {
                    cameraManager.unbind { videoManager.stopStraySessionImmediately() }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            cameraManager.unbind { videoManager.stopStraySessionImmediately() }
        }
    }

    val isRecording = cameraStatus is CameraUiStatus.Recording
    val isDualActive = when (cameraStatus) {
        is CameraUiStatus.Ready -> cameraStatus.isDualActive
        is CameraUiStatus.Recording -> cameraStatus.isDualActive
        else -> false
    }
    val fallbackReason = (cameraStatus as? CameraUiStatus.Ready)?.dualFallbackReason
    val recordingSupported = (cameraStatus as? CameraUiStatus.Ready)?.recordingSupported ?: true

    var recElapsedSec by remember { mutableLongStateOf(0L) }
    LaunchedEffect(cameraStatus) {
        if (cameraStatus is CameraUiStatus.Recording) {
            while (true) {
                recElapsedSec = ((SystemClock.elapsedRealtimeNanos() - cameraStatus.startedAtNanos) / 1_000_000_000L)
                    .coerceAtLeast(0L)
                delay(250L)
            }
        } else {
            recElapsedSec = 0L
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "rec_pulse_stage")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(550), RepeatMode.Reverse),
        label = "rec_alpha_stage",
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("dual_camera_stage"),
        shape = RoundedCornerShape(20.dp),
        color = SurfaceCard,
        border = BorderStroke(
            width = if (isRecording) 2.dp else 1.dp,
            color = if (isRecording) SignalRed else BorderFocus,
        ),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(20.dp)),
            )

            // Touch pad layer excluding top HUD & bottom camera buttons so buttons never arm the timer
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 42.dp, bottom = if (isRunning) 0.dp else 52.dp)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = true)
                            onStagePressDown()
                            waitForUpOrCancellation()
                            onStageRelease()
                        }
                    },
            )

            // Visual 1/6 top-left guide tag directly beneath the secondary camera PiP
            if (isDualActive) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 8.dp, top = (maxHeight * 0.35f) + 4.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.62f))
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = if (dualSwapPrimary) "TRƯỚC (1/6)" else "TAY/CUBE (1/6)",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = JetBrainsMonoFamily,
                        ),
                        color = NeonCyan,
                    )
                }
            }

            if (cameraStatus is CameraUiStatus.Error) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.82f))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(Icons.Rounded.Videocam, contentDescription = null, tint = SignalRed, modifier = Modifier.size(28.dp))
                    Text(
                        text = cameraStatus.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            // Top status bar: REC badge + Dual/Single status + honest fallback notice
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    color = Color.Black.copy(alpha = 0.68f),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        if (isRecording) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .alpha(pulseAlpha)
                                    .clip(CircleShape)
                                    .background(SignalRed)
                            )
                            Text(
                                text = String.format(Locale.US, "REC %02d:%02d", recElapsedSec / 60, recElapsedSec % 60),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily, fontSize = 10.sp),
                                color = TextPrimary,
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (isDualActive) NeonGreen else NeonCyan)
                            )
                            Text(
                                text = when {
                                    isDualActive -> "KÉP • ${videoQuality.code}"
                                    else -> "ĐƠN • ${videoQuality.code}"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily, fontSize = 10.sp),
                                color = TextPrimary,
                            )
                        }
                    }
                }

                if (!recordingSupported && !isRunning) {
                    Surface(
                        color = RecordAmber.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, RecordAmber.copy(alpha = 0.55f)),
                    ) {
                        Text(
                            text = "Chỉ xem trước (thiếu codec quay)",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = RecordAmber,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                } else if (!isDualActive && fallbackReason != null && dualCameraEnabled && !isRunning) {
                    Surface(
                        color = RecordAmber.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, RecordAmber.copy(alpha = 0.55f)),
                    ) {
                        Text(
                            text = "Máy chưa hỗ trợ cam kép",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = RecordAmber,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                } else {
                    Surface(
                        color = Color.Black.copy(alpha = 0.58f),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text(
                            text = if (isDualActive) {
                                if (dualSwapPrimary) "Chính: Sau • Phụ: Trước" else "Chính: Trước • Phụ: Sau"
                            } else {
                                if (cameraManager.usingFrontCamera) "Camera trước" else "Camera sau"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = TextPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            // Bottom quick controls (hide while actively solving to avoid accidental taps)
            if (!isRunning) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.52f)),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onToggleDualMode,
                        modifier = Modifier.weight(1f).testTag("camera_toggle_dual_button"),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Cameraswitch,
                                contentDescription = "Bật/tắt chế độ camera kép",
                                tint = if (dualCameraEnabled) NeonGreen else TextPrimary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = if (dualCameraEnabled) "KÉP" else "ĐƠN",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = if (dualCameraEnabled) NeonGreen else TextPrimary,
                            )
                        }
                    }
                    IconButton(
                        onClick = onSwapPrimary,
                        modifier = Modifier.weight(1f).testTag("camera_swap_lens_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FlipCameraAndroid,
                            contentDescription = "Đổi camera chính/phụ",
                            tint = NeonCyan,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    IconButton(
                        onClick = onHidePreview,
                        modifier = Modifier.weight(1f).testTag("camera_hide_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VisibilityOff,
                            contentDescription = "Ẩn khung camera",
                            tint = TextPrimary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    IconButton(
                        onClick = onTurnOffCamera,
                        modifier = Modifier.weight(1f).testTag("camera_close_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Tắt camera",
                            tint = SignalRed,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }
        }
    }
}
