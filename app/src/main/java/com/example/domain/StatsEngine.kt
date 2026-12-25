package com.example.domain

import com.example.data.PenaltyType
import com.example.data.SolveRecord
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class Rubik3x3Stats(
    val totalSolves: Int = 0,
    val validSolves: Int = 0,
    val bestMillis: Long? = null,
    val bestDateMillis: Long? = null,
    val meanMillis: Long? = null,
    val currentAo5Millis: Long? = null,
    val currentAo5IsDnf: Boolean = false,
    val bestAo5Millis: Long? = null,
    val currentAo12Millis: Long? = null,
    val currentAo12IsDnf: Boolean = false,
    val bestAo12Millis: Long? = null,
    val todayCount: Int = 0,
    val todayBestMillis: Long? = null,
    val todayMeanMillis: Long? = null,
    val todayAo5Millis: Long? = null,
    val todayAo5IsDnf: Boolean = false,
    val todayAo12Millis: Long? = null,
    val todayAo12IsDnf: Boolean = false,
    val pbBreakCount: Int = 0,
    val currentStreakDays: Int = 0,
    val trendDeltaMillis: Long? = null, // negative means faster (improved!)
)

data class TrendBucket(
    val key: String,
    val label: String,
    val solveCount: Int,
    val bestMillis: Long?,
    val meanMillis: Long?,
    val sortKey: Long,
)

data class WcaAverageResult(
    val valueMillis: Long? = null,
    val isDnf: Boolean = false,
)

enum class StatsTimeRange(val label: String, val days: Int?) {
    DAYS_7("7 ngày", 7),
    DAYS_30("30 ngày", 30),
    DAYS_90("90 ngày", 90),
    ALL("Tất cả", null),
}

object TimeFormatter {
    fun formatMillis(millis: Long?, isDnf: Boolean = false): String {
        if (isDnf) return "DNF"
        if (millis == null) return "--"
        val safe = millis.coerceAtLeast(0L)
        val totalSeconds = safe / 1000L
        val ms = safe % 1000L
        return if (totalSeconds >= 60L) {
            val minutes = totalSeconds / 60L
            val seconds = totalSeconds % 60L
            String.format(Locale.US, "%d:%02d.%03d", minutes, seconds, ms)
        } else {
            String.format(Locale.US, "%d.%03d", totalSeconds, ms)
        }
    }

    fun formatSolve(solve: SolveRecord): String {
        return when (solve.penaltyEnum) {
            PenaltyType.DNF -> "DNF"
            PenaltyType.PLUS_TWO -> "${formatMillis(solve.rawDurationMillis + 2_000L)}+"
            PenaltyType.NONE -> formatMillis(solve.rawDurationMillis)
        }
    }

    fun formatAverage(millis: Long?, isDnf: Boolean, withSuffix: Boolean = true): String {
        if (isDnf) return "DNF"
        if (millis == null) return "--"
        return if (withSuffix) "${formatMillis(millis)}s" else formatMillis(millis)
    }

    fun formatDelta(deltaMillis: Long): String {
        val absMs = kotlin.math.abs(deltaMillis)
        val sign = if (deltaMillis <= 0L) "-" else "+"
        return "$sign${formatMillis(absMs)}s"
    }

