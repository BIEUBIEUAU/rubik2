package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SolveDao {
    @Query("SELECT * FROM solves WHERE cubeType = '3x3' ORDER BY timestampMillis DESC, id DESC")
    fun observeAll3x3Solves(): Flow<List<SolveRecord>>

    @Query("SELECT * FROM solves WHERE cubeType = '3x3' AND videoPath IS NOT NULL AND videoStatus = 'SAVED' ORDER BY timestampMillis DESC, id DESC")
    fun observePbVideos(): Flow<List<SolveRecord>>

    @Query("SELECT * FROM solves WHERE cubeType = '3x3' ORDER BY timestampMillis ASC, id ASC")
    suspend fun getAll3x3Ascending(): List<SolveRecord>

    @Query("SELECT * FROM solves WHERE cubeType = '3x3' ORDER BY timestampMillis DESC, id DESC")
    suspend fun getAll3x3Snapshot(): List<SolveRecord>

    @Query("SELECT * FROM solves WHERE id = :id LIMIT 1")
    suspend fun getSolveById(id: Long): SolveRecord?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSolve(solve: SolveRecord): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(solves: List<SolveRecord>)

    @Update
    suspend fun updateSolve(solve: SolveRecord)

    @Query("DELETE FROM solves WHERE id = :id")
    suspend fun deleteSolveById(id: Long)

    @Query("DELETE FROM solves")
    suspend fun deleteAllSolves()

    @Query(
        """
        UPDATE solves
        SET videoPath = :videoPath,
            videoTitle = :videoTitle,
            videoSizeBytes = :videoSizeBytes,
            videoDurationMillis = :videoDurationMillis,
            videoQuality = :videoQuality,
            videoStatus = :videoStatus,
            solveStartOffsetMs = :solveStartOffsetMs
        WHERE id = :solveId
        """
    )
    suspend fun updateVideoMetadata(
        solveId: Long,
        videoPath: String?,
        videoTitle: String?,
        videoSizeBytes: Long,
        videoDurationMillis: Long,
        videoQuality: String?,
        videoStatus: String,
        solveStartOffsetMs: Long,
    )

    @Query("UPDATE solves SET videoTitle = :newTitle WHERE id = :solveId")
    suspend fun renameVideo(solveId: Long, newTitle: String)

    @Query("UPDATE solves SET mediaStoreUri = :uriString WHERE id = :solveId")
    suspend fun updateMediaStoreUri(solveId: Long, uriString: String?)

    @Query(
        """
        UPDATE solves
        SET videoPath = NULL,
            videoTitle = NULL,
            videoSizeBytes = 0,
            videoDurationMillis = 0,
            videoQuality = NULL,
            videoStatus = 'NONE',
            mediaStoreUri = NULL
        WHERE id = :solveId
        """
    )
    suspend fun clearVideoMetadata(solveId: Long)

    @Query("UPDATE solves SET isPersonalBest = :isPb, previousBestMillis = :prevBest, solveNumber = :solveNumber WHERE id = :solveId")
    suspend fun updateComputedFields(solveId: Long, isPb: Boolean, prevBest: Long?, solveNumber: Int)

    @Query("UPDATE solves SET penalty = :penalty WHERE id = :solveId")
    suspend fun updatePenalty(solveId: Long, penalty: String)

    @Query("UPDATE solves SET rawDurationMillis = :durationMillis, rawDurationNanos = :durationNanos WHERE id = :solveId")
    suspend fun updateDuration(solveId: Long, durationMillis: Long, durationNanos: Long)

    @Query("UPDATE solves SET notes = :notes WHERE id = :solveId")
    suspend fun updateNotes(solveId: Long, notes: String)
}
