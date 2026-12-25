package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.VideoStatus
import com.example.domain.TimeFormatter
import com.example.ui.PbCelebrationState
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.OnNeonDark
import com.example.ui.theme.RecordAmber
import com.example.ui.theme.RecordGold
import com.example.ui.theme.SignalRed
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun PbCelebrationBanner(
    celebration: PbCelebrationState?,
    onWatchVideo: (Long) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = celebration != null,
        enter = fadeIn() + slideInVertically { -it / 2 },
        exit = fadeOut() + slideOutVertically { -it / 2 },
        modifier = modifier,
    ) {
        if (celebration != null) {
            val isNear = celebration.isNearPb
            val primaryAccent = if (isNear) NeonGreen else RecordGold
            val secondaryAccent = if (isNear) com.example.ui.theme.NeonCyan else RecordAmber
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pb_celebration_banner"),
                shape = RoundedCornerShape(14.dp),
                color = SurfaceElevated,
                border = BorderStroke(
                    width = 1.2.dp,
                    brush = Brush.horizontalGradient(listOf(primaryAccent, secondaryAccent)),
                ),
                shadowElevation = 8.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    primaryAccent.copy(alpha = 0.14f),
                                    secondaryAccent.copy(alpha = 0.04f),
                                )
                            )
                        )
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(primaryAccent.copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.EmojiEvents,
                                contentDescription = if (isNear) "Gần kỷ lục" else "Kỷ lục mới",
                                tint = primaryAccent,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    isNear -> "GẦN KỶ LỤC (+≤3s) • 3x3"
                                    celebration.isFirstSolve -> "KỶ LỤC ĐẦU TIÊN • 3x3"
                                    else -> "KỶ LỤC MỚI! • 3x3"
                                },
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = primaryAccent,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "${TimeFormatter.formatMillis(celebration.durationMillis)}s",
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                                    color = TextPrimary,
                                )
                                if (celebration.previousBestMillis != null) {
                                    val delta = celebration.durationMillis - celebration.previousBestMillis
                                    Text(
                                        text = TimeFormatter.formatDelta(delta),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (delta <= 0L) NeonGreen else secondaryAccent,
                                    )
                                }
                            }
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = "Đóng", tint = TextSecondary, modifier = Modifier.size(18.dp))
                        }
                    }

                    if (celebration.videoStatus != VideoStatus.NONE) {
                        Spacer(Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                when (celebration.videoStatus) {
                                    VideoStatus.PROCESSING -> {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(13.dp),
                                            strokeWidth = 2.dp,
                                            color = primaryAccent,
                                        )
                                        Text(
                                            text = if (isNear) "Đang lưu video gần PB…" else "Đang hoàn tất video PB…",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary,
                                        )
                                    }
                                    VideoStatus.SAVED -> {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = NeonGreen, modifier = Modifier.size(15.dp))
                                        Text(
                                            text = if (isNear) "Đã lưu video gần kỷ lục!" else "Đã tự động lưu video kỷ lục!",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = NeonGreen,
                                        )
                                    }
                                    VideoStatus.FAILED -> {
                                        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = SignalRed, modifier = Modifier.size(15.dp))
                                        Text(
                                            text = celebration.videoErrorMessage ?: "Không lưu được video (vẫn đã lưu thời gian)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SignalRed,
                                        )
                                    }
                                    VideoStatus.NONE -> Unit
                                }
                            }
                            if (celebration.videoStatus == VideoStatus.SAVED) {
                                Button(
                                    onClick = { onWatchVideo(celebration.solveId) },
                                    colors = ButtonDefaults.buttonColors(containerColor = primaryAccent, contentColor = OnNeonDark),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.height(48.dp).testTag("pb_watch_video_button"),
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Xem ngay")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