    fun formatDateTime(timestampMillis: Long): String =
        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(timestampMillis))

    fun formatDate(timestampMillis: Long): String =
        SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(timestampMillis))

    fun formatShortTime(timestampMillis: Long): String =
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(timestampMillis))

    fun formatVideoDuration(millis: Long): String {
        val totalSec = (millis / 1000L).coerceAtLeast(0L)
        val min = totalSec / 60L
        val sec = totalSec % 60L
        return String.format(Locale.US, "%02d:%02d", min, sec)
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        return if (mb >= 1.0) String.format(Locale.US, "%.1f MB", mb)
        else String.format(Locale.US, "%.0f KB", kb)
    }

    fun parseSecondsToMillis(input: String): Long? {
        val cleaned = input.trim().replace(",", ".")
        if (cleaned.isEmpty()) return null
        return try {
            if (cleaned.contains(":")) {
                val parts = cleaned.split(":")
                if (parts.size != 2) return null
                val mins = parts[0].toLongOrNull() ?: return null
                val secs = parts[1].toDoubleOrNull() ?: return null
                if (mins < 0 || secs < 0.0 || secs >= 60.0) return null
                ((mins * 60.0 + secs) * 1000.0).toLong().takeIf { it > 0L }
            } else {
                val secs = cleaned.toDoubleOrNull() ?: return null
                if (secs <= 0.0 || secs > 3600.0) return null
                (secs * 1000.0).toLong().takeIf { it > 0L }
            }
        } catch (_: Exception) {
            null
        }
    }
}

object StatsEngine {

    /**
     * WCA trimmed average of N solves (N >= 3):
     * Drops single fastest and single slowest (DNF counts as slowest).
     * If 2 or more DNFs exist in window, average is DNF.
     */
    fun computeTrimmedAverage(solvesDescending: List<SolveRecord>, windowSize: Int): WcaAverageResult? {
        if (solvesDescending.size < windowSize || windowSize < 3) return null
        val window = solvesDescending.take(windowSize)
        val dnfCount = window.count { it.penaltyEnum == PenaltyType.DNF }
        if (dnfCount >= 2) return WcaAverageResult(valueMillis = null, isDnf = true)

        val validTimes = window.mapNotNull { it.effectiveDurationMillis }.sorted()
        val middle = if (dnfCount == 1) {
            validTimes.drop(1) // DNF dropped as worst, drop fastest valid
        } else {
            validTimes.drop(1).dropLast(1) // drop fastest & slowest valid
        }
        if (middle.isEmpty()) return WcaAverageResult(valueMillis = null, isDnf = true)
        return WcaAverageResult(valueMillis = middle.sum() / middle.size, isDnf = false)
    }

    fun computeBestTrimmedAverage(solvesDescending: List<SolveRecord>, windowSize: Int): Long? {
        if (solvesDescending.size < windowSize) return null
        var best: Long? = null
        for (i in 0..(solvesDescending.size - windowSize)) {
            val res = computeTrimmedAverage(solvesDescending.subList(i, i + windowSize), windowSize)
            val v = res?.valueMillis
            if (res != null && !res.isDnf && v != null) {
                if (best == null || v < best) best = v
            }
        }
        return best
    }

