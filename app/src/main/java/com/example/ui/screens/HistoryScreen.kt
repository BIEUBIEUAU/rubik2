package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.PenaltyType
import com.example.data.SolveRecord
import com.example.domain.StatsEngine
import com.example.domain.TimeFormatter
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.MetricTile
import com.example.ui.components.SolveDetailDialog
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.RecordGold
import com.example.ui.theme.SignalRed
import java.util.Calendar
import java.util.Locale

private enum class HistoryFilterMode(val label: String) {
    ALL("Tất cả"),
    TODAY("Hôm nay"),
    WEEK("Tuần này"),
    DAY("Theo ngày"),
    MONTH("Theo tháng"),
    YEAR("Theo năm"),
}

private enum class HistorySortMode(val label: String) {
    NEWEST("Mới nhất"),
    FASTEST("Nhanh nhất"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    solves: List<SolveRecord>,
    onTogglePenalty: (SolveRecord, PenaltyType) -> Unit,
    onUpdateDuration: (SolveRecord, Long) -> Unit,
    onUpdateNotes: (SolveRecord, String) -> Unit,
    onDeleteSolve: (SolveRecord) -> Unit,
    onWatchVideo: (SolveRecord) -> Unit,
    onNotifyMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var filterMode by remember { mutableStateOf(HistoryFilterMode.ALL) }
    var sortMode by remember { mutableStateOf(HistorySortMode.NEWEST) }

    val nowCal = remember { Calendar.getInstance() }
    var filterYear by remember { mutableIntStateOf(nowCal.get(Calendar.YEAR)) }
    var filterMonth by remember { mutableIntStateOf(nowCal.get(Calendar.MONTH)) }
    var filterDay by remember { mutableIntStateOf(nowCal.get(Calendar.DAY_OF_MONTH)) }

    var showDatePicker by remember { mutableStateOf(false) }
    var showMonthYearPicker by remember { mutableStateOf(false) }
    var selectedSolve by remember { mutableStateOf<SolveRecord?>(null) }
    var solvePendingDelete by remember { mutableStateOf<SolveRecord?>(null) }

    val displayedSolves = remember(filterMode, sortMode, filterYear, filterMonth, filterDay, solves) {
        val filtered = when (filterMode) {
            HistoryFilterMode.ALL -> solves
            HistoryFilterMode.TODAY -> StatsEngine.filterToday(solves)
            HistoryFilterMode.WEEK -> StatsEngine.filterThisWeek(solves)
            HistoryFilterMode.DAY -> StatsEngine.filterByDay(solves, filterYear, filterMonth, filterDay)
            HistoryFilterMode.MONTH -> StatsEngine.filterByMonth(solves, filterYear, filterMonth)
            HistoryFilterMode.YEAR -> StatsEngine.filterByYear(solves, filterYear)
        }
        when (sortMode) {
            HistorySortMode.NEWEST -> filtered.sortedWith(compareByDescending<SolveRecord> { it.timestampMillis }.thenByDescending { it.id })
            HistorySortMode.FASTEST -> filtered.sortedWith(compareBy { it.effectiveDurationMillis ?: Long.MAX_VALUE })
        }
    }

    val validTimes = remember(displayedSolves) { displayedSolves.mapNotNull { it.effectiveDurationMillis } }
    val bestMs = validTimes.minOrNull()
    val meanMs = if (validTimes.isNotEmpty()) validTimes.sum() / validTimes.size else null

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
            Text("Lịch sử 3x3", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
            Surface(
                onClick = {
                    sortMode = if (sortMode == HistorySortMode.NEWEST) HistorySortMode.FASTEST else HistorySortMode.NEWEST
                },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, if (sortMode == HistorySortMode.FASTEST) NeonCyan else MaterialTheme.colorScheme.outline),
                modifier = Modifier.height(48.dp).testTag("history_sort_button"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "Sắp xếp", tint = NeonCyan, modifier = Modifier.size(18.dp))
                    Text(sortMode.label, style = MaterialTheme.typography.labelMedium, color = NeonCyan)
                }
            }
        }

        // Full filter chips: All, Today, Week, Day, Month, Year
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(HistoryFilterMode.entries) { mode ->
                FilterChip(
                    selected = filterMode == mode,
                    onClick = {
                        filterMode = mode
                        when (mode) {
                            HistoryFilterMode.DAY -> showDatePicker = true
                            HistoryFilterMode.MONTH, HistoryFilterMode.YEAR -> showMonthYearPicker = true
                            else -> Unit
                        }
                    },
                    label = {
                        val txt = when {
                            mode == HistoryFilterMode.DAY && filterMode == HistoryFilterMode.DAY ->
                                String.format(Locale.US, "%02d/%02d/%d", filterDay, filterMonth + 1, filterYear)
                            mode == HistoryFilterMode.MONTH && filterMode == HistoryFilterMode.MONTH ->
                                String.format(Locale.US, "Th %02d/%d", filterMonth + 1, filterYear)
                            mode == HistoryFilterMode.YEAR && filterMode == HistoryFilterMode.YEAR ->
                                "Năm $filterYear"
                            else -> mode.label
                        }
                        Text(txt)
                    },
                    leadingIcon = if (mode == HistoryFilterMode.DAY || mode == HistoryFilterMode.MONTH || mode == HistoryFilterMode.YEAR) {
                        { Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(15.dp)) }
                    } else null,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = NeonCyan.copy(alpha = 0.2f),
                        selectedLabelColor = NeonCyan,
                        selectedLeadingIconColor = NeonCyan,
                    ),
                )
            }
        }

        // Summary metrics
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricTile("Tốt nhất", bestMs?.let { "${TimeFormatter.formatMillis(it)}s" } ?: "--", RecordGold, Icons.Rounded.EmojiEvents, modifier = Modifier.weight(1f))
            MetricTile("Trung bình", meanMs?.let { "${TimeFormatter.formatMillis(it)}s" } ?: "--", NeonCyan, Icons.Rounded.Speed, modifier = Modifier.weight(1f))
            MetricTile("Số lượt", "${displayedSolves.size}", NeonGreen, modifier = Modifier.weight(0.75f))
        }

        if (displayedSolves.isEmpty()) {
            Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.History, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(48.dp))
                    Text("Chưa có lượt giải 3x3 nào phù hợp bộ lọc", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(displayedSolves, key = { it.id }) { solve ->
                    SolveRowCard(
                        solve = solve,
                        onClick = { selectedSolve = solve },
                        onPlayVideo = { onWatchVideo(solve) },
                    )
                }
            }
        }
    }

    selectedSolve?.let { solve ->
        val fresh = solves.firstOrNull { it.id == solve.id } ?: solve
        SolveDetailDialog(
            solve = fresh,
            onDismiss = { selectedSolve = null },
            onTogglePenalty = { p -> onTogglePenalty(fresh, p) },
            onUpdateDuration = { ms -> onUpdateDuration(fresh, ms) },
            onUpdateNotes = { note -> onUpdateNotes(fresh, note) },
            onCopyScramble = { text ->
                val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cb.setPrimaryClip(ClipData.newPlainText("Scramble 3x3", text))
                onNotifyMessage("Đã sao chép scramble.")
            },
            onWatchVideo = {
                selectedSolve = null
                onWatchVideo(fresh)
            },
            onRequestDelete = {
                selectedSolve = null
                solvePendingDelete = fresh
            },
        )
    }

    solvePendingDelete?.let { solve ->
        ConfirmDeleteDialog(
            title = "Xóa lần giải?",
            message = "Xóa kết quả ${TimeFormatter.formatSolve(solve)}s (#${solve.solveNumber}) khỏi lịch sử? Thống kê sẽ được tính lại.",
            onConfirm = {
                onDeleteSolve(solve)
                solvePendingDelete = null
            },
            onDismiss = { solvePendingDelete = null },
        )
    }

    if (showDatePicker) {
        val initialMillis = remember(filterYear, filterMonth, filterDay) {
            Calendar.getInstance().apply { set(filterYear, filterMonth, filterDay, 12, 0, 0) }.timeInMillis
        }
        val state = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { ms ->
                        val c = Calendar.getInstance().apply { timeInMillis = ms }
                        filterYear = c.get(Calendar.YEAR)
                        filterMonth = c.get(Calendar.MONTH)
                        filterDay = c.get(Calendar.DAY_OF_MONTH)
                    }
                    showDatePicker = false
                }) { Text("Chọn", color = NeonCyan) }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Đóng") } },
        ) { DatePicker(state = state) }
    }

    if (showMonthYearPicker) {
        AlertDialog(
            onDismissRequest = { showMonthYearPicker = false },
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            title = { Text(if (filterMode == HistoryFilterMode.MONTH) "Chọn tháng & năm" else "Chọn năm") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { filterYear-- }) { Icon(Icons.Rounded.ChevronLeft, contentDescription = "Năm trước") }
                        Text("Năm $filterYear", style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFamily), color = NeonCyan)
                        IconButton(onClick = { filterYear++ }) { Icon(Icons.Rounded.ChevronRight, contentDescription = "Năm sau") }
                    }
                    if (filterMode == HistoryFilterMode.MONTH) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (row in 0..2) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    for (col in 0..3) {
                                        val m = row * 4 + col
                                        val isSel = filterMonth == m
                                        Surface(
                                            onClick = { filterMonth = m },
                                            color = if (isSel) NeonCyan.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surface,
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, if (isSel) NeonCyan else MaterialTheme.colorScheme.outline),
                                            modifier = Modifier.weight(1f).height(48.dp),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text("T${m + 1}", color = if (isSel) NeonCyan else MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showMonthYearPicker = false }) { Text("Áp dụng", color = NeonCyan) } },
        )
    }
}

