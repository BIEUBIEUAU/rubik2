package com.example.camera

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.CompositionSettings
import androidx.camera.core.ConcurrentCamera
import androidx.camera.core.DynamicRange
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.VideoCapture
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.example.data.VideoQualityOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed class CameraUiStatus {
    data object Disabled : CameraUiStatus()
    data object Binding : CameraUiStatus()
    data class Ready(
        val usingFrontCamera: Boolean,
        val isDualActive: Boolean = false,
        val dualSupported: Boolean = false,
        val dualFallbackReason: String? = null,
        val recordingSupported: Boolean = true,
    ) : CameraUiStatus()

    data class Recording(
        val startedAtNanos: Long,
        val usingFrontCamera: Boolean,
        val isDualActive: Boolean = false,
    ) : CameraUiStatus()

    data class Error(val message: String) : CameraUiStatus()
}

private data class CameraBindConfig(
    val quality: VideoQualityOption,
    val dualEnabled: Boolean,
    val swapPrimary: Boolean,
)

/**
 * Dedicated CameraX lifecycle & dual-camera composition manager.
 *
 * Queries supported video encoder qualities ONCE per camera lens before creating
 * any VideoCapture/Recorder use case to avoid repeated CapabilitiesByQuality errors
 * on devices or emulators without EncoderProfiles. Falls back gracefully to
 * Preview-only when video encoding is unavailable, and to single-camera when
 * concurrent dual cameras are unsupported.
 */
class CameraManager(context: Context) {

    private val appContext = context.applicationContext

    private val _cameraStatus = MutableStateFlow<CameraUiStatus>(CameraUiStatus.Disabled)
    val cameraStatus: StateFlow<CameraUiStatus> = _cameraStatus.asStateFlow()

    private val _dualSupported = MutableStateFlow(false)
    val dualSupported: StateFlow<Boolean> = _dualSupported.asStateFlow()

    private var cameraProvider: ProcessCameraProvider? = null
    private val supportedQualitiesCache = mutableMapOf<Int, List<Quality>>()
    private var lastBindConfig: CameraBindConfig? = null
    private var isBound: Boolean = false
    private var isBindInFlight: Boolean = false
    private var bindGeneration: Int = 0

    var videoCapture: VideoCapture<Recorder>? = null
        private set
    var usingFrontCamera: Boolean = true
        private set
    var isDualActive: Boolean = false
        private set
    var recordingSupported: Boolean = false
        private set
    var boundQuality: VideoQualityOption? = null
        private set
    private var lastDualFallbackReason: String? = null

    fun hasCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED

