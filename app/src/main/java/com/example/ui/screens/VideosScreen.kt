package com.example.ui.screens

import android.graphics.Bitmap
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.camera.VideoRecordingManager
import com.example.data.SolveRecord
import com.example.domain.TimeFormatter
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.OnNeonDark
import com.example.ui.theme.RecordGold
import com.example.ui.theme.SignalRed
import com.example.ui.theme.SurfaceHighest
import com.example.ui.theme.TextPrimary

private enum class VideoFilter(val label: String) {
    ALL("Tất cả"),
    PB_ONLY("Kỷ lục PB"),
    NEAR_PB("Gần PB ≤3s"),
}

@Composable
fun VideosScreen(
    pbVideos: List<SolveRecord>,
    videoManager: VideoRecordingManager,
    onPlayVideo: (SolveRecord) -> Unit,
    onRenameVideo: (SolveRecord, String) -> Unit,
    onShareVideo: (SolveRecord) -> Unit,
    onDeleteVideo: (SolveRecord) -> Unit,
    modifier: Modifier = Modifier,
) {
    var renameTarget by remember { mutableStateOf<SolveRecord?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<SolveRecord?>(null) }
    var activeFilter by remember { mutableStateOf(VideoFilter.ALL) }

    val filteredVideos = remember(pbVideos, activeFilter) {
        when (activeFilter) {
            VideoFilter.ALL -> pbVideos
            VideoFilter.PB_ONLY -> pbVideos.filter { it.isPersonalBest }
            VideoFilter.NEAR_PB -> pbVideos.filter { !it.isPersonalBest }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Video kỷ lục & gần PB", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
            Surface(color = RecordGold.copy(alpha = 0.16f), shape = RoundedCornerShape(10.dp)) {
                Text(
                    text = "${filteredVideos.size} video",
                    style = MaterialTheme.typography.labelSmall,
                    color = RecordGold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VideoFilter.entries.forEach { f ->
                FilterChip(
                    selected = activeFilter == f,
                    onClick = { activeFilter = f },
                    label = { Text(f.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = if (f == VideoFilter.NEAR_PB) NeonGreen.copy(alpha = 0.2f) else RecordGold.copy(alpha = 0.2f),
                        selectedLabelColor = if (f == VideoFilter.NEAR_PB) NeonGreen else RecordGold,
                    ),
                )
            }
        }

        if (filteredVideos.isEmpty()) {
            Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(horizontal = 24.dp),
                ) {
                    Icon(Icons.Rounded.VideoLibrary, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(56.dp))
                    Text("Chưa có video phù hợp", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                    Text(
                        text = "Ứng dụng tự động lưu video khi bạn phá kỷ lục 3x3 HOẶC đạt thành tích tiệm cận kỷ lục trong vòng +3 giây (ví dụ PB 30s thì 33s vẫn lưu).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(filteredVideos, key = { it.id }) { solve ->
                    PbVideoCard(
                        solve = solve,
                        videoManager = videoManager,
                        onPlay = { onPlayVideo(solve) },
                        onRename = {
                            renameTarget = solve
                            renameText = solve.videoTitle ?: "3x3 #${solve.solveNumber}"
                        },
                        onShare = { onShareVideo(solve) },
                        onDelete = { deleteTarget = solve },
                    )
                }
            }
        }
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            title = { Text("Đổi tên video") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text("Tên video kỷ lục") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameVideo(target, renameText)
                        renameTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = OnNeonDark),
                ) { Text("Lưu") }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Hủy") } },
        )
    }

    deleteTarget?.let { target ->
        ConfirmDeleteDialog(
            title = "Xóa video kỷ lục?",
            message = "Xóa tệp video \"${target.videoTitle ?: "PB 3x3"}\" khỏi máy? Thời gian giải vẫn được giữ trong Lịch sử.",
            onConfirm = {
                onDeleteVideo(target)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null },
        )
    }
}

@Composable
private fun PbVideoCard(
    solve: SolveRecord,
    videoManager: VideoRecordingManager,
    onPlay: () -> Unit,
    onRename: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    val thumbnail by produceState<Bitmap?>(initialValue = null, solve.videoPath) {
        val path = solve.videoPath
        value = if (!path.isNullOrBlank()) videoManager.loadThumbnail(path) else null
    }

    val accentColor = if (solve.isPersonalBest) RecordGold else NeonGreen

    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onPlay).testTag("pb_video_card_${solve.id}"),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.size(width = 112.dp, height = 84.dp).clip(RoundedCornerShape(12.dp)).background(SurfaceHighest),
                    contentAlignment = Alignment.Center,
                ) {
                    val bmp = thumbnail
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Ảnh xem trước video",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Box(
                        modifier = Modifier.size(38.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.65f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Phát video", tint = accentColor, modifier = Modifier.size(24.dp))
                    }
                    Surface(
                        color = Color.Black.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.align(Alignment.BottomEnd).padding(5.dp),
                    ) {
                        Text(
                            text = TimeFormatter.formatVideoDuration(solve.videoDurationMillis),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextPrimary,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(color = NeonCyan.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                            Text(
                                text = "#${solve.solveNumber.takeIf { it > 0 } ?: solve.id}",
                                style = MaterialTheme.typography.labelSmall,
                                color = NeonCyan,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                        Surface(color = accentColor.copy(alpha = 0.2f), shape = RoundedCornerShape(6.dp)) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = accentColor, modifier = Modifier.size(11.dp))
                                Text(
                                    text = if (solve.isPersonalBest) "PB ${TimeFormatter.formatSolve(solve)}s" else "Gần PB ${TimeFormatter.formatSolve(solve)}s",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accentColor,
                                )
                            }
                        }
                    }

                    Text(
                        text = solve.videoTitle ?: "PB 3x3",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    Text(
                        text = solve.scramble,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    Text(
                        text = "${TimeFormatter.formatDateTime(solve.timestampMillis)} • ${solve.videoQuality ?: "720p"} • ${TimeFormatter.formatFileSize(solve.videoSizeBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                IconButton(onClick = onRename) { Icon(Icons.Rounded.Edit, contentDescription = "Đổi tên", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp)) }
                IconButton(onClick = onShare) { Icon(Icons.Rounded.Share, contentDescription = "Chia sẻ", tint = NeonCyan, modifier = Modifier.size(20.dp)) }
                IconButton(onClick = onDelete) { Icon(Icons.Rounded.DeleteOutline, contentDescription = "Xóa", tint = SignalRed, modifier = Modifier.size(20.dp)) }
            }
        }
    }
}
