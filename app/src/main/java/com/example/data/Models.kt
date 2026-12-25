package com.example.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

const val CUBE_3X3_CODE = "3x3"
const val NEAR_PB_THRESHOLD_MILLIS = 3_000L

enum class VideoSaveReason {
    NONE,
    PB,
    NEAR_PB,
}

fun evaluateVideoSaveReason(
    effectiveDurationMillis: Long?,
    previousBestMillis: Long?,
    thresholdMillis: Long = NEAR_PB_THRESHOLD_MILLIS,
): VideoSaveReason {
    if (effectiveDurationMillis == null || effectiveDurationMillis <= 0L) return VideoSaveReason.NONE
    if (previousBestMillis == null || effectiveDurationMillis < previousBestMillis) return VideoSaveReason.PB
    if (effectiveDurationMillis <= previousBestMillis + thresholdMillis) return VideoSaveReason.NEAR_PB
    return VideoSaveReason.NONE
}

enum class PenaltyType(val code: String) {
    NONE("NONE"),
    PLUS_TWO("PLUS_TWO"),
    DNF("DNF");

    companion object {
        fun fromCode(code: String): PenaltyType =
            entries.firstOrNull { it.code == code } ?: NONE
    }
}

enum class VideoStatus(val code: String) {
    NONE("NONE"),
    PROCESSING("PROCESSING"),
    SAVED("SAVED"),
    FAILED("FAILED");

    companion object {
        fun fromCode(code: String): VideoStatus =
            entries.firstOrNull { it.code == code } ?: NONE
    }
}

enum class VideoQualityOption(val code: String, val label: String) {
    HD_720P("720p", "720p HD"),
    FHD_1080P("1080p", "1080p Full HD");

    companion object {
        fun fromCode(code: String): VideoQualityOption =
            entries.firstOrNull { it.code == code } ?: HD_720P
    }
}

enum class CameraPreviewSize(val code: String, val label: String, val widthDp: Int, val heightDp: Int) {
    SMALL("small", "Nhỏ", 104, 138),
    MEDIUM("medium", "Vừa", 132, 176),
    LARGE("large", "Lớn", 168, 224);

    fun next(): CameraPreviewSize = when (this) {
        SMALL -> MEDIUM
        MEDIUM -> LARGE
        LARGE -> SMALL
    }

    companion object {
        fun fromCode(code: String): CameraPreviewSize =
            entries.firstOrNull { it.code == code } ?: MEDIUM
    }
}

@Entity(
    tableName = "solves",
    indices = [
        Index(value = ["cubeType", "timestampMillis"]),
        Index(value = ["isPersonalBest"]),
    ],
)
data class SolveRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val cubeType: String = CUBE_3X3_CODE,
    val rawDurationMillis: Long,
    val rawDurationNanos: Long,
    val penalty: String = PenaltyType.NONE.code,
    val scramble: String,
    val timestampMillis: Long,
    val isPersonalBest: Boolean = false,
    val previousBestMillis: Long? = null,
    val videoPath: String? = null,
    val videoTitle: String? = null,
    val videoSizeBytes: Long = 0L,
    val videoDurationMillis: Long = 0L,
    val videoQuality: String? = null,
    val videoStatus: String = VideoStatus.NONE.code,
    val mediaStoreUri: String? = null,
    val solveStartOffsetMs: Long = 0L,
    val notes: String = "",
    val solveNumber: Int = 0,
) {
    val penaltyEnum: PenaltyType get() = PenaltyType.fromCode(penalty)
    val videoStatusEnum: VideoStatus get() = VideoStatus.fromCode(videoStatus)

    val effectiveDurationMillis: Long?
        get() = when (penaltyEnum) {
            PenaltyType.NONE -> rawDurationMillis
            PenaltyType.PLUS_TWO -> rawDurationMillis + 2_000L
            PenaltyType.DNF -> null
        }

    val effectiveDurationNanos: Long?
        get() = when (penaltyEnum) {
            PenaltyType.NONE -> rawDurationNanos
            PenaltyType.PLUS_TWO -> rawDurationNanos + 2_000_000_000L
            PenaltyType.DNF -> null
        }

    val hasSavedVideo: Boolean
        get() = !videoPath.isNullOrBlank() && videoStatusEnum == VideoStatus.SAVED

    val deltaFromPreviousBestMillis: Long?
        get() {
            val eff = effectiveDurationMillis ?: return null
            val prev = previousBestMillis ?: return null
            return eff - prev
        }

    val isNearPbVideo: Boolean
        get() {
            if (isPersonalBest) return false
            val delta = deltaFromPreviousBestMillis ?: return false
            return delta in 0L..NEAR_PB_THRESHOLD_MILLIS
        }
}
