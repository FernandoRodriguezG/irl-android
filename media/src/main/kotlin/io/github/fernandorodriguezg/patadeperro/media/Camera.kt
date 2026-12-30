package io.github.fernandorodriguezg.patadeperro.media

import android.Manifest
import android.content.Context
import android.graphics.Rect
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.SessionConfiguration
import android.os.Build
import android.util.Range
import android.util.Size
import android.view.Surface
import androidx.annotation.RequiresPermission
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.seconds

enum class CameraFacing { BACK, FRONT }

/** The camera could not be used, or was taken away, for example by another app. */
class CameraException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** One camera of the device, with the settings that we will use. */
@Suppress("LongParameterList") // Only a list of properties.
class CameraInfo internal constructor(
    val id: String,
    val facing: CameraFacing,
    val size: VideoSize,
    /** 1 is the normal lens. Values below 1 use the wide lens. */
    val zoomRange: ClosedFloatingPointRange<Float>,
    val hasTorch: Boolean,
    /** The nearest distance for manual focus, in 1/meters. 0 if the lens cannot be controlled. */
    internal val nearestFocus: Float,
    internal val stabilizationMode: Int,
    internal val fpsRange: IntRange,
    internal val sensorArea: Rect,
) {
    val hasManualFocus: Boolean
        get() = nearestFocus > 0f
}

/** Captures video with Camera2. */
class Camera(context: Context) {
    private val manager = context.getSystemService(CameraManager::class.java)
    private val executor = Dispatchers.Default.asExecutor()

    /**
     * The main camera for [facing], or null if there is none. Android lists the main one first. It runs at
     * [fps], or at its fastest if it cannot reach that.
     */
    fun find(facing: CameraFacing, fps: Int = 30): CameraInfo? =
        try {
            manager.cameraIdList.firstNotNullOfOrNull { id -> describe(id, fps)?.takeIf { it.facing == facing } }
        } catch (exception: CameraAccessException) {
            throw CameraException("The cameras are not available", exception)
        }

    /** Whether the main camera of any side reaches [fps]. */
    fun isSupported(fps: Int): Boolean =
        try {
            CameraFacing.entries.any { facing -> find(facing, fps)?.let { it.fpsRange.last >= fps } ?: false }
        } catch (@Suppress("SwallowedException") exception: CameraException) {
            false // The preview reports this problem.
        }

    /**
     * Sends frames to [surface] until the coroutine is cancelled. When this returns, the camera is closed
     * and another one can use the same surface. Throws [CameraException] if the camera fails.
     */
    @RequiresPermission(Manifest.permission.CAMERA)
    suspend fun capture(info: CameraInfo, surface: Surface, controls: Flow<CameraControls>) {
        val callbacks = Callbacks()
        try {
            // Not cancellable: an opening camera cannot be closed until Android hands it over.
            val device = withContext(NonCancellable) {
                manager.openCamera(info.id, executor, callbacks.device)
                callbacks.opened.await()
            }
            try {
                val outputs = listOf(OutputConfiguration(surface))
                device.createCaptureSession(
                    SessionConfiguration(SessionConfiguration.SESSION_REGULAR, outputs, executor, callbacks.session),
                )
                val session = callbacks.configured.await()
                coroutineScope {
                    launch { controls.collect { session.start(info, surface, it) } }
                    callbacks.failed.await()
                }
            } finally {
                device.close()
                withContext(NonCancellable) {
                    withTimeoutOrNull(CLOSE_TIMEOUT) { callbacks.closed.await() }
                }
            }
        } catch (exception: CameraAccessException) {
            throw CameraException("The camera is not available", exception)
        }
    }

    private fun describe(id: String, fps: Int): CameraInfo? {
        val characteristics = manager.getCameraCharacteristics(id)
        val facing = when (characteristics[CameraCharacteristics.LENS_FACING]) {
            CameraCharacteristics.LENS_FACING_BACK -> CameraFacing.BACK
            CameraCharacteristics.LENS_FACING_FRONT -> CameraFacing.FRONT
            else -> null
        }
        // Depth sensors and other special cameras have no normal video sizes.
        val outputs = characteristics[CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP]
        val sizes = outputs
            ?.getOutputSizes(SurfaceTexture::class.java)
            ?.map { VideoSize(it.width, it.height) }
        val fpsRanges = characteristics[CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES]
            .orEmpty()
            .map { it.lower..it.upper }
        val sensorArea = characteristics[CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE] ?: Rect()
        if (facing == null || sizes.isNullOrEmpty()) {
            return null
        }
        val size = chooseCaptureSize(sizes, limit = VideoSize(1920, 1080))
        val frameDuration = outputs.getOutputMinFrameDuration(SurfaceTexture::class.java, Size(size.width, size.height))
        return CameraInfo(
            id = id,
            facing = facing,
            size = size,
            zoomRange = characteristics.zoomRange(),
            nearestFocus = characteristics.nearestFocus(),
            stabilizationMode = characteristics.stabilizationMode(),
            hasTorch = characteristics[CameraCharacteristics.FLASH_INFO_AVAILABLE] == true,
            fpsRange = chooseFpsRange(possibleFpsRanges(fpsRanges, frameDuration), fps),
            sensorArea = sensorArea,
        )
    }

