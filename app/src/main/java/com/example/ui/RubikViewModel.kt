package com.example.ui

import android.app.Application
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.camera.CameraManager
import com.example.camera.CameraUiStatus
import com.example.camera.VideoRecordingManager
import com.example.data.AppSettings
import com.example.data.CUBE_3X3_CODE
import com.example.data.CameraPreviewSize
import com.example.data.PenaltyType
import com.example.data.RubikDatabase
import com.example.data.SettingsDataStore
import com.example.data.SolveRecord
import com.example.data.SolveRepository
import com.example.data.VideoQualityOption
import com.example.data.VideoSaveReason
import com.example.data.VideoStatus
import com.example.data.evaluateVideoSaveReason
import com.example.domain.AchievementBadge
import com.example.domain.BackupManager
import com.example.domain.BadgeEngine
import com.example.domain.Rubik3x3Stats
import com.example.domain.ScrambleGenerator
import com.example.domain.StatsEngine
import com.example.domain.TimeFormatter
import com.example.domain.TimerEngine
import com.example.domain.TimerPhase
import com.example.domain.TimerTransition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PbCelebrationState(
    val solveId: Long,
    val durationMillis: Long,
    val previousBestMillis: Long?,
    val isFirstSolve: Boolean,
    val isNearPb: Boolean = false,
    val videoStatus: VideoStatus,
    val videoPath: String? = null,
    val videoErrorMessage: String? = null,
)

data class StorageStats(
    val availableBytes: Long = 0L,
    val pbVideosBytes: Long = 0L,
    val tempCacheBytes: Long = 0L,
    val isLowStorage: Boolean = false,
)

data class TimerUiState(
    val phase: TimerPhase = TimerPhase.IDLE,
    val displayMillis: Long = 0L,
    val displayPenalty: PenaltyType = PenaltyType.NONE,
    val inspectionRemainingSec: Int = 15,
    val inspectionPenaltyPreview: PenaltyType = PenaltyType.NONE,
    val scramble: String = "",
    val lastSolve: SolveRecord? = null,
    val isSavingVideo: Boolean = false,
)

class RubikViewModel(application: Application) : AndroidViewModel(application) {

    private val database = RubikDatabase.getInstance(application)
    private val repository = SolveRepository(database.solveDao())
    private val settingsStore = SettingsDataStore(application)
    val cameraManager = CameraManager(application)
    val videoManager = VideoRecordingManager(application, cameraManager)

    // Pure monotonic timer engine decoupled completely from Compose
    private val timerEngine = TimerEngine(clockNanos = { SystemClock.elapsedRealtimeNanos() })

