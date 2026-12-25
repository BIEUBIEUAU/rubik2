package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MilitaryTech
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.SolveRecord
import com.example.domain.AchievementBadge
import com.example.domain.BadgeId
import com.example.domain.Rubik3x3Stats
import com.example.domain.StatsEngine
import com.example.domain.StatsTimeRange
import com.example.domain.TimeFormatter
import com.example.ui.components.ChartPoint
import com.example.ui.components.DailySolveCountBarChart
import com.example.ui.components.MetricTile
import com.example.ui.components.ProgressLineChart
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.RecordGold
import com.example.ui.theme.SignalRed

private enum class StatsChartMode(val label: String) {
    DAILY("Theo ngày"),
    WEEKLY("Theo tuần"),
    MONTHLY("Theo tháng"),
}

@Composable
fun StatsScreen(
    solves: List<SolveRecord>,
    stats: Rubik3x3Stats,
    badges: List<AchievementBadge>,
    modifier: Modifier = Modifier,
) {
    var selectedRange by remember { mutableStateOf(StatsTimeRange.DAYS_30) }
    var chartMode by remember { mutableStateOf(StatsChartMode.DAILY) }

    val rangedSolves = remember(solves, selectedRange) {
        StatsEngine.filterByRange(solves, selectedRange)
    }
    val dailyBuckets = remember(rangedSolves) { StatsEngine.buildDailyTrends(rangedSolves) }
    val weeklyBuckets = remember(rangedSolves) { StatsEngine.buildWeeklyTrends(rangedSolves) }
    val monthlyBuckets = remember(rangedSolves) { StatsEngine.buildMonthlyTrends(rangedSolves) }

    val chartPoints = remember(chartMode, dailyBuckets, weeklyBuckets, monthlyBuckets, stats.bestMillis) {
        val buckets = when (chartMode) {
            StatsChartMode.DAILY -> dailyBuckets
            StatsChartMode.WEEKLY -> weeklyBuckets
            StatsChartMode.MONTHLY -> monthlyBuckets
        }
        buckets.mapNotNull { b ->
            val avg = b.meanMillis ?: return@mapNotNull null
            ChartPoint(
                label = b.label,
                valueMillis = avg,
                secondaryMillis = b.bestMillis,
                isPb = stats.bestMillis != null && b.bestMillis == stats.bestMillis,
            )
        }
    }

    val unlockedCount = remember(badges) { badges.count { it.unlocked } }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 14.dp),
        contentPadding = PaddingValues(top = 10.dp, bottom = 22.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Thống kê 3x3", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
                stats.trendDeltaMillis?.let { delta ->
                    val improved = delta <= 0L
                    Surface(
                        color = (if (improved) NeonGreen else SignalRed).copy(alpha = 0.16f),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = if (improved) Icons.Rounded.TrendingDown else Icons.Rounded.TrendingUp,
                                contentDescription = null,
                                tint = if (improved) NeonGreen else SignalRed,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = TimeFormatter.formatDelta(delta),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (improved) NeonGreen else SignalRed,
                            )
                        }
                    }
                }
            }
        }

        // KPI Section: Today & All-time
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Thành tích hôm nay", style = MaterialTheme.typography.labelLarge, color = NeonGreen)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile("Lượt giải", "${stats.todayCount}", MaterialTheme.colorScheme.onBackground, Icons.Rounded.Today, modifier = Modifier.weight(0.75f))
                    MetricTile("Best hôm nay", stats.todayBestMillis?.let { "${TimeFormatter.formatMillis(it)}s" } ?: "--", NeonGreen, Icons.Rounded.EmojiEvents, modifier = Modifier.weight(1f))
                    MetricTile("TB hôm nay", stats.todayMeanMillis?.let { "${TimeFormatter.formatMillis(it)}s" } ?: "--", NeonCyan, Icons.Rounded.Speed, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile("Ao5 hôm nay", TimeFormatter.formatAverage(stats.todayAo5Millis, stats.todayAo5IsDnf), if (stats.todayAo5IsDnf) SignalRed else NeonCyan, modifier = Modifier.weight(1f))
                    MetricTile("Ao12 hôm nay", TimeFormatter.formatAverage(stats.todayAo12Millis, stats.todayAo12IsDnf), if (stats.todayAo12IsDnf) SignalRed else NeonCyan, modifier = Modifier.weight(1f))
                }

                Spacer(Modifier.height(4.dp))
                Text("Mọi thời đại", style = MaterialTheme.typography.labelLarge, color = RecordGold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile(
                        label = "Best single",
                        value = stats.bestMillis?.let { "${TimeFormatter.formatMillis(it)}s" } ?: "--",
                        accentColor = RecordGold,
                        icon = Icons.Rounded.EmojiEvents,
                        sublabel = stats.bestDateMillis?.let { TimeFormatter.formatDate(it) },
                        modifier = Modifier.weight(1f),
                    )
                    MetricTile("TB tất cả", stats.meanMillis?.let { "${TimeFormatter.formatMillis(it)}s" } ?: "--", NeonCyan, Icons.Rounded.Speed, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile("Best Ao5", stats.bestAo5Millis?.let { "${TimeFormatter.formatMillis(it)}s" } ?: "--", RecordGold, modifier = Modifier.weight(1f))
                    MetricTile("Best Ao12", stats.bestAo12Millis?.let { "${TimeFormatter.formatMillis(it)}s" } ?: "--", RecordGold, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile("Current Ao5", TimeFormatter.formatAverage(stats.currentAo5Millis, stats.currentAo5IsDnf), if (stats.currentAo5IsDnf) SignalRed else NeonGreen, modifier = Modifier.weight(1f))
                    MetricTile("Current Ao12", TimeFormatter.formatAverage(stats.currentAo12Millis, stats.currentAo12IsDnf), if (stats.currentAo12IsDnf) SignalRed else NeonCyan, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricTile("Tổng lượt giải", "${stats.totalSolves}", MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
                    MetricTile("Chuỗi ngày", "${stats.currentStreakDays} ngày", NeonGreen, Icons.Rounded.LocalFireDepartment, modifier = Modifier.weight(1f))
                }
            }
        }

        // Time range filter (7d, 30d, 90d, All)
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StatsTimeRange.entries.forEach { range ->
                    FilterChip(
                        selected = selectedRange == range,
                        onClick = { selectedRange = range },
                        label = { Text(range.label) },
                        modifier = Modifier.weight(1f),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = NeonCyan.copy(alpha = 0.2f),
                            selectedLabelColor = NeonCyan,
                        ),
                    )
                }
            }
        }

        // Chart Grouping Switch (Daily / Weekly / Monthly)
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatsChartMode.entries.forEach { mode ->
                    val isSel = chartMode == mode
                    Surface(
                        onClick = { chartMode = mode },
                        color = if (isSel) NeonCyan.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, if (isSel) NeonCyan else MaterialTheme.colorScheme.outline),
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(mode.label, style = MaterialTheme.typography.labelLarge, color = if (isSel) NeonCyan else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        item {
            ProgressLineChart(
                points = chartPoints,
                title = "Xu hướng thành tích 3x3",
                emptyMessage = "Chưa đủ dữ liệu trong khoảng thời gian đã chọn.",
            )
        }

        item {
            DailySolveCountBarChart(buckets = dailyBuckets)
        }

        // Achievement Badges Section (all 10 badges)
        item {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Hệ thống huy hiệu", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
                Surface(color = RecordGold.copy(alpha = 0.18f), shape = RoundedCornerShape(8.dp)) {
                    Text(
                        text = "$unlockedCount/${badges.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = RecordGold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }

        items(badges, key = { it.id.name }) { badge ->
            BadgeRowCard(badge = badge)
        }
    }
}

@Composable
private fun BadgeRowCard(badge: AchievementBadge) {
    val icon = when (badge.id) {
        BadgeId.STREAK_7_DAYS -> Icons.Rounded.LocalFireDepartment
        BadgeId.PB_10_TIMES, BadgeId.FIRST_SOLVE -> Icons.Rounded.EmojiEvents
        BadgeId.SUB_15, BadgeId.SUB_20, BadgeId.SUB_30, BadgeId.SUB_60 -> Icons.Rounded.Bolt
        else -> Icons.Rounded.MilitaryTech
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            1.dp,
            if (badge.unlocked) RecordGold.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outline,
        ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(
                        if (badge.unlocked) RecordGold.copy(alpha = 0.22f)
                        else MaterialTheme.colorScheme.surfaceVariant
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (badge.unlocked) icon else Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = if (badge.unlocked) RecordGold else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = badge.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (badge.unlocked) RecordGold else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = badge.progressLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = if (badge.unlocked) NeonGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = badge.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LinearProgressIndicator(
                    progress = { badge.progressFraction },
                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                    color = if (badge.unlocked) RecordGold else NeonCyan,
                    trackColor = MaterialTheme.colorScheme.outline,
                )
            }
        }
    }
}