    fun hasAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun bindCamera(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        qualityOption: VideoQualityOption,
        dualCameraEnabled: Boolean,
        dualSwapPrimary: Boolean,
        onBeforeUnbind: () -> Unit = {},
    ) {
        if (!hasCameraPermission()) {
            _cameraStatus.value = CameraUiStatus.Error("Chưa cấp quyền camera")
            return
        }

        val requestedConfig = CameraBindConfig(qualityOption, dualCameraEnabled, dualSwapPrimary)
        if (
            (isBound || isBindInFlight) &&
            lastBindConfig == requestedConfig &&
            _cameraStatus.value !is CameraUiStatus.Error
        ) {
            return
        }

        isBindInFlight = true
        lastBindConfig = requestedConfig
        val currentGeneration = ++bindGeneration
        _cameraStatus.value = CameraUiStatus.Binding

        val future = ProcessCameraProvider.getInstance(appContext)
        future.addListener({
            if (currentGeneration != bindGeneration) {
                return@addListener
            }
            try {
                val provider = future.get()
                cameraProvider = provider

                val concurrentPair = findFrontBackConcurrentPair(provider)
                _dualSupported.value = concurrentPair != null

                val targetQuality = when (qualityOption) {
                    VideoQualityOption.HD_720P -> Quality.HD
                    VideoQualityOption.FHD_1080P -> Quality.FHD
                }

                onBeforeUnbind()
                provider.unbindAll()

                if (dualCameraEnabled && concurrentPair != null) {
                    val (frontInfo, backInfo) = concurrentPair
                    val boundDual = tryBindConcurrentDual(
                        provider = provider,
                        lifecycleOwner = lifecycleOwner,
                        previewView = previewView,
                        frontInfo = frontInfo,
                        backInfo = backInfo,
                        swapPrimary = dualSwapPrimary,
                        preferredQuality = targetQuality,
                    )
                    if (boundDual) {
                        boundQuality = qualityOption
                        lastDualFallbackReason = null
                        isBound = true
                        isBindInFlight = false
                        _cameraStatus.value = CameraUiStatus.Ready(
                            usingFrontCamera = !dualSwapPrimary,
                            isDualActive = true,
                            dualSupported = true,
                            recordingSupported = recordingSupported,
                        )
                        return@addListener
                    } else {
                        lastDualFallbackReason = "Thiết bị không hỗ trợ quay video kép đồng thời"
                    }
                } else if (dualCameraEnabled) {
                    lastDualFallbackReason = "Thiết bị chưa hỗ trợ camera kép đồng thời"
                } else {
                    lastDualFallbackReason = null
                }

                // Single-camera path (user chose single mode or hardware fallback)
                val preferFront = !dualSwapPrimary
                val selector = pickSingleSelector(provider, preferFront) ?: run {
                    isBound = false
                    isBindInFlight = false
                    _cameraStatus.value = CameraUiStatus.Error("Thiết bị không có camera khả dụng")
                    return@addListener
                }

                val preview = Preview.Builder()
                    .build()
                    .also { it.surfaceProvider = previewView.surfaceProvider }

                val singleInfo = runCatching { provider.getCameraInfo(selector) }.getOrNull()
                val singleLensFacing = if (usingFrontCamera) CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
                val supportedQualities = if (singleInfo != null) {
                    getCachedSupportedQualities(singleLensFacing, singleInfo)
                } else {
                    emptyList()
                }
                val chosenQuality = pickBestQuality(supportedQualities, targetQuality)

                provider.unbindAll()
                val capture = if (chosenQuality != null) {
                    val recorder = Recorder.Builder()
                        .setQualitySelector(
                            QualitySelector.from(
                                chosenQuality,
                                FallbackStrategy.lowerQualityOrHigherThan(chosenQuality),
                            )
                        )
                        .build()
                    VideoCapture.withOutput(recorder)
                } else {
                    null
                }

                if (capture != null) {
                    try {
                        provider.bindToLifecycle(lifecycleOwner, selector, preview, capture)
                        videoCapture = capture
                        recordingSupported = true
                    } catch (_: Exception) {
                        // Fall back cleanly to Preview-only if video encoder binding fails
                        provider.unbindAll()
                        provider.bindToLifecycle(lifecycleOwner, selector, preview)
                        videoCapture = null
                        recordingSupported = false
                    }
                } else {
                    provider.bindToLifecycle(lifecycleOwner, selector, preview)
                    videoCapture = null
                    recordingSupported = false
                }

                isDualActive = false
                boundQuality = qualityOption
                isBound = true
                isBindInFlight = false
                _cameraStatus.value = CameraUiStatus.Ready(
                    usingFrontCamera = usingFrontCamera,
                    isDualActive = false,
                    dualSupported = concurrentPair != null,
                    dualFallbackReason = lastDualFallbackReason,
                    recordingSupported = recordingSupported,
                )
            } catch (e: Exception) {
                videoCapture = null
                isDualActive = false
                recordingSupported = false
                isBound = false
                isBindInFlight = false
                _cameraStatus.value = CameraUiStatus.Error(
                    "Lỗi camera: ${e.localizedMessage ?: "Không thể khởi tạo"}"
                )
            }
        }, ContextCompat.getMainExecutor(appContext))
    }

    private fun getCachedSupportedQualities(lensFacing: Int, cameraInfo: CameraInfo): List<Quality> {
        return supportedQualitiesCache.getOrPut(lensFacing) {
            try {
                Recorder.getVideoCapabilities(cameraInfo)
                    .getSupportedQualities(DynamicRange.SDR)
            } catch (_: Exception) {
                emptyList()
            }
        }
    }

    private fun pickBestQuality(supported: List<Quality>, preferred: Quality): Quality? {
        if (supported.isEmpty()) return null
        if (preferred in supported) return preferred
        val fallbackOrder = listOf(Quality.HD, Quality.SD, Quality.FHD, Quality.LOWEST)
        return fallbackOrder.firstOrNull { it in supported } ?: supported.firstOrNull()
    }

