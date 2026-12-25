package com.example.camera

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.StatFs
import android.os.SystemClock
import android.provider.MediaStore
import android.util.LruCache
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Recording
import androidx.camera.video.VideoRecordEvent
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.data.VideoQualityOption
import com.example.data.VideoSaveReason
import com.example.domain.TimeFormatter
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID

data class SavedVideoInfo(
    val absolutePath: String,
    val title: String,
    val sizeBytes: Long,
    val durationMillis: Long,
    val quality: String,
    val solveStartOffsetMs: Long,
)

private data class ActiveRecordingSession(
    val id: String,
    val tempFile: File,
    val quality: VideoQualityOption,
    val startedAtNanos: Long,
    val finalizeDeferred: CompletableDeferred<FinalizeOutcome>,
    var recording: Recording? = null,
    @Volatile var solveStartNanos: Long? = null,
)

private data class FinalizeOutcome(
    val tempFile: File,
    val errorCode: Int,
    val errorCause: Throwable?,
    val recordedDurationMillis: Long,
    val bytesWritten: Long,
)

/**
 * Manages continuous temporary video recording during 3x3 solves.
 * Starts recording on hold/start so zero opening frames are lost,
 * waits for VideoRecordEvent.Finalize so tail frames & MP4 headers are complete,
 * and saves permanently when the solve breaks PB OR is within +3s of PB.
 */