    fun computeStats(
        solvesDescending: List<SolveRecord>,
        nowMillis: Long = System.currentTimeMillis(),
    ): Rubik3x3Stats {
        val validSolves = solvesDescending.filter { it.effectiveDurationMillis != null }
        val bestSolve = validSolves.minByOrNull { it.effectiveDurationMillis!! }
        val validTimes = validSolves.mapNotNull { it.effectiveDurationMillis }

        val todaySolves = filterToday(solvesDescending, nowMillis)
        val todayValid = todaySolves.mapNotNull { it.effectiveDurationMillis }
        val todayAo5 = computeTrimmedAverage(todaySolves, 5)
        val todayAo12 = computeTrimmedAverage(todaySolves, 12)

        val ao5 = computeTrimmedAverage(solvesDescending, 5)
        val ao12 = computeTrimmedAverage(solvesDescending, 12)

        // Compute progression delta (last 5 valid vs previous 5 valid)
        val trendDelta = if (validTimes.size >= 10) {
            val recentMean = validTimes.take(5).sum() / 5
            val priorMean = validTimes.drop(5).take(5).sum() / 5
            recentMean - priorMean
        } else null

        // Count PB breaks chronologically (first solve counts as 1st PB)
        val chronologicalValid = validSolves.sortedWith(compareBy({ it.timestampMillis }, { it.id }))
        var runningBest: Long? = null
        var pbCount = 0
        for (s in chronologicalValid) {
            val eff = s.effectiveDurationMillis ?: continue
            if (runningBest == null || eff < runningBest) {
                runningBest = eff
                pbCount++
            }
        }

        return Rubik3x3Stats(
            totalSolves = solvesDescending.size,
            validSolves = validTimes.size,
            bestMillis = bestSolve?.effectiveDurationMillis,
            bestDateMillis = bestSolve?.timestampMillis,
            meanMillis = if (validTimes.isNotEmpty()) validTimes.sum() / validTimes.size else null,
            currentAo5Millis = ao5?.valueMillis,
            currentAo5IsDnf = ao5?.isDnf == true,
            bestAo5Millis = computeBestTrimmedAverage(solvesDescending, 5),
            currentAo12Millis = ao12?.valueMillis,
            currentAo12IsDnf = ao12?.isDnf == true,
            bestAo12Millis = computeBestTrimmedAverage(solvesDescending, 12),
            todayCount = todaySolves.size,
            todayBestMillis = todayValid.minOrNull(),
            todayMeanMillis = if (todayValid.isNotEmpty()) todayValid.sum() / todayValid.size else null,
            todayAo5Millis = todayAo5?.valueMillis,
            todayAo5IsDnf = todayAo5?.isDnf == true,
            todayAo12Millis = todayAo12?.valueMillis,
            todayAo12IsDnf = todayAo12?.isDnf == true,
            pbBreakCount = pbCount,
            currentStreakDays = computeStreakDays(solvesDescending, nowMillis),
            trendDeltaMillis = trendDelta,
        )
    }

