package com.example.data

import kotlinx.coroutines.flow.Flow

class SolveRepository(private val solveDao: SolveDao) {
    val allSolves: Flow<List<SolveRecord>> = solveDao.observeAll3x3Solves()
    val pbVideos: Flow<List<SolveRecord>> = solveDao.observePbVideos()

    suspend fun getAllSnapshot(): List<SolveRecord> = solveDao.getAll3x3Snapshot()

    suspend fun getSolveById(id: Long): SolveRecord? = solveDao.getSolveById(id)

    suspend fun getCurrentBestMillis(): Long? {
        val solves = solveDao.getAll3x3Ascending()
        return solves.mapNotNull { it.effectiveDurationMillis }.minOrNull()
    }

    suspend fun getNextSolveNumber(): Int {
        return solveDao.getAll3x3Ascending().size + 1
    }

    suspend fun insertSolve(solve: SolveRecord): Long {
        val id = solveDao.insertSolve(solve.copy(cubeType = CUBE_3X3_CODE))
        recalculatePersonalBestsAndNumbers()
        return id
    }

    suspend fun updateVideoMetadata(
        solveId: Long,
        videoPath: String?,
        videoTitle: String?,
        videoSizeBytes: Long,
        videoDurationMillis: Long,
        videoQuality: String?,
        videoStatus: VideoStatus,
        solveStartOffsetMs: Long = 0L,
    ) {
        solveDao.updateVideoMetadata(
            solveId = solveId,
            videoPath = videoPath,
            videoTitle = videoTitle,
            videoSizeBytes = videoSizeBytes,
            videoDurationMillis = videoDurationMillis,
            videoQuality = videoQuality,
            videoStatus = videoStatus.code,
            solveStartOffsetMs = solveStartOffsetMs,
        )
    }

    suspend fun updateMediaStoreUri(solveId: Long, uriString: String?) {
        solveDao.updateMediaStoreUri(solveId, uriString)
    }

    suspend fun renameVideo(solveId: Long, newTitle: String) {
        solveDao.renameVideo(solveId, newTitle.trim())
    }

    suspend fun clearVideoMetadata(solveId: Long) {
        solveDao.clearVideoMetadata(solveId)
    }

    suspend fun updatePenalty(solveId: Long, penalty: PenaltyType) {
        solveDao.updatePenalty(solveId, penalty.code)
        recalculatePersonalBestsAndNumbers()
    }

    suspend fun updateDuration(solveId: Long, newDurationMillis: Long) {
        val safe = newDurationMillis.coerceAtLeast(1L)
        solveDao.updateDuration(solveId, safe, safe * 1_000_000L)
        recalculatePersonalBestsAndNumbers()
    }

    suspend fun updateNotes(solveId: Long, notes: String) {
        solveDao.updateNotes(solveId, notes.trim())
    }

    suspend fun deleteSolve(solveId: Long) {
        solveDao.deleteSolveById(solveId)
        recalculatePersonalBestsAndNumbers()
    }

    suspend fun deleteAllSolves() {
        solveDao.deleteAllSolves()
    }

    suspend fun replaceAllFromBackup(solves: List<SolveRecord>) {
        solveDao.deleteAllSolves()
        val normalized = solves.map {
            it.copy(
                id = 0, // regenerate cleanly
                cubeType = CUBE_3X3_CODE,
            )
        }
        solveDao.insertAll(normalized)
        recalculatePersonalBestsAndNumbers()
    }

    suspend fun recalculatePersonalBestsAndNumbers() {
        val chronological = solveDao.getAll3x3Ascending()
        var runningBest: Long? = null
        chronological.forEachIndexed { idx, solve ->
            val solveNumber = idx + 1
            val effective = solve.effectiveDurationMillis
            val isPb = effective != null && (runningBest == null || effective < runningBest)
            val prevBestForRow = runningBest
            if (isPb && effective != null) {
                runningBest = effective
            }
            if (
                solve.isPersonalBest != isPb ||
                solve.previousBestMillis != prevBestForRow ||
                solve.solveNumber != solveNumber
            ) {
                solveDao.updateComputedFields(solve.id, isPb, prevBestForRow, solveNumber)
            }
        }
    }
}
