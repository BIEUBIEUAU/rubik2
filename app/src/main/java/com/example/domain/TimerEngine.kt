package com.example.domain

import com.example.data.PenaltyType

enum class TimerPhase {
    IDLE,
    INSPECTION,
    HOLDING,
    READY,
    RUNNING,
    STOPPED_LOCKED,
}

sealed class TimerTransition {
    data object None : TimerTransition()
    data class BeginHold(val duringInspection: Boolean) : TimerTransition()
    data object CancelHold : TimerTransition()
    data object StartInspection : TimerTransition()
    data class BecameReady(val atNanos: Long) : TimerTransition()
    data class StartedSolve(val startNanos: Long, val inspectionPenalty: PenaltyType) : TimerTransition()
    data class StoppedSolve(
        val durationMillis: Long,
        val durationNanos: Long,
        val penalty: PenaltyType,
    ) : TimerTransition()
    data object Unlocked : TimerTransition()
}

/**
 * Pure monotonic stopwatch + WCA 15s inspection state machine.
 * Decoupled completely from Jetpack Compose and Android UI frameworks.
 * Always computes durations from a monotonic nanosecond clock
 * (SystemClock.elapsedRealtimeNanos() in production).
 */
class TimerEngine(
    private val clockNanos: () -> Long,
) {
    companion object {
        const val INSPECTION_LIMIT_MS = 15_000L
        const val INSPECTION_PLUS_TWO_LIMIT_MS = 17_000L
        const val INSPECTION_WARN_8_SEC_MS = 8_000L
        const val INSPECTION_WARN_12_SEC_MS = 12_000L
        const val STOP_LOCK_DURATION_MS = 550L
    }

    var phase: TimerPhase = TimerPhase.IDLE
        private set

    var inspectionStartNanos: Long = 0L
        private set
    var solveStartNanos: Long = 0L
        private set
    var pendingInspectionPenalty: PenaltyType = PenaltyType.NONE
        private set
    private var warned8s = false
    private var warned12s = false
    private var wasInspectingBeforeHold = false

    fun onPressDown(inspectionEnabled: Boolean): TimerTransition {
        return when (phase) {
            TimerPhase.RUNNING -> stopNow()
            TimerPhase.IDLE -> {
                if (inspectionEnabled) {
                    // Stay in IDLE until release starts inspection OR directly hold?
                    // Standard UX: first tap starts inspection; during inspection hold/release starts solve.
                    TimerTransition.None
                } else {
                    wasInspectingBeforeHold = false
                    pendingInspectionPenalty = PenaltyType.NONE
                    phase = TimerPhase.HOLDING
                    TimerTransition.BeginHold(duringInspection = false)
                }
            }
            TimerPhase.INSPECTION -> {
                val elapsedMs = inspectionElapsedMillis()
                pendingInspectionPenalty = computeInspectionPenalty(elapsedMs)
                wasInspectingBeforeHold = true
                phase = TimerPhase.HOLDING
                TimerTransition.BeginHold(duringInspection = true)
            }
            TimerPhase.HOLDING, TimerPhase.READY, TimerPhase.STOPPED_LOCKED -> TimerTransition.None
        }
    }

    fun onRelease(inspectionEnabled: Boolean): TimerTransition {
        return when (phase) {
            TimerPhase.IDLE -> {
                if (inspectionEnabled) {
                    inspectionStartNanos = clockNanos()
                    warned8s = false
                    warned12s = false
                    pendingInspectionPenalty = PenaltyType.NONE
                    phase = TimerPhase.INSPECTION
                    TimerTransition.StartInspection
                } else {
                    TimerTransition.None
                }
            }
            TimerPhase.HOLDING -> {
                phase = if (wasInspectingBeforeHold && inspectionEnabled) {
                    TimerPhase.INSPECTION
                } else {
                    TimerPhase.IDLE
                }
                TimerTransition.CancelHold
            }
            TimerPhase.READY -> {
                if (wasInspectingBeforeHold) {
                    pendingInspectionPenalty = computeInspectionPenalty(inspectionElapsedMillis())
                }
                val startNanos = clockNanos()
                solveStartNanos = startNanos
                wasInspectingBeforeHold = false
                phase = TimerPhase.RUNNING
                TimerTransition.StartedSolve(startNanos, pendingInspectionPenalty)
            }
            TimerPhase.INSPECTION, TimerPhase.RUNNING, TimerPhase.STOPPED_LOCKED -> TimerTransition.None
        }
    }

    fun markReady(): TimerTransition {
        if (phase != TimerPhase.HOLDING) return TimerTransition.None
        phase = TimerPhase.READY
        return TimerTransition.BecameReady(clockNanos())
    }

    fun stopNow(): TimerTransition {
        if (phase != TimerPhase.RUNNING) return TimerTransition.None
        val stopNanos = clockNanos()
        val durationNanos = (stopNanos - solveStartNanos).coerceAtLeast(1_000_000L)
        val durationMillis = durationNanos / 1_000_000L
        val penalty = pendingInspectionPenalty
        pendingInspectionPenalty = PenaltyType.NONE
        phase = TimerPhase.STOPPED_LOCKED
        return TimerTransition.StoppedSolve(
            durationMillis = durationMillis,
            durationNanos = durationNanos,
            penalty = penalty,
        )
    }

    fun unlockAfterStop(): TimerTransition {
        if (phase != TimerPhase.STOPPED_LOCKED) return TimerTransition.None
        phase = TimerPhase.IDLE
        return TimerTransition.Unlocked
    }

    fun cancelInspection() {
        if (phase == TimerPhase.INSPECTION || (phase == TimerPhase.HOLDING && wasInspectingBeforeHold)) {
            phase = TimerPhase.IDLE
            wasInspectingBeforeHold = false
            pendingInspectionPenalty = PenaltyType.NONE
        }
    }

    fun resetToIdle() {
        phase = TimerPhase.IDLE
        wasInspectingBeforeHold = false
        pendingInspectionPenalty = PenaltyType.NONE
    }

    fun currentSolveElapsedMillis(): Long {
        if (phase != TimerPhase.RUNNING) return 0L
        return ((clockNanos() - solveStartNanos) / 1_000_000L).coerceAtLeast(0L)
    }

    fun inspectionElapsedMillis(): Long {
        if (phase != TimerPhase.INSPECTION && !wasInspectingBeforeHold) return 0L
        return ((clockNanos() - inspectionStartNanos) / 1_000_000L).coerceAtLeast(0L)
    }

    fun inspectionRemainingSeconds(): Int {
        val elapsed = inspectionElapsedMillis()
        val remainMs = INSPECTION_LIMIT_MS - elapsed
        return kotlin.math.ceil(remainMs / 1000.0).toInt()
    }

    fun computeInspectionPenalty(elapsedMillis: Long): PenaltyType = when {
        elapsedMillis >= INSPECTION_PLUS_TWO_LIMIT_MS -> PenaltyType.DNF
        elapsedMillis >= INSPECTION_LIMIT_MS -> PenaltyType.PLUS_TWO
        else -> PenaltyType.NONE
    }

    fun pollInspectionWarning(): Int? {
        if (phase != TimerPhase.INSPECTION && !(phase == TimerPhase.HOLDING && wasInspectingBeforeHold)) {
            return null
        }
        val elapsed = inspectionElapsedMillis()
        if (!warned12s && elapsed >= INSPECTION_WARN_12_SEC_MS) {
            warned12s = true
            return 12
        }
        if (!warned8s && elapsed >= INSPECTION_WARN_8_SEC_MS) {
            warned8s = true
            return 8
        }
        return null
    }
}