    fun computeStreakDays(solves: List<SolveRecord>, nowMillis: Long = System.currentTimeMillis()): Int {
        if (solves.isEmpty()) return 0
        val dayKeys = solves.map { startOfDayMillis(it.timestampMillis) }.toSet()
        val todayStart = startOfDayMillis(nowMillis)
        val cal = Calendar.getInstance().apply { timeInMillis = todayStart }

        // If no solve today yet, start checking from yesterday so streak isn't broken mid-day
        if (!dayKeys.contains(todayStart)) {
            cal.add(Calendar.DAY_OF_YEAR, -1)
            if (!dayKeys.contains(startOfDayMillis(cal.timeInMillis))) {
                return 0
            }
        }

        var streak = 0
        while (dayKeys.contains(startOfDayMillis(cal.timeInMillis))) {
            streak++
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        return streak
    }

    fun filterByRange(
        solves: List<SolveRecord>,
        range: StatsTimeRange,
        nowMillis: Long = System.currentTimeMillis(),
    ): List<SolveRecord> {
        val days = range.days ?: return solves
        val cal = Calendar.getInstance().apply {
            timeInMillis = startOfDayMillis(nowMillis)
            add(Calendar.DAY_OF_YEAR, -(days - 1))
        }
        val cutoff = cal.timeInMillis
        return solves.filter { it.timestampMillis >= cutoff }
    }

    fun startOfDayMillis(timestampMillis: Long): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = timestampMillis
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun filterToday(solves: List<SolveRecord>, nowMillis: Long = System.currentTimeMillis()): List<SolveRecord> {
        val start = startOfDayMillis(nowMillis)
        val cal = Calendar.getInstance().apply {
            timeInMillis = start
            add(Calendar.DAY_OF_YEAR, 1)
        }
        return solves.filter { it.timestampMillis in start until cal.timeInMillis }
    }

    fun filterThisWeek(solves: List<SolveRecord>, nowMillis: Long = System.currentTimeMillis()): List<SolveRecord> {
        val cal = Calendar.getInstance().apply {
            timeInMillis = startOfDayMillis(nowMillis)
            firstDayOfWeek = Calendar.MONDAY
            set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
            if (timeInMillis > nowMillis) {
                add(Calendar.WEEK_OF_YEAR, -1)
            }
        }
        val start = cal.timeInMillis
        cal.add(Calendar.DAY_OF_YEAR, 7)
        val end = cal.timeInMillis
        return solves.filter { it.timestampMillis in start until end }
    }

    fun filterByDay(solves: List<SolveRecord>, year: Int, monthZeroBased: Int, dayOfMonth: Int): List<SolveRecord> {
        val cal = Calendar.getInstance()
        return solves.filter {
            cal.timeInMillis = it.timestampMillis
            cal.get(Calendar.YEAR) == year &&
                cal.get(Calendar.MONTH) == monthZeroBased &&
                cal.get(Calendar.DAY_OF_MONTH) == dayOfMonth
        }
    }

    fun filterByMonth(solves: List<SolveRecord>, year: Int, monthZeroBased: Int): List<SolveRecord> {
        val cal = Calendar.getInstance()
        return solves.filter {
            cal.timeInMillis = it.timestampMillis
            cal.get(Calendar.YEAR) == year &&
                cal.get(Calendar.MONTH) == monthZeroBased
        }
    }

    fun filterByYear(solves: List<SolveRecord>, year: Int): List<SolveRecord> {
        val cal = Calendar.getInstance()
        return solves.filter {
            cal.timeInMillis = it.timestampMillis
            cal.get(Calendar.YEAR) == year
        }
    }

    fun buildDailyTrends(solves: List<SolveRecord>): List<TrendBucket> {
        val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val labelFmt = SimpleDateFormat("dd/MM", Locale.getDefault())
        return solves
            .groupBy { keyFmt.format(Date(it.timestampMillis)) }
            .map { (key, list) ->
                val valid = list.mapNotNull { it.effectiveDurationMillis }
                val first = list.minOf { it.timestampMillis }
                TrendBucket(
                    key = key,
                    label = labelFmt.format(Date(first)),
                    solveCount = list.size,
                    bestMillis = valid.minOrNull(),
                    meanMillis = if (valid.isNotEmpty()) valid.sum() / valid.size else null,
                    sortKey = startOfDayMillis(first),
                )
            }
            .sortedBy { it.sortKey }
    }

    fun buildWeeklyTrends(solves: List<SolveRecord>): List<TrendBucket> {
        val cal = Calendar.getInstance().apply { firstDayOfWeek = Calendar.MONDAY }
        return solves
            .groupBy {
                cal.timeInMillis = it.timestampMillis
                "${cal.get(Calendar.YEAR)}-W${cal.get(Calendar.WEEK_OF_YEAR).toString().padStart(2, '0')}"
            }
            .map { (key, list) ->
                val valid = list.mapNotNull { it.effectiveDurationMillis }
                val first = list.minOf { it.timestampMillis }
                cal.timeInMillis = first
                val label = "T${cal.get(Calendar.WEEK_OF_YEAR)}/${(cal.get(Calendar.YEAR) % 100)}"
                TrendBucket(
                    key = key,
                    label = label,
                    solveCount = list.size,
                    bestMillis = valid.minOrNull(),
                    meanMillis = if (valid.isNotEmpty()) valid.sum() / valid.size else null,
                    sortKey = startOfDayMillis(first),
                )
            }
            .sortedBy { it.sortKey }
    }

    fun buildMonthlyTrends(solves: List<SolveRecord>): List<TrendBucket> {
        val keyFmt = SimpleDateFormat("yyyy-MM", Locale.US)
        val labelFmt = SimpleDateFormat("MM/yy", Locale.getDefault())
        return solves
            .groupBy { keyFmt.format(Date(it.timestampMillis)) }
            .map { (key, list) ->
                val valid = list.mapNotNull { it.effectiveDurationMillis }
                val first = list.minOf { it.timestampMillis }
                TrendBucket(
                    key = key,
                    label = labelFmt.format(Date(first)),
                    solveCount = list.size,
                    bestMillis = valid.minOrNull(),
                    meanMillis = if (valid.isNotEmpty()) valid.sum() / valid.size else null,
                    sortKey = first,
                )
            }
            .sortedBy { it.sortKey }
    }
}
