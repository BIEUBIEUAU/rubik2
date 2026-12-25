package com.example

import com.example.data.CUBE_3X3_CODE
import com.example.data.PenaltyType
import com.example.data.SolveRecord
import com.example.data.VideoSaveReason
import com.example.data.evaluateVideoSaveReason
import com.example.domain.BadgeEngine
import com.example.domain.BadgeId
import com.example.domain.ScrambleGenerator
import com.example.domain.StatsEngine
import com.example.domain.TimeFormatter
import com.example.domain.TimerEngine
import com.example.domain.TimerPhase
import com.example.domain.TimerTransition
import com.example.ui.RubikDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class RubikLogicTest {

    @Test
    fun scrambleGenerator_producesValidNonRepeating3x3Scrambles() {
        val rng = Random(123)
        var prev: String? = null
        repeat(30) {
            val s = ScrambleGenerator.generate3x3(previousScramble = prev, random = rng)
            assertTrue("Expected valid 3x3 scramble: $s", ScrambleGenerator.isValid3x3(s))
            assertNotEquals("Scramble should not repeat previous", prev, s)
            prev = s
        }
    }

    @Test
    fun timerEngine_monotonicPrecisionAndHoldReadyFlow() {
        var fakeNanos = 1_000_000_000L
        val engine = TimerEngine(clockNanos = { fakeNanos })

        assertEquals(TimerPhase.IDLE, engine.phase)
        assertTrue(engine.onPressDown(inspectionEnabled = false) is TimerTransition.BeginHold)
        assertEquals(TimerPhase.HOLDING, engine.phase)

        // Release too early cancels hold
        assertTrue(engine.onRelease(inspectionEnabled = false) is TimerTransition.CancelHold)
        assertEquals(TimerPhase.IDLE, engine.phase)

        // Proper hold -> ready -> release -> run -> stop
        engine.onPressDown(inspectionEnabled = false)
        assertTrue(engine.markReady() is TimerTransition.BecameReady)
        assertTrue(engine.onRelease(inspectionEnabled = false) is TimerTransition.StartedSolve)
        assertEquals(TimerPhase.RUNNING, engine.phase)

        fakeNanos += 12_345_000_000L // +12.345s
        val stopped = engine.onPressDown(inspectionEnabled = false) as TimerTransition.StoppedSolve
        assertEquals(12_345L, stopped.durationMillis)
        assertEquals(PenaltyType.NONE, stopped.penalty)
        assertEquals(TimerPhase.STOPPED_LOCKED, engine.phase)

        // Anti-accidental-loss ignores press while locked
        assertTrue(engine.onPressDown(inspectionEnabled = false) is TimerTransition.None)
        assertTrue(engine.unlockAfterStop() is TimerTransition.Unlocked)
        assertEquals(TimerPhase.IDLE, engine.phase)
    }

    @Test
    fun timerEngine_inspection15SecondsPenalties() {
        var fakeNanos = 0L
        val engine = TimerEngine(clockNanos = { fakeNanos })

        // First tap releases to start inspection
        engine.onPressDown(inspectionEnabled = true)
        assertTrue(engine.onRelease(inspectionEnabled = true) is TimerTransition.StartInspection)
        assertEquals(TimerPhase.INSPECTION, engine.phase)

        // 8s warning fires once
        fakeNanos = 8_500_000_000L
        assertEquals(8, engine.pollInspectionWarning())
        assertNull(engine.pollInspectionWarning())

        // 12s warning fires once
        fakeNanos = 12_200_000_000L
        assertEquals(12, engine.pollInspectionWarning())

        // Past 15s -> +2 penalty carried into solve
        fakeNanos = 15_600_000_000L
        engine.onPressDown(inspectionEnabled = true)
        engine.markReady()
        val start = engine.onRelease(inspectionEnabled = true) as TimerTransition.StartedSolve
        assertEquals(PenaltyType.PLUS_TWO, start.inspectionPenalty)

        // Past 17s -> DNF check
        assertEquals(PenaltyType.DNF, engine.computeInspectionPenalty(17_000L))
    }

    @Test
    fun statsEngine_ao5Ao12PenaltiesAndStreak() {
        val solves = listOf(
            solve(1, 10_000L),
            solve(2, 12_000L),
            solve(3, 14_000L),
            solve(4, 16_000L),
            solve(5, 25_000L),
        )
        val ao5 = StatsEngine.computeTrimmedAverage(solves, 5)
        assertEquals(14_000L, ao5?.valueMillis)
        assertFalse(ao5?.isDnf == true)

        val oneDnf = solves.dropLast(1) + solve(6, 9_000L, PenaltyType.DNF)
        assertEquals(14_000L, StatsEngine.computeTrimmedAverage(oneDnf, 5)?.valueMillis)

        val twoDnf = solves.dropLast(2) + solve(7, 9_000L, PenaltyType.DNF) + solve(8, 11_000L, PenaltyType.DNF)
        assertTrue(StatsEngine.computeTrimmedAverage(twoDnf, 5)?.isDnf == true)

        val twelve = (1..12).map { i -> solve(i.toLong(), i * 1_000L) }
        assertEquals(6_500L, StatsEngine.computeTrimmedAverage(twelve, 12)?.valueMillis)

        assertEquals(12_500L, TimeFormatter.parseSecondsToMillis("12.5"))
        assertEquals(62_345L, TimeFormatter.parseSecondsToMillis("1:02.345"))
    }

    @Test
    fun badgeEngine_unlocksBasedOnRealStats() {
        val solves = (1..10).mapIndexed { idx, i ->
            solve(i.toLong(), (30_000L - idx * 1_800L), dayOffset = -(idx % 7))
        }
        val stats = StatsEngine.computeStats(solves, nowMillis = solves.first().timestampMillis)
        val badges = BadgeEngine.evaluateAll(stats).associateBy { it.id }

        assertTrue(badges[BadgeId.FIRST_SOLVE]!!.unlocked)
        assertTrue(badges[BadgeId.SOLVES_10]!!.unlocked)
        assertTrue(badges[BadgeId.SUB_30]!!.unlocked)
        assertTrue(badges[BadgeId.SUB_20]!!.unlocked)
        assertTrue(badges[BadgeId.SUB_15]!!.unlocked)
        assertFalse(badges[BadgeId.SOLVES_100]!!.unlocked)
        assertFalse(badges[BadgeId.SOLVES_500]!!.unlocked)
    }

    @Test
    fun videoSavePolicy_savesPbAndWithinThreeSeconds() {
        // First valid solve -> PB
        assertEquals(VideoSaveReason.PB, evaluateVideoSaveReason(30_000L, null))
        // Strictly beats PB -> PB
        assertEquals(VideoSaveReason.PB, evaluateVideoSaveReason(29_500L, 30_000L))
        // Equal to PB -> NEAR_PB (still saved)
        assertEquals(VideoSaveReason.NEAR_PB, evaluateVideoSaveReason(30_000L, 30_000L))
        // Exactly +3.000s from 30s PB -> NEAR_PB (still saved!)
        assertEquals(VideoSaveReason.NEAR_PB, evaluateVideoSaveReason(33_000L, 30_000L))
        // +3.001s -> NONE (not saved)
        assertEquals(VideoSaveReason.NONE, evaluateVideoSaveReason(33_001L, 30_000L))
        // DNF -> NONE (not saved)
        assertEquals(VideoSaveReason.NONE, evaluateVideoSaveReason(null, 30_000L))

        val nearSolve = solve(99, 33_000L).copy(previousBestMillis = 30_000L, isPersonalBest = false)
        assertTrue(nearSolve.isNearPbVideo)
        assertEquals(3_000L, nearSolve.deltaFromPreviousBestMillis)

        val tooSlowSolve = solve(100, 33_001L).copy(previousBestMillis = 30_000L, isPersonalBest = false)
        assertFalse(tooSlowSolve.isNearPbVideo)
    }

    @Test
    fun rubikDestination_entriesAreAllNonNullAndUnique() {
        val entries = RubikDestination.entries
        assertEquals(5, entries.size)
        assertEquals(5, entries.map { it.route }.toSet().size)
    }

    private fun solve(
        id: Long,
        rawMs: Long,
        penalty: PenaltyType = PenaltyType.NONE,
        dayOffset: Int = 0,
    ) = SolveRecord(
        id = id,
        cubeType = CUBE_3X3_CODE,
        rawDurationMillis = rawMs,
        rawDurationNanos = rawMs * 1_000_000L,
        penalty = penalty.code,
        scramble = "R U R' U' F' U F",
        timestampMillis = 1_735_000_000_000L + dayOffset * 86_400_000L + id * 1000L,
        solveNumber = id.toInt(),
    )
}