    private fun CameraCharacteristics.nearestFocus(): Float {
        val capabilities = this[CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES] ?: intArrayOf()
        val canSetLens = CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR in capabilities
        return this[CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE]?.takeIf { canSetLens } ?: 0f
    }

    /** The newer mode covers all pictures. The older one may leave out a preview, which is what we capture. */
    private fun CameraCharacteristics.stabilizationMode(): Int {
        val modes = this[CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES] ?: intArrayOf()
        return modes.maxOrNull() ?: CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_OFF
    }

    private fun CameraCharacteristics.zoomRange(): ClosedFloatingPointRange<Float> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            this[CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE]?.let { return it.lower..it.upper }
        }
        return 1f..(this[CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM] ?: 1f)
    }

    private fun CameraCaptureSession.start(info: CameraInfo, surface: Surface, controls: CameraControls) {
        val request = device.createCaptureRequest(CameraDevice.TEMPLATE_RECORD)
        request.addTarget(surface)
        request[CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE] = Range(info.fpsRange.first, info.fpsRange.last)
        if (controls.isTorchOn && info.hasTorch) {
            request[CaptureRequest.FLASH_MODE] = CaptureRequest.FLASH_MODE_TORCH
        }
        request[CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE] =
            if (controls.isStabilized) info.stabilizationMode else CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_OFF
        if (controls.focus != null && info.hasManualFocus) {
            request[CaptureRequest.CONTROL_AF_MODE] = CaptureRequest.CONTROL_AF_MODE_OFF
            request[CaptureRequest.LENS_FOCUS_DISTANCE] = controls.focus * info.nearestFocus
        }
        val ratio = controls.zoom.coerceIn(info.zoomRange)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            request[CaptureRequest.CONTROL_ZOOM_RATIO] = ratio
        } else {
            request[CaptureRequest.SCALER_CROP_REGION] = info.sensorArea.zoomed(ratio)
        }
        try {
            setRepeatingRequest(request.build(), null, null)
        } catch (exception: IllegalStateException) {
            throw CameraException("The camera was closed", exception)
        }
    }

    /** Android 10 has no zoom setting. Using a smaller part of the sensor does the same. */
    private fun Rect.zoomed(ratio: Float): Rect {
        val halfWidth = (width() / ratio / 2).roundToInt()
        val halfHeight = (height() / ratio / 2).roundToInt()
        val centerX = width() / 2
        val centerY = height() / 2
        return Rect(centerX - halfWidth, centerY - halfHeight, centerX + halfWidth, centerY + halfHeight)
    }

    /** Turns the callbacks of Camera2 into values that a coroutine can wait for. */
    private class Callbacks {
        val opened = CompletableDeferred<CameraDevice>()
        val configured = CompletableDeferred<CameraCaptureSession>()
        val failed = CompletableDeferred<Nothing>()
        val closed = CompletableDeferred<Unit>()

        val device = object : CameraDevice.StateCallback() {
            override fun onOpened(camera: CameraDevice) {
                opened.complete(camera)
            }

            override fun onDisconnected(camera: CameraDevice) {
                fail(camera, "Another app is using the camera")
            }

            override fun onError(camera: CameraDevice, error: Int) {
                fail(camera, "Camera error $error")
            }

            override fun onClosed(camera: CameraDevice) {
                closed.complete(Unit)
            }
        }

        val session = object : CameraCaptureSession.StateCallback() {
            override fun onConfigured(session: CameraCaptureSession) {
                configured.complete(session)
            }

            override fun onConfigureFailed(session: CameraCaptureSession) {
                configured.completeExceptionally(CameraException("The camera rejected the configuration"))
            }
        }

        private fun fail(camera: CameraDevice, message: String) {
            camera.close()
            val exception = CameraException(message)
            opened.completeExceptionally(exception)
            configured.completeExceptionally(exception)
            failed.completeExceptionally(exception)
        }
    }

    private companion object {
        val CLOSE_TIMEOUT = 3.seconds
    }
}