@Composable
private fun SolveRowCard(
    solve: SolveRecord,
    onClick: () -> Unit,
    onPlayVideo: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).testTag("solve_row_${solve.id}"),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (solve.isPersonalBest) RecordGold.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "#${solve.solveNumber.takeIf { it > 0 } ?: solve.id}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(38.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "${TimeFormatter.formatSolve(solve)}s",
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold),
                        color = when {
                            solve.penaltyEnum == PenaltyType.DNF -> SignalRed
                            solve.isPersonalBest -> RecordGold
                            else -> MaterialTheme.colorScheme.onSurface
                        },
                    )
                    if (solve.isPersonalBest) {
                        Surface(color = RecordGold.copy(alpha = 0.2f), shape = RoundedCornerShape(6.dp)) {
                            Text("PB", style = MaterialTheme.typography.labelSmall, color = RecordGold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                        }
                    }
                    if (solve.notes.isNotBlank()) {
                        Icon(Icons.Rounded.Notes, contentDescription = "Có ghi chú", tint = NeonCyan, modifier = Modifier.size(14.dp))
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (solve.notes.isNotBlank()) solve.notes else solve.scramble,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = if (solve.notes.isNotBlank()) MaterialTheme.typography.bodySmall.fontFamily else JetBrainsMonoFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (solve.hasSavedVideo) {
                IconButton(onClick = onPlayVideo) {
                    Icon(Icons.Rounded.Videocam, contentDescription = "Xem video kỷ lục", tint = RecordGold)
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(TimeFormatter.formatShortTime(solve.timestampMillis), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(TimeFormatter.formatDate(solve.timestampMillis), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
