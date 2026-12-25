package com.example.domain

enum class BadgeId {
    FIRST_SOLVE,
    SOLVES_10,
    SOLVES_100,
    SOLVES_500,
    SUB_60,
    SUB_30,
    SUB_20,
    SUB_15,
    PB_10_TIMES,
    STREAK_7_DAYS,
}

data class AchievementBadge(
    val id: BadgeId,
    val title: String,
    val description: String,
    val unlocked: Boolean,
    val progressLabel: String,
    val progressFraction: Float,
)

object BadgeEngine {
    fun evaluateAll(stats: Rubik3x3Stats): List<AchievementBadge> {
        val best = stats.bestMillis
        val total = stats.totalSolves
        val pbs = stats.pbBreakCount
        val streak = stats.currentStreakDays

        fun countBadge(id: BadgeId, title: String, desc: String, target: Int) = AchievementBadge(
            id = id,
            title = title,
            description = desc,
            unlocked = total >= target,
            progressLabel = "${total.coerceAtMost(target)}/$target",
            progressFraction = (total.toFloat() / target).coerceIn(0f, 1f),
        )

        fun subTimeBadge(id: BadgeId, title: String, desc: String, targetMs: Long): AchievementBadge {
            val unlocked = best != null && best < targetMs
            val label = when {
                unlocked -> "Đã đạt (${TimeFormatter.formatMillis(best)}s)"
                best != null -> "PB: ${TimeFormatter.formatMillis(best)}s"
                else -> "Chưa giải"
            }
            val progress = when {
                unlocked -> 1f
                best != null -> (targetMs.toFloat() / best.toFloat()).coerceIn(0.05f, 0.99f)
                else -> 0f
            }
            return AchievementBadge(
                id = id,
                title = title,
                description = desc,
                unlocked = unlocked,
                progressLabel = label,
                progressFraction = progress,
            )
        }

        return listOf(
            countBadge(
                BadgeId.FIRST_SOLVE,
                "Lần giải đầu tiên",
                "Hoàn thành lượt giải Rubik 3x3 đầu tiên",
                1,
            ),
            countBadge(
                BadgeId.SOLVES_10,
                "Khởi động",
                "Hoàn thành 10 lượt giải 3x3",
                10,
            ),
            countBadge(
                BadgeId.SOLVES_100,
                "Bền bỉ",
                "Hoàn thành 100 lượt giải 3x3",
                100,
            ),
            countBadge(
                BadgeId.SOLVES_500,
                "Cao thủ tập luyện",
                "Hoàn thành 500 lượt giải 3x3",
                500,
            ),
            subTimeBadge(
                BadgeId.SUB_60,
                "Sub-60",
                "Giải Rubik 3x3 dưới 60 giây",
                60_000L,
            ),
            subTimeBadge(
                BadgeId.SUB_30,
                "Sub-30",
                "Giải Rubik 3x3 dưới 30 giây",
                30_000L,
            ),
            subTimeBadge(
                BadgeId.SUB_20,
                "Sub-20",
                "Giải Rubik 3x3 dưới 20 giây",
                20_000L,
            ),
            subTimeBadge(
                BadgeId.SUB_15,
                "Sub-15",
                "Giải Rubik 3x3 dưới 15 giây",
                15_000L,
            ),
            AchievementBadge(
                id = BadgeId.PB_10_TIMES,
                title = "Phá kỷ lục x10",
                description = "Lập hoặc phá kỷ lục cá nhân 10 lần",
                unlocked = pbs >= 10,
                progressLabel = "${pbs.coerceAtMost(10)}/10",
                progressFraction = (pbs.toFloat() / 10f).coerceIn(0f, 1f),
            ),
            AchievementBadge(
                id = BadgeId.STREAK_7_DAYS,
                title = "Chuỗi 7 ngày",
                description = "Giải Rubik 3x3 liên tục 7 ngày",
                unlocked = streak >= 7,
                progressLabel = "${streak.coerceAtMost(7)}/7 ngày",
                progressFraction = (streak.toFloat() / 7f).coerceIn(0f, 1f),
            ),
        )
    }
}
