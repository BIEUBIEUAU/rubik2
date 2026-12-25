package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.rubikDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "rubik_timer_pro_settings"
)

data class AppSettings(
    val autoStartCamera: Boolean = true,
    val cameraVisible: Boolean = true,
    val cameraPermissionRequestedOnce: Boolean = false,
    val autoSavePbVideo: Boolean = true,
    val recordAudioEnabled: Boolean = true,
    val videoQuality: VideoQualityOption = VideoQualityOption.HD_720P,
    val cameraPreviewSize: CameraPreviewSize = CameraPreviewSize.MEDIUM,
    val cameraOffsetXFraction: Float = 0.72f,
    val cameraOffsetYFraction: Float = 0.04f,
    val inspectionEnabled: Boolean = false,
    val inspectionSoundEnabled: Boolean = true,
    val holdDelayMillis: Int = 300,
    val hapticEnabled: Boolean = true,
    val timerSoundEnabled: Boolean = true,
    val pbSoundEnabled: Boolean = true,
    val darkMode: Boolean = true,
    val keepScreenOn: Boolean = true,
    val showScrambleOnTimer: Boolean = false,
    val dualCameraEnabled: Boolean = true,
    val dualSwapPrimary: Boolean = false,
)

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val AUTO_START_CAMERA = booleanPreferencesKey("auto_start_camera")
        val CAMERA_VISIBLE = booleanPreferencesKey("camera_visible")
        val CAMERA_PERMISSION_REQUESTED = booleanPreferencesKey("camera_permission_requested")
        val AUTO_SAVE_PB_VIDEO = booleanPreferencesKey("auto_save_pb_video")
        val RECORD_AUDIO_ENABLED = booleanPreferencesKey("record_audio_enabled")
        val VIDEO_QUALITY = stringPreferencesKey("video_quality")
        val CAMERA_PREVIEW_SIZE = stringPreferencesKey("camera_preview_size")
        val CAMERA_OFFSET_X = floatPreferencesKey("camera_offset_x")
        val CAMERA_OFFSET_Y = floatPreferencesKey("camera_offset_y")
        val INSPECTION_ENABLED = booleanPreferencesKey("inspection_enabled")
        val INSPECTION_SOUND_ENABLED = booleanPreferencesKey("inspection_sound_enabled")
        val HOLD_DELAY_MS = intPreferencesKey("hold_delay_ms")
        val HAPTIC_ENABLED = booleanPreferencesKey("haptic_enabled")
        val TIMER_SOUND_ENABLED = booleanPreferencesKey("timer_sound_enabled")
        val PB_SOUND_ENABLED = booleanPreferencesKey("pb_sound_enabled")
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val SHOW_SCRAMBLE_ON_TIMER = booleanPreferencesKey("show_scramble_on_timer")
        val DUAL_CAMERA_ENABLED = booleanPreferencesKey("dual_camera_enabled")
        val DUAL_SWAP_PRIMARY = booleanPreferencesKey("dual_swap_primary")
    }

    val settingsFlow: Flow<AppSettings> = context.rubikDataStore.data.map { prefs ->
        AppSettings(
            autoStartCamera = prefs[Keys.AUTO_START_CAMERA] ?: true,
            cameraVisible = prefs[Keys.CAMERA_VISIBLE] ?: true,
            cameraPermissionRequestedOnce = prefs[Keys.CAMERA_PERMISSION_REQUESTED] ?: false,
            autoSavePbVideo = prefs[Keys.AUTO_SAVE_PB_VIDEO] ?: true,
            recordAudioEnabled = prefs[Keys.RECORD_AUDIO_ENABLED] ?: true,
            videoQuality = VideoQualityOption.fromCode(prefs[Keys.VIDEO_QUALITY] ?: VideoQualityOption.HD_720P.code),
            cameraPreviewSize = CameraPreviewSize.fromCode(prefs[Keys.CAMERA_PREVIEW_SIZE] ?: CameraPreviewSize.MEDIUM.code),
            cameraOffsetXFraction = (prefs[Keys.CAMERA_OFFSET_X] ?: 0.72f).coerceIn(0f, 1f),
            cameraOffsetYFraction = (prefs[Keys.CAMERA_OFFSET_Y] ?: 0.04f).coerceIn(0f, 1f),
            inspectionEnabled = prefs[Keys.INSPECTION_ENABLED] ?: false,
            inspectionSoundEnabled = prefs[Keys.INSPECTION_SOUND_ENABLED] ?: true,
            holdDelayMillis = (prefs[Keys.HOLD_DELAY_MS] ?: 300).let {
                if (it in listOf(300, 500, 1000)) it else 300
            },
            hapticEnabled = prefs[Keys.HAPTIC_ENABLED] ?: true,
            timerSoundEnabled = prefs[Keys.TIMER_SOUND_ENABLED] ?: true,
            pbSoundEnabled = prefs[Keys.PB_SOUND_ENABLED] ?: true,
            darkMode = prefs[Keys.DARK_MODE] ?: true,
            keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: true,
            showScrambleOnTimer = prefs[Keys.SHOW_SCRAMBLE_ON_TIMER] ?: false,
            dualCameraEnabled = prefs[Keys.DUAL_CAMERA_ENABLED] ?: true,
            dualSwapPrimary = prefs[Keys.DUAL_SWAP_PRIMARY] ?: false,
        )
    }

    suspend fun setAutoStartCamera(enabled: Boolean) {
        context.rubikDataStore.edit {
            it[Keys.AUTO_START_CAMERA] = enabled
            if (enabled) it[Keys.CAMERA_VISIBLE] = true
        }
    }

    suspend fun setCameraVisible(visible: Boolean) {
        context.rubikDataStore.edit { it[Keys.CAMERA_VISIBLE] = visible }
    }

    suspend fun markCameraPermissionRequested() {
        context.rubikDataStore.edit { it[Keys.CAMERA_PERMISSION_REQUESTED] = true }
    }

    suspend fun setAutoSavePbVideo(enabled: Boolean) {
        context.rubikDataStore.edit { it[Keys.AUTO_SAVE_PB_VIDEO] = enabled }
    }

    suspend fun setRecordAudioEnabled(enabled: Boolean) {
        context.rubikDataStore.edit { it[Keys.RECORD_AUDIO_ENABLED] = enabled }
    }

    suspend fun setVideoQuality(quality: VideoQualityOption) {
        context.rubikDataStore.edit { it[Keys.VIDEO_QUALITY] = quality.code }
    }

    suspend fun setCameraPreviewSize(size: CameraPreviewSize) {
        context.rubikDataStore.edit { it[Keys.CAMERA_PREVIEW_SIZE] = size.code }
    }

    suspend fun setCameraPosition(xFraction: Float, yFraction: Float) {
        context.rubikDataStore.edit {
            it[Keys.CAMERA_OFFSET_X] = xFraction.coerceIn(0f, 1f)
            it[Keys.CAMERA_OFFSET_Y] = yFraction.coerceIn(0f, 1f)
        }
    }

    suspend fun setInspectionEnabled(enabled: Boolean) {
        context.rubikDataStore.edit { it[Keys.INSPECTION_ENABLED] = enabled }
    }

    suspend fun setInspectionSoundEnabled(enabled: Boolean) {
        context.rubikDataStore.edit { it[Keys.INSPECTION_SOUND_ENABLED] = enabled }
    }

    suspend fun setHoldDelayMillis(millis: Int) {
        context.rubikDataStore.edit { it[Keys.HOLD_DELAY_MS] = millis }
    }

    suspend fun setHapticEnabled(enabled: Boolean) {
        context.rubikDataStore.edit { it[Keys.HAPTIC_ENABLED] = enabled }
    }

    suspend fun setTimerSoundEnabled(enabled: Boolean) {
        context.rubikDataStore.edit { it[Keys.TIMER_SOUND_ENABLED] = enabled }
    }

    suspend fun setPbSoundEnabled(enabled: Boolean) {
        context.rubikDataStore.edit { it[Keys.PB_SOUND_ENABLED] = enabled }
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.rubikDataStore.edit { it[Keys.DARK_MODE] = enabled }
    }

    suspend fun setKeepScreenOn(enabled: Boolean) {
        context.rubikDataStore.edit { it[Keys.KEEP_SCREEN_ON] = enabled }
    }

    suspend fun setShowScrambleOnTimer(enabled: Boolean) {
        context.rubikDataStore.edit { it[Keys.SHOW_SCRAMBLE_ON_TIMER] = enabled }
    }

    suspend fun setDualCameraEnabled(enabled: Boolean) {
        context.rubikDataStore.edit { it[Keys.DUAL_CAMERA_ENABLED] = enabled }
    }

    suspend fun setDualSwapPrimary(swapped: Boolean) {
        context.rubikDataStore.edit { it[Keys.DUAL_SWAP_PRIMARY] = swapped }
    }
}
