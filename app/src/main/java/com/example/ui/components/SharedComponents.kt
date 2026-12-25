package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.PenaltyType
import com.example.data.SolveRecord
import com.example.domain.TimeFormatter
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.OnNeonDark
import com.example.ui.theme.RecordGold
import com.example.ui.theme.SignalRed

@Composable
fun MetricTile(
    label: String,
    value: String,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    icon: ImageVector? = null,
    sublabel: String? = null,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(13.dp),
                    )
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(3.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                ),
                color = if (value == "--") MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f) else accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (sublabel != null) {
                Text(
                    text = sublabel,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun ConfirmDeleteDialog(
    title: String,
    message: String,
    confirmText: String = "Xóa",
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = { Text(message, style = MaterialTheme.typography.bodyLarge) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = SignalRed, contentColor = Color.White),
                modifier = Modifier.testTag("confirm_delete_button"),
            ) {
                Text(confirmText)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Hủy", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
    )
}

@Composable
fun SolveDetailDialog(
    solve: SolveRecord,
    onDismiss: () -> Unit,
    onTogglePenalty: (PenaltyType) -> Unit,
    onUpdateDuration: (Long) -> Unit,
    onUpdateNotes: (String) -> Unit,
    onCopyScramble: (String) -> Unit,
    onWatchVideo: () -> Unit,
    onRequestDelete: () -> Unit,
) {
    var editingTime by remember(solve.id) { mutableStateOf(false) }
    var timeInput by remember(solve.id, solve.rawDurationMillis) {
        mutableStateOf(TimeFormatter.formatMillis(solve.rawDurationMillis))
    }
    var timeError by remember { mutableStateOf(false) }
    var notesText by remember(solve.id, solve.notes) { mutableStateOf(solve.notes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        color = NeonCyan.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text(
                            text = "3x3 #${solve.solveNumber.takeIf { it > 0 } ?: solve.id}",
                            color = NeonCyan,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                    if (solve.isPersonalBest) {
                        Surface(
                            color = RecordGold.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = RecordGold, modifier = Modifier.size(13.dp))
                                Text("PB", color = RecordGold, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                Text(
                    text = TimeFormatter.formatDateTime(solve.timestampMillis),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (!editingTime) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = TimeFormatter.formatSolve(solve),
                            style = MaterialTheme.typography.displayMedium.copy(fontFamily = JetBrainsMonoFamily),
                            color = when {
                                solve.penaltyEnum == PenaltyType.DNF -> SignalRed
                                solve.isPersonalBest -> RecordGold
                                else -> NeonCyan
                            },
                        )
                        IconButton(onClick = { editingTime = true }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Sửa thời gian", tint = NeonCyan)
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = timeInput,
                            onValueChange = {
                                timeInput = it
                                timeError = false
                            },
                            label = { Text("Thời gian (giây, vd: 12.345 hoặc 1:02.500)") },
                            isError = timeError,
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { editingTime = false }) {
                                Text("Hủy", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Button(
                                onClick = {
                                    val parsed = TimeFormatter.parseSecondsToMillis(timeInput)
                                    if (parsed != null) {
                                        onUpdateDuration(parsed)
                                        editingTime = false
                                    } else {
                                        timeError = true
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = OnNeonDark),
                            ) {
                                Text("Lưu giờ")
                            }
                        }
                    }
                }

                // Scramble card with copy button
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Scramble 3x3", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { onCopyScramble(solve.scramble) }) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Sao chép scramble", tint = NeonCyan, modifier = Modifier.size(18.dp))
                            }
                        }
                        Text(
                            text = solve.scramble,
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily, lineHeight = 20.sp),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = solve.penaltyEnum == PenaltyType.NONE,
                        onClick = { onTogglePenalty(PenaltyType.NONE) },
                        label = { Text("Hợp lệ") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = NeonGreen.copy(alpha = 0.2f),
                            selectedLabelColor = NeonGreen,
                        ),
                    )
                    FilterChip(
                        selected = solve.penaltyEnum == PenaltyType.PLUS_TWO,
                        onClick = { onTogglePenalty(PenaltyType.PLUS_TWO) },
                        label = { Text("+2") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = RecordGold.copy(alpha = 0.2f),
                            selectedLabelColor = RecordGold,
                        ),
                    )
                    FilterChip(
                        selected = solve.penaltyEnum == PenaltyType.DNF,
                        onClick = { onTogglePenalty(PenaltyType.DNF) },
                        label = { Text("DNF") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SignalRed.copy(alpha = 0.22f),
                            selectedLabelColor = SignalRed,
                        ),
                    )
                }

                // Notes input
                OutlinedTextField(
                    value = notesText,
                    onValueChange = { notesText = it },
                    label = { Text("Ghi chú lượt giải") },
                    placeholder = { Text("Ví dụ: PLL skip, F2L mượt…") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (notesText.trim() != solve.notes.trim()) {
                    TextButton(
                        onClick = { onUpdateNotes(notesText) },
                        modifier = Modifier.align(Alignment.End),
                    ) {
                        Text("Lưu ghi chú", color = NeonGreen)
                    }
                }

                if (solve.hasSavedVideo) {
                    val btnColor = if (solve.isPersonalBest) RecordGold else NeonGreen
                    Button(
                        onClick = onWatchVideo,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = btnColor, contentColor = OnNeonDark),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (solve.isPersonalBest) "Xem video kỷ lục (${solve.videoQuality ?: "HD"})"
                            else "Xem video gần PB (${solve.videoQuality ?: "HD"})"
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (notesText.trim() != solve.notes.trim()) {
                    onUpdateNotes(notesText)
                }
                onDismiss()
            }) {
                Text("Đóng", color = NeonCyan)
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onRequestDelete,
                border = BorderStroke(1.dp, SignalRed.copy(alpha = 0.6f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = SignalRed),
            ) {
                Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Xóa")
            }
        },
    )
}