    val settings: StateFlow<AppSettings> = settingsStore.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = AppSettings(),
    )

    val allSolves: StateFlow<List<SolveRecord>> = repository.allSolves.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = emptyList(),
    )

    val pbVideos: StateFlow<List<SolveRecord>> = repository.pbVideos.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = emptyList(),
    )

    val stats: StateFlow<Rubik3x3Stats> = allSolves
        .map { StatsEngine.computeStats(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, Rubik3x3Stats())

    val badges: StateFlow<List<AchievementBadge>> = stats
        .map { BadgeEngine.evaluateAll(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, BadgeEngine.evaluateAll(Rubik3x3Stats()))

    val cameraStatus: StateFlow<CameraUiStatus> = cameraManager.cameraStatus
    val lowStorageWarning: StateFlow<Boolean> = videoManager.lowStorageWarning

    private val _timerState = MutableStateFlow(
        TimerUiState(scramble = ScrambleGenerator.generate3x3())
    )
    val timerState: StateFlow<TimerUiState> = _timerState.asStateFlow()

    private val _pbCelebration = MutableStateFlow<PbCelebrationState?>(null)
    val pbCelebration: StateFlow<PbCelebrationState?> = _pbCelebration.asStateFlow()

    private val _storageStats = MutableStateFlow(StorageStats())
    val storageStats: StateFlow<StorageStats> = _storageStats.asStateFlow()

    private val _activeVideoToPlay = MutableStateFlow<SolveRecord?>(null)
    val activeVideoToPlay: StateFlow<SolveRecord?> = _activeVideoToPlay.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    private var holdJob: Job? = null
    private var tickJob: Job? = null
    private var inspectionJob: Job? = null
    private var unlockJob: Job? = null
    private var isRecordingThisAttempt = false

    init {
        viewModelScope.launch {
            pbVideos.collect { refreshStorageStats() }
        }
        viewModelScope.launch {
            // Ensure sequential numbering is synced after Room migration
            repository.recalculatePersonalBestsAndNumbers()
        }
        refreshStorageStats()
    }

    fun generateNewScramble() {
        val current = _timerState.value.scramble
        val next = ScrambleGenerator.generate3x3(previousScramble = current)
        _timerState.update { it.copy(scramble = next) }
    }

    fun onPadPressDown() {
        val currentSettings = settings.value
        when (val transition = timerEngine.onPressDown(currentSettings.inspectionEnabled)) {
            is TimerTransition.BeginHold -> {
                _timerState.update {
                    it.copy(
                        phase = TimerPhase.HOLDING,
                        displayMillis = if (transition.duringInspection) it.displayMillis else 0L,
                        displayPenalty = PenaltyType.NONE,
                    )
                }
                // Start pre-roll temp video recording during hold so opening frames are NEVER missed
                if (
                    currentSettings.autoStartCamera &&
                    currentSettings.autoSavePbVideo &&
                    cameraManager.hasCameraPermission() &&
                    cameraManager.videoCapture != null &&
                    !isRecordingThisAttempt
                ) {
                    if (videoManager.isStorageLow()) {
                        isRecordingThisAttempt = false
                        _messages.tryEmit("Bộ nhớ trống thấp (<100MB). Không thể quay video lượt này.")
                    } else {
                        isRecordingThisAttempt = videoManager.startTempRecording(
                            qualityOption = currentSettings.videoQuality,
                            recordAudioEnabled = currentSettings.recordAudioEnabled,
                        )
                    }
                }
                holdJob?.cancel()
                holdJob = viewModelScope.launch {
                    delay(currentSettings.holdDelayMillis.toLong())
                    val ready = timerEngine.markReady()
                    if (ready is TimerTransition.BecameReady) {
                        _timerState.update { it.copy(phase = TimerPhase.READY) }
                        triggerHaptic(28L)
                    }
                }
            }
            is TimerTransition.StoppedSolve -> {
                handleStoppedSolve(transition)
            }
            else -> Unit
        }
    }

    fun onPadRelease() {
        val currentSettings = settings.value
        when (val transition = timerEngine.onRelease(currentSettings.inspectionEnabled)) {
            is TimerTransition.StartInspection -> {
                _timerState.update {
                    it.copy(
                        phase = TimerPhase.INSPECTION,
                        inspectionRemainingSec = 15,
                        inspectionPenaltyPreview = PenaltyType.NONE,
                    )
                }
                startInspectionTicker()
            }
            is TimerTransition.CancelHold -> {
                holdJob?.cancel()
                holdJob = null
                _timerState.update { it.copy(phase = timerEngine.phase) }
                if (isRecordingThisAttempt && timerEngine.phase == TimerPhase.IDLE) {
                    isRecordingThisAttempt = false
                    viewModelScope.launch {
                        videoManager.cancelAndDeleteActiveRecording()
                        refreshStorageStats()
                    }
                }
            }
            is TimerTransition.StartedSolve -> {
                holdJob?.cancel()
                holdJob = null
                inspectionJob?.cancel()
                inspectionJob = null

                // Ensure recording started even if camera became ready during inspection
                if (
                    !isRecordingThisAttempt &&
                    currentSettings.autoStartCamera &&
                    currentSettings.autoSavePbVideo &&
                    cameraManager.hasCameraPermission() &&
                    cameraManager.videoCapture != null &&
                    !videoManager.isStorageLow()
                ) {
                    isRecordingThisAttempt = videoManager.startTempRecording(
                        qualityOption = currentSettings.videoQuality,
                        recordAudioEnabled = currentSettings.recordAudioEnabled,
                    )
                }
                if (isRecordingThisAttempt) {
                    videoManager.markSolveStarted(transition.startNanos)
                }

                _pbCelebration.value = null
                _timerState.update {
                    it.copy(
                        phase = TimerPhase.RUNNING,
                        displayMillis = 0L,
                        displayPenalty = transition.inspectionPenalty,
                        inspectionPenaltyPreview = PenaltyType.NONE,
                    )
                }
                triggerHaptic(18L)
                if (currentSettings.timerSoundEnabled) playTimerTone(isStart = true)
                startRunningTicker()
            }
            else -> Unit
        }
    }

    fun cancelInspection() {
        inspectionJob?.cancel()
        inspectionJob = null
        holdJob?.cancel()
        holdJob = null
        timerEngine.cancelInspection()
        if (isRecordingThisAttempt) {
            isRecordingThisAttempt = false
            viewModelScope.launch {
                videoManager.cancelAndDeleteActiveRecording()
                refreshStorageStats()
            }
        }
        _timerState.update {
            it.copy(
                phase = TimerPhase.IDLE,
                inspectionRemainingSec = 15,
                inspectionPenaltyPreview = PenaltyType.NONE,
            )
        }
    }

    private fun startInspectionTicker() {
        inspectionJob?.cancel()
        inspectionJob = viewModelScope.launch {
            while (timerEngine.phase == TimerPhase.INSPECTION || timerEngine.phase == TimerPhase.HOLDING) {
                val warn = timerEngine.pollInspectionWarning()
                if (warn != null && settings.value.inspectionSoundEnabled) {
                    playInspectionWarning(warn)
                }
                val elapsed = timerEngine.inspectionElapsedMillis()
                val penaltyPreview = timerEngine.computeInspectionPenalty(elapsed)
                val remainSec = timerEngine.inspectionRemainingSeconds()
                _timerState.update {
                    it.copy(
                        inspectionRemainingSec = remainSec,
                        inspectionPenaltyPreview = penaltyPreview,
                    )
                }
                delay(100L)
            }
        }
    }

    private fun startRunningTicker() {
        tickJob?.cancel()
        tickJob = viewModelScope.launch {
            while (timerEngine.phase == TimerPhase.RUNNING) {
                val elapsedMs = timerEngine.currentSolveElapsedMillis()
                _timerState.update { it.copy(displayMillis = elapsedMs) }
                delay(16L)
            }
        }
    }

    private fun handleStoppedSolve(stopped: TimerTransition.StoppedSolve) {
        val currentSettings = settings.value
        val usedScramble = _timerState.value.scramble
        val hadRecording = isRecordingThisAttempt
        isRecordingThisAttempt = false

        tickJob?.cancel()
        tickJob = null
        inspectionJob?.cancel()
        inspectionJob = null

        triggerHaptic(42L)
        if (currentSettings.timerSoundEnabled) playTimerTone(isStart = false)

        val nextScramble = ScrambleGenerator.generate3x3(previousScramble = usedScramble)

        _timerState.update {
            it.copy(
                phase = TimerPhase.STOPPED_LOCKED,
                displayMillis = stopped.durationMillis,
                displayPenalty = stopped.penalty,
                scramble = nextScramble,
            )
        }

        // Anti-accidental-loss lock
        unlockJob?.cancel()
        unlockJob = viewModelScope.launch {
            delay(TimerEngine.STOP_LOCK_DURATION_MS)
            if (timerEngine.unlockAfterStop() is TimerTransition.Unlocked) {
                _timerState.update { it.copy(phase = TimerPhase.IDLE) }
            }
        }

        val timestamp = System.currentTimeMillis()
        viewModelScope.launch {
            val prevBest = repository.getCurrentBestMillis()
            val effectiveMs = when (stopped.penalty) {
                PenaltyType.NONE -> stopped.durationMillis
                PenaltyType.PLUS_TWO -> stopped.durationMillis + 2_000L
                PenaltyType.DNF -> null
            }
            val saveReason = evaluateVideoSaveReason(effectiveMs, prevBest)
            val isNewPb = saveReason == VideoSaveReason.PB
            val isNearPb = saveReason == VideoSaveReason.NEAR_PB
            val shouldSaveVideo = hadRecording && saveReason != VideoSaveReason.NONE && currentSettings.autoSavePbVideo
            val initialVideoStatus = if (shouldSaveVideo) VideoStatus.PROCESSING else VideoStatus.NONE
            val deltaFromBest = if (effectiveMs != null && prevBest != null) effectiveMs - prevBest else null
            val nextNum = repository.getNextSolveNumber()

            val solve = SolveRecord(
                cubeType = CUBE_3X3_CODE,
                rawDurationMillis = stopped.durationMillis,
                rawDurationNanos = stopped.durationNanos,
                penalty = stopped.penalty.code,
                scramble = usedScramble,
                timestampMillis = timestamp,
                isPersonalBest = isNewPb,
                previousBestMillis = prevBest,
                videoStatus = initialVideoStatus.code,
                solveNumber = nextNum,
            )
            val insertedId = repository.insertSolve(solve)
            val savedSolve = repository.getSolveById(insertedId) ?: solve.copy(id = insertedId)
            _timerState.update { it.copy(lastSolve = savedSolve, isSavingVideo = shouldSaveVideo) }

            if (isNewPb && effectiveMs != null) {
                if (currentSettings.pbSoundEnabled) playPbSound()
                _pbCelebration.value = PbCelebrationState(
                    solveId = insertedId,
                    durationMillis = effectiveMs,
                    previousBestMillis = prevBest,
                    isFirstSolve = prevBest == null,
                    isNearPb = false,
                    videoStatus = initialVideoStatus,
                )
            } else if (isNearPb && shouldSaveVideo && effectiveMs != null) {
                _pbCelebration.value = PbCelebrationState(
                    solveId = insertedId,
                    durationMillis = effectiveMs,
                    previousBestMillis = prevBest,
                    isFirstSolve = false,
                    isNearPb = true,
                    videoStatus = initialVideoStatus,
                )
            }

            if (hadRecording) {
                val videoInfo = videoManager.finalizeActiveRecording(
                    saveReason = if (shouldSaveVideo) saveReason else VideoSaveReason.NONE,
                    solveNumber = savedSolve.solveNumber.takeIf { it > 0 } ?: nextNum,
                    solveDurationMillis = stopped.durationMillis,
                    solveTimestampMillis = timestamp,
                    deltaFromBestMillis = deltaFromBest,
                )
                if (shouldSaveVideo) {
                    if (videoInfo != null) {
                        repository.updateVideoMetadata(
                            solveId = insertedId,
                            videoPath = videoInfo.absolutePath,
                            videoTitle = videoInfo.title,
                            videoSizeBytes = videoInfo.sizeBytes,
                            videoDurationMillis = videoInfo.durationMillis,
                            videoQuality = videoInfo.quality,
                            videoStatus = VideoStatus.SAVED,
                            solveStartOffsetMs = videoInfo.solveStartOffsetMs,
                        )
                        val updatedSolve = repository.getSolveById(insertedId)
                        _timerState.update { it.copy(lastSolve = updatedSolve ?: it.lastSolve, isSavingVideo = false) }
                        _pbCelebration.update { cur ->
                            if (cur?.solveId == insertedId) cur.copy(videoStatus = VideoStatus.SAVED, videoPath = videoInfo.absolutePath)
                            else cur
                        }
                        val label = if (isNewPb) "video kỷ lục" else "video gần kỷ lục (≤+3s)"
                        _messages.tryEmit("Đã tự động lưu $label 3x3 (${TimeFormatter.formatMillis(effectiveMs!!)}s)!")
                    } else {
                        repository.updateVideoMetadata(
                            solveId = insertedId,
                            videoPath = null,
                            videoTitle = null,
                            videoSizeBytes = 0L,
                            videoDurationMillis = 0L,
                            videoQuality = null,
                            videoStatus = VideoStatus.FAILED,
                        )
                        _timerState.update { it.copy(isSavingVideo = false) }
                        _pbCelebration.update { cur ->
                            if (cur?.solveId == insertedId) {
                                cur.copy(
                                    videoStatus = VideoStatus.FAILED,
                                    videoErrorMessage = "Video quá ngắn hoặc lỗi ghi hình (đã lưu thời gian giải).",
                                )
                            } else cur
                        }
                        _messages.tryEmit("Không thể lưu video, nhưng thời gian giải vẫn đã được lưu an toàn.")
                    }
                } else {
                    _timerState.update { it.copy(isSavingVideo = false) }
                }
                refreshStorageStats()
            }
        }
    }

    fun dismissPbCelebration() {
        _pbCelebration.value = null
    }

    fun openVideoPlayer(solve: SolveRecord) {
        if (solve.hasSavedVideo) _activeVideoToPlay.value = solve
    }

    fun closeVideoPlayer() {
        _activeVideoToPlay.value = null
    }

    fun setSolvePenalty(solve: SolveRecord, newPenalty: PenaltyType) {
        viewModelScope.launch {
            val toggled = if (solve.penaltyEnum == newPenalty) PenaltyType.NONE else newPenalty
            repository.updatePenalty(solve.id, toggled)
            if (_timerState.value.lastSolve?.id == solve.id) {
                val updated = repository.getSolveById(solve.id)
                _timerState.update { it.copy(lastSolve = updated, displayPenalty = toggled) }
            }
        }
    }

    fun updateSolveDuration(solve: SolveRecord, newDurationMillis: Long) {
        viewModelScope.launch {
            repository.updateDuration(solve.id, newDurationMillis)
            if (_timerState.value.lastSolve?.id == solve.id) {
                val updated = repository.getSolveById(solve.id)
                _timerState.update {
                    it.copy(lastSolve = updated, displayMillis = newDurationMillis)
                }
            }
            _messages.tryEmit("Đã cập nhật thời gian và tính lại thống kê.")
        }
    }

    fun updateSolveNotes(solve: SolveRecord, notes: String) {
        viewModelScope.launch {
            repository.updateNotes(solve.id, notes)
            _messages.tryEmit("Đã lưu ghi chú.")
        }
    }

    fun deleteSolve(solve: SolveRecord) {
        viewModelScope.launch {
            videoManager.deleteVideoFile(solve.videoPath)
            repository.deleteSolve(solve.id)
            if (_timerState.value.lastSolve?.id == solve.id) {
                _timerState.update { it.copy(lastSolve = null, displayMillis = 0L, displayPenalty = PenaltyType.NONE) }
            }
            if (_activeVideoToPlay.value?.id == solve.id) _activeVideoToPlay.value = null
            refreshStorageStats()
            _messages.tryEmit("Đã xóa lần giải và cập nhật lại thống kê.")
        }
    }

    fun renamePbVideo(solve: SolveRecord, newTitle: String) {
        val clean = newTitle.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            repository.renameVideo(solve.id, clean)
            if (_activeVideoToPlay.value?.id == solve.id) {
                _activeVideoToPlay.update { it?.copy(videoTitle = clean) }
            }
            _messages.tryEmit("Đã đổi tên video thành \"$clean\".")
        }
    }

    fun deletePbVideoOnly(solve: SolveRecord) {
        viewModelScope.launch {
            videoManager.deleteVideoFile(solve.videoPath)
            repository.clearVideoMetadata(solve.id)
            if (_activeVideoToPlay.value?.id == solve.id) _activeVideoToPlay.value = null
            refreshStorageStats()
            _messages.tryEmit("Đã xóa video kỷ lục (giữ nguyên kết quả giải).")
        }
    }

    fun exportVideoToGallery(solve: SolveRecord) {
        val path = solve.videoPath ?: return
        val title = solve.videoTitle ?: "PB_3x3_${TimeFormatter.formatMillis(solve.rawDurationMillis)}s"
        viewModelScope.launch {
            val uri = videoManager.exportVideoToGallery(path, title)
            if (uri != null) {
                repository.updateMediaStoreUri(solve.id, uri.toString())
                _messages.tryEmit("Đã lưu bản sao vào Movies/RubikTimerPro.")
            } else {
                _messages.tryEmit("Không thể xuất video vào Thư viện.")
            }
        }
    }

    // Settings mutations
    fun setAutoStartCamera(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setAutoStartCamera(enabled)
            if (!enabled) {
                cameraManager.unbind { videoManager.stopStraySessionImmediately() }
            }
        }
    }

    fun setCameraVisible(visible: Boolean) {
        viewModelScope.launch { settingsStore.setCameraVisible(visible) }
    }

    fun markCameraPermissionRequested() {
        viewModelScope.launch { settingsStore.markCameraPermissionRequested() }
    }

    fun setAutoSavePbVideo(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setAutoSavePbVideo(enabled) }
    }

    fun setRecordAudioEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setRecordAudioEnabled(enabled) }
    }

    fun setVideoQuality(quality: VideoQualityOption) {
        viewModelScope.launch { settingsStore.setVideoQuality(quality) }
    }

    fun setCameraPreviewSize(size: CameraPreviewSize) {
        viewModelScope.launch { settingsStore.setCameraPreviewSize(size) }
    }

    fun cycleCameraPreviewSize() {
        setCameraPreviewSize(settings.value.cameraPreviewSize.next())
    }

    fun saveCameraPosition(xFraction: Float, yFraction: Float) {
        viewModelScope.launch { settingsStore.setCameraPosition(xFraction, yFraction) }
    }

    fun setInspectionEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setInspectionEnabled(enabled)
            if (!enabled) cancelInspection()
        }
    }

    fun setInspectionSoundEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setInspectionSoundEnabled(enabled) }
    }

    fun setHoldDelayMillis(millis: Int) {
        viewModelScope.launch { settingsStore.setHoldDelayMillis(millis) }
    }

    fun setHapticEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setHapticEnabled(enabled) }
    }

    fun setTimerSoundEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setTimerSoundEnabled(enabled) }
    }

    fun setPbSoundEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setPbSoundEnabled(enabled) }
    }

    fun setDarkMode(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setDarkMode(enabled) }
    }

    fun setKeepScreenOn(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setKeepScreenOn(enabled) }
    }

    fun setShowScrambleOnTimer(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setShowScrambleOnTimer(enabled) }
    }

    fun setDualCameraEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setDualCameraEnabled(enabled) }
    }

    fun toggleDualSwapPrimary() {
        viewModelScope.launch { settingsStore.setDualSwapPrimary(!settings.value.dualSwapPrimary) }
    }

    fun cleanTempCache() {
        viewModelScope.launch(Dispatchers.IO) {
            val freed = videoManager.clearAllTempCache()
            refreshStorageStats()
            _messages.tryEmit("Đã dọn bộ nhớ tạm (${TimeFormatter.formatFileSize(freed)}).")
        }
    }

    fun deleteAllData() {
        viewModelScope.launch {
            val solvesToDelete = allSolves.value
            withContext(Dispatchers.IO) {
                solvesToDelete.forEach { videoManager.deleteVideoFile(it.videoPath) }
            }
            repository.deleteAllSolves()
            _timerState.update { it.copy(lastSolve = null, displayMillis = 0L, displayPenalty = PenaltyType.NONE) }
            refreshStorageStats()
            _messages.tryEmit("Đã xóa toàn bộ dữ liệu 3x3.")
        }
    }

    suspend fun buildBackupJson(): String = withContext(Dispatchers.IO) {
        BackupManager.exportToJson(repository.getAllSnapshot())
    }

    suspend fun buildBackupCsv(): String = withContext(Dispatchers.IO) {
        BackupManager.exportToCsv(repository.getAllSnapshot())
    }

    suspend fun restoreFromBackupJson(jsonText: String): Int {
        val parsed = BackupManager.parseJsonBackup(jsonText)
        return parsed.fold(
            onSuccess = { list ->
                repository.replaceAllFromBackup(list)
                refreshStorageStats()
                _messages.tryEmit("Đã khôi phục ${list.size} lượt giải từ bản sao lưu.")
                list.size
            },
            onFailure = {
                _messages.tryEmit("Tệp sao lưu JSON không hợp lệ.")
                -1
            },
        )
    }

    fun notifyMessage(message: String) {
        _messages.tryEmit(message)
    }

    fun refreshStorageStats() {
        viewModelScope.launch(Dispatchers.IO) {
            val available = videoManager.getAvailableStorageBytes()
            _storageStats.value = StorageStats(
                availableBytes = available,
                pbVideosBytes = videoManager.getPbVideosTotalBytes(),
                tempCacheBytes = videoManager.getTempCacheTotalBytes(),
                isLowStorage = available < VideoRecordingManager.MIN_REQUIRED_BYTES,
            )
        }
    }

    private fun triggerHaptic(durationMs: Long) {
        if (!settings.value.hapticEnabled) return
        try {
            val ctx = getApplication<Application>()
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ctx.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                ctx.getSystemService(Vibrator::class.java)
            }
            if (vibrator?.hasVibrator() == true) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(durationMs)
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun playTimerTone(isStart: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            var tone: ToneGenerator? = null
            try {
                tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 65)
                tone.startTone(if (isStart) ToneGenerator.TONE_PROP_BEEP else ToneGenerator.TONE_PROP_ACK, 90)
                delay(120L)
            } catch (_: Exception) {
            } finally {
                runCatching { tone?.release() }
            }
        }
    }

    private fun playInspectionWarning(secondMark: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            var tone: ToneGenerator? = null
            try {
                tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80)
                if (secondMark == 12) {
                    tone.startTone(ToneGenerator.TONE_PROP_BEEP2, 180)
                    delay(220L)
                } else {
                    tone.startTone(ToneGenerator.TONE_PROP_BEEP, 160)
                    delay(200L)
                }
            } catch (_: Exception) {
            } finally {
                runCatching { tone?.release() }
            }
        }
    }

    private fun playPbSound() {
        viewModelScope.launch(Dispatchers.IO) {
            var tone: ToneGenerator? = null
            try {
                tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80)
                tone.startTone(ToneGenerator.TONE_PROP_ACK, 180)
                delay(220L)
                tone.startTone(ToneGenerator.TONE_PROP_BEEP2, 240)
                delay(260L)
            } catch (_: Exception) {
            } finally {
                runCatching { tone?.release() }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        cameraManager.unbind { videoManager.stopStraySessionImmediately() }
    }
}