    private fun findFrontBackConcurrentPair(
        provider: ProcessCameraProvider,
    ): Pair<CameraInfo, CameraInfo>? {
        return try {
            for (group in provider.availableConcurrentCameraInfos) {
                val front = group.firstOrNull { it.lensFacing == CameraSelector.LENS_FACING_FRONT }
                val back = group.firstOrNull { it.lensFacing == CameraSelector.LENS_FACING_BACK }
                if (front != null && back != null) {
                    return front to back
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun tryBindConcurrentDual(
        provider: ProcessCameraProvider,
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        frontInfo: CameraInfo,
        backInfo: CameraInfo,
        swapPrimary: Boolean,
        preferredQuality: Quality,
    ): Boolean {
        val frontQualities = getCachedSupportedQualities(CameraSelector.LENS_FACING_FRONT, frontInfo)
        val backQualities = getCachedSupportedQualities(CameraSelector.LENS_FACING_BACK, backInfo)
        val commonQualities = frontQualities.intersect(backQualities.toSet()).toList()
        val chosenQuality = pickBestQuality(commonQualities, preferredQuality)

        val preview = Preview.Builder()
            .build()
            .also { it.surfaceProvider = previewView.surfaceProvider }

        val capture = if (chosenQuality != null) {
            val recorder = Recorder.Builder()
                .setQualitySelector(
                    QualitySelector.from(
                        chosenQuality,
                        FallbackStrategy.lowerQualityOrHigherThan(chosenQuality),
                    )
                )
                .build()
            VideoCapture.withOutput(recorder)
        } else {
            null
        }

        return try {
            val groupBuilder = UseCaseGroup.Builder().addUseCase(preview)
            if (capture != null) groupBuilder.addUseCase(capture)
            val useCaseGroup = groupBuilder.build()

            val primaryComposition = CompositionSettings.Builder()
                .setAlpha(1.0f)
                .setOffset(0.0f, 0.0f)
                .setScale(1.0f, 1.0f)
                .build()

            // Secondary hand/cube PiP in the top-left corner (~1/6 area: 0.50 x 0.34 = 17%)
            // NDC space: X in [-1, 1] (left to right), Y in [-1, 1] (bottom to top)
            // Left: -0.46 - 0.50 = -0.96 (~2%), Right: -0.46 + 0.50 = +0.04 (~52%)
            // Top:  +0.64 + 0.34 = +0.98 (~1%), Bottom: +0.64 - 0.34 = +0.30 (~35% from top)
            val secondaryPipComposition = CompositionSettings.Builder()
                .setAlpha(1.0f)
                .setOffset(-0.46f, 0.64f)
                .setScale(0.50f, 0.34f)
                .build()

            val primarySelector = if (swapPrimary) backInfo.cameraSelector else frontInfo.cameraSelector
            val secondarySelector = if (swapPrimary) frontInfo.cameraSelector else backInfo.cameraSelector

            val primaryConfig = ConcurrentCamera.SingleCameraConfig(
                primarySelector,
                useCaseGroup,
                primaryComposition,
                lifecycleOwner,
            )
            val secondaryConfig = ConcurrentCamera.SingleCameraConfig(
                secondarySelector,
                useCaseGroup,
                secondaryPipComposition,
                lifecycleOwner,
            )

            provider.unbindAll()
            provider.bindToLifecycle(listOf(primaryConfig, secondaryConfig))

            videoCapture = capture
            recordingSupported = capture != null
            usingFrontCamera = !swapPrimary
            isDualActive = true
            true
        } catch (_: Exception) {
            runCatching { provider.unbindAll() }
            false
        }
    }

    private fun pickSingleSelector(
        provider: ProcessCameraProvider,
        preferFront: Boolean,
    ): CameraSelector? {
        val first = if (preferFront) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        val second = if (preferFront) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
        return when {
            provider.hasCamera(first) -> {
                usingFrontCamera = preferFront
                first
            }
            provider.hasCamera(second) -> {
                usingFrontCamera = !preferFront
                second
            }
            else -> null
        }
    }

    fun markRecordingStarted(startedAtNanos: Long) {
        _cameraStatus.value = CameraUiStatus.Recording(
            startedAtNanos = startedAtNanos,
            usingFrontCamera = usingFrontCamera,
            isDualActive = isDualActive,
        )
    }

    fun markRecordingFinished() {
        if (isBound) {
            _cameraStatus.value = CameraUiStatus.Ready(
                usingFrontCamera = usingFrontCamera,
                isDualActive = isDualActive,
                dualSupported = _dualSupported.value,
                dualFallbackReason = lastDualFallbackReason,
                recordingSupported = recordingSupported,
            )
        } else {
            _cameraStatus.value = CameraUiStatus.Disabled
        }
    }

    fun unbind(onBeforeUnbind: () -> Unit = {}) {
        bindGeneration++
        isBindInFlight = false
        isBound = false
        lastBindConfig = null
        try {
            onBeforeUnbind()
            cameraProvider?.unbindAll()
        } catch (_: Exception) {
            // Safe cleanup
        } finally {
            videoCapture = null
            isDualActive = false
            recordingSupported = false
            boundQuality = null
            _cameraStatus.value = CameraUiStatus.Disabled
        }
    }
}