class VideoRecordingManager(
    context: Context,
    private val cameraManager: CameraManager,
) {
    companion object {
        const val MIN_REQUIRED_BYTES: Long = 100L * 1024L * 1024L // 100 MB
        private const val FINALIZE_TIMEOUT_MS: Long = 12_000L
        private const val TEMP_DIR_NAME = "rubik_temp"
        private const val PB_DIR_NAME = "pb_videos"
    }

    private val appContext = context.applicationContext
    private val tempDir = File(appContext.cacheDir, TEMP_DIR_NAME).apply { mkdirs() }
    private val pbDir = File(appContext.filesDir, PB_DIR_NAME).apply { mkdirs() }

    private val _lowStorageWarning = MutableStateFlow(false)
    val lowStorageWarning: StateFlow<Boolean> = _lowStorageWarning.asStateFlow()

    private var currentSession: ActiveRecordingSession? = null
    private val thumbnailCache = object : LruCache<String, Bitmap>(24) {}

    init {
        cleanupOrphanedTempFiles()
    }

    fun getAvailableStorageBytes(): Long {
        return try {
            StatFs(appContext.filesDir.absolutePath).availableBytes
        } catch (_: Exception) {
            0L
        }
    }

    fun isStorageLow(): Boolean {
        val low = getAvailableStorageBytes() < MIN_REQUIRED_BYTES
        _lowStorageWarning.value = low
        return low
    }

    @SuppressLint("MissingPermission")
    fun startTempRecording(
        qualityOption: VideoQualityOption,
        recordAudioEnabled: Boolean,
    ): Boolean {
        val capture = cameraManager.videoCapture ?: return false
        if (!cameraManager.hasCameraPermission()) return false
        if (isStorageLow()) return false

        stopStraySessionImmediately()

        tempDir.mkdirs()
        val sessionId = UUID.randomUUID().toString()
        val tempFile = File(tempDir, "temp_$sessionId.mp4")
        val nowNanos = SystemClock.elapsedRealtimeNanos()
        val deferred = CompletableDeferred<FinalizeOutcome>()
        val session = ActiveRecordingSession(
            id = sessionId,
            tempFile = tempFile,
            quality = qualityOption,
            startedAtNanos = nowNanos,
            finalizeDeferred = deferred,
        )
        currentSession = session

        return try {
            val outputOptions = FileOutputOptions.Builder(tempFile).build()
            var pending = capture.output.prepareRecording(appContext, outputOptions)
            if (recordAudioEnabled && cameraManager.hasAudioPermission()) {
                pending = pending.withAudioEnabled()
            }
            val recording = pending.start(ContextCompat.getMainExecutor(appContext)) { event ->
                when (event) {
                    is VideoRecordEvent.Start -> {
                        if (currentSession?.id == session.id) {
                            cameraManager.markRecordingStarted(session.startedAtNanos)
                        }
                    }
                    is VideoRecordEvent.Finalize -> {
                        val stats = event.recordingStats
                        val outcome = FinalizeOutcome(
                            tempFile = session.tempFile,
                            errorCode = event.error,
                            errorCause = event.cause,
                            recordedDurationMillis = stats.recordedDurationNanos / 1_000_000L,
                            bytesWritten = stats.numBytesRecorded,
                        )
                        if (!session.finalizeDeferred.isCompleted) {
                            session.finalizeDeferred.complete(outcome)
                        }
                        if (currentSession?.id == session.id) {
                            currentSession = null
                            cameraManager.markRecordingFinished()
                        }
                    }
                }
            }
            session.recording = recording
            true
        } catch (_: Exception) {
            tempFile.delete()
            currentSession = null
            false
        }
    }

    fun markSolveStarted(solveStartNanos: Long) {
        currentSession?.solveStartNanos = solveStartNanos
    }

    fun stopStraySessionImmediately() {
        currentSession?.let { old ->
            try {
                old.recording?.stop()
            } catch (_: Exception) {
            }
            runCatching { old.tempFile.delete() }
            currentSession = null
        }
    }

    suspend fun cancelAndDeleteActiveRecording() {
        val session = currentSession ?: return
        withContext(Dispatchers.Main) {
            try {
                session.recording?.stop()
            } catch (_: Exception) {
                if (!session.finalizeDeferred.isCompleted) {
                    session.finalizeDeferred.complete(
                        FinalizeOutcome(session.tempFile, VideoRecordEvent.Finalize.ERROR_UNKNOWN, null, 0L, 0L)
                    )
                }
            }
        }
        withContext(Dispatchers.IO) {
            withTimeoutOrNull(4_000L) {
                session.finalizeDeferred.await()
            }
            runCatching { session.tempFile.delete() }
        }
    }

    suspend fun finalizeActiveRecording(
        saveReason: VideoSaveReason,
        solveNumber: Int,
        solveDurationMillis: Long,
        solveTimestampMillis: Long,
        deltaFromBestMillis: Long? = null,
    ): SavedVideoInfo? {
        val session = currentSession ?: return null
        val shouldKeep = saveReason == VideoSaveReason.PB || saveReason == VideoSaveReason.NEAR_PB
        val offsetMs = session.solveStartNanos?.let { startNanos ->
            ((startNanos - session.startedAtNanos) / 1_000_000L).coerceAtLeast(0L)
        } ?: 0L

        withContext(Dispatchers.Main) {
            try {
                session.recording?.stop()
            } catch (e: Exception) {
                if (!session.finalizeDeferred.isCompleted) {
                    session.finalizeDeferred.complete(
                        FinalizeOutcome(
                            tempFile = session.tempFile,
                            errorCode = VideoRecordEvent.Finalize.ERROR_UNKNOWN,
                            errorCause = e,
                            recordedDurationMillis = 0L,
                            bytesWritten = 0L,
                        )
                    )
                }
            }
        }

        return withContext(Dispatchers.IO) {
            val outcome = withTimeoutOrNull(FINALIZE_TIMEOUT_MS) {
                session.finalizeDeferred.await()
            }
            if (outcome == null) {
                runCatching { session.tempFile.delete() }
                return@withContext null
            }

            val fileValid = outcome.tempFile.exists() && outcome.tempFile.length() > 1024L
            val noFatalError = outcome.errorCode == VideoRecordEvent.Finalize.ERROR_NONE ||
                (outcome.errorCode == VideoRecordEvent.Finalize.ERROR_SOURCE_INACTIVE && fileValid)

            if (!shouldKeep || !fileValid || !noFatalError) {
                runCatching { outcome.tempFile.delete() }
                return@withContext null
            }

            pbDir.mkdirs()
            val formattedTime = TimeFormatter.formatMillis(solveDurationMillis)
                .replace(":", "-")
                .replace(".", "_")
            val prefix = if (saveReason == VideoSaveReason.PB) "PB" else "NEAR_PB"
            val fileName = "${prefix}_3x3_#${solveNumber}_${formattedTime}s_${solveTimestampMillis}.mp4"
            val destFile = File(pbDir, fileName)

            val moved = outcome.tempFile.renameTo(destFile) || run {
                try {
                    FileInputStream(outcome.tempFile).use { input ->
                        FileOutputStream(destFile).use { output -> input.copyTo(output) }
                    }
                    outcome.tempFile.delete()
                    true
                } catch (_: Exception) {
                    false
                }
            }

            if (!moved || !destFile.exists() || destFile.length() <= 0L) {
                runCatching { outcome.tempFile.delete() }
                runCatching { destFile.delete() }
                return@withContext null
            }

            val actualDurationMs = readVideoDurationMillis(destFile.absolutePath)
                .takeIf { it > 0L } ?: outcome.recordedDurationMillis.coerceAtLeast(solveDurationMillis)

            val title = if (saveReason == VideoSaveReason.PB) {
                "PB 3x3 #$solveNumber — ${TimeFormatter.formatMillis(solveDurationMillis)}s"
            } else {
                val deltaText = deltaFromBestMillis?.let { " (${TimeFormatter.formatDelta(it)})" } ?: ""
                "Gần PB 3x3 #$solveNumber — ${TimeFormatter.formatMillis(solveDurationMillis)}s$deltaText"
            }

            SavedVideoInfo(
                absolutePath = destFile.absolutePath,
                title = title,
                sizeBytes = destFile.length(),
                durationMillis = actualDurationMs,
                quality = session.quality.code,
                solveStartOffsetMs = offsetMs,
            )
        }
    }

    private fun readVideoDurationMillis(path: String): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(path)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    suspend fun loadThumbnail(path: String): Bitmap? = withContext(Dispatchers.IO) {
        thumbnailCache.get(path)?.let { return@withContext it }
        if (!File(path).exists()) return@withContext null
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(path)
            val bmp = retriever.getFrameAtTime(200_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.frameAtTime
            if (bmp != null) thumbnailCache.put(path, bmp)
            bmp
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    suspend fun exportVideoToGallery(sourcePath: String, displayTitle: String): Uri? =
        withContext(Dispatchers.IO) {
            val sourceFile = File(sourcePath)
            if (!sourceFile.exists()) return@withContext null

            val safeName = displayTitle
                .replace(Regex("[^a-zA-Z0-9\\-_ ]"), "_")
                .trim()
                .ifBlank { "Rubik_3x3_PB_${System.currentTimeMillis()}" } + ".mp4"

            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, safeName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/RubikTimerPro")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
            }

            val resolver = appContext.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext null

            return@withContext try {
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(sourceFile).use { input -> input.copyTo(out) }
                } ?: throw IllegalStateException("Cannot open stream")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    values.clear()
                    values.put(MediaStore.Video.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                }
                uri
            } catch (_: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                null
            }
        }

    fun createShareIntent(videoPath: String, title: String): Intent? {
        val file = File(videoPath)
        if (!file.exists()) return null
        val uri = FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, "$title — Rubik Timer Pro 3x3")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun deleteVideoFile(videoPath: String?) {
        if (videoPath.isNullOrBlank()) return
        thumbnailCache.remove(videoPath)
        runCatching { File(videoPath).delete() }
    }

    fun cleanupOrphanedTempFiles() {
        val now = System.currentTimeMillis()
        tempDir.listFiles()?.forEach { file ->
            if (file.name.startsWith("temp_") && now - file.lastModified() > 5_000L) {
                runCatching { file.delete() }
            }
        }
    }

    fun clearAllTempCache(): Long {
        var freed = 0L
        tempDir.listFiles()?.forEach { file ->
            if (currentSession?.tempFile?.absolutePath != file.absolutePath) {
                val len = file.length()
                if (runCatching { file.delete() }.getOrDefault(false)) freed += len
            }
        }
        return freed
    }

    fun getPbVideosTotalBytes(): Long = pbDir.listFiles()?.sumOf { it.length() } ?: 0L
    fun getTempCacheTotalBytes(): Long = tempDir.listFiles()?.sumOf { it.length() } ?: 0L
}
