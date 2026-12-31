package io.github.fernandorodriguezg.patadeperro.streaming

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import androidx.annotation.RequiresPermission
import io.github.fernandorodriguezg.patadeperro.media.Camera
import io.github.fernandorodriguezg.patadeperro.media.CameraControls
import io.github.fernandorodriguezg.patadeperro.media.CameraException
import io.github.fernandorodriguezg.patadeperro.media.CameraFacing
import io.github.fernandorodriguezg.patadeperro.media.EncoderException
import io.github.fernandorodriguezg.patadeperro.media.VideoRenderer
import io.github.fernandorodriguezg.patadeperro.media.deviceRotation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import kotlin.time.Duration.Companion.seconds

/**
 * Camera and stream, independent of any screen, so that Android can destroy the activity while live. There
 * is one for the whole app. Use it from the main thread.
 *
 * The camera runs while the app is visible or live. For the second, Android also requires a foreground
 * service, which the app has to start together with the stream.
 */
class StreamEngine(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val cameras = Camera(context)
    val renderer = VideoRenderer()

    private val mutableCamera = MutableStateFlow(CameraState())
    val camera: StateFlow<CameraState> = mutableCamera.asStateFlow()
    private val isVisible = MutableStateFlow(false)
    private val attempt = MutableStateFlow(0)
    private val fps = MutableStateFlow(StreamSettings().fps)

    private val mutableLive = MutableStateFlow(LiveState())
    val live: StateFlow<LiveState> = mutableLive.asStateFlow()
    private val mutableIsMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = mutableIsMuted.asStateFlow()
    private val mutableStats = MutableStateFlow<LiveStats?>(null)

    /** Null while not live, and for protocols that do not know it. */
    val stats: StateFlow<LiveStats?> = mutableStats.asStateFlow()
    private var stream: Job? = null
    private var stop = Job()

    init {
        scope.launch {
            val isNeeded = combine(isVisible, live) { visible, live -> visible || live.status != LiveStatus.OFF }
            // Like switchMap: a new value cancels the previous camera, and waits until it is closed.
            combine(isNeeded, attempt, ::Pair).distinctUntilChanged().collectLatest { (needed, _) ->
                if (needed) {
                    runCamera()
                }
            }
        }
    }

    /** Tell whether the user sees the app. The camera permission must be granted before. */
    @RequiresPermission(Manifest.permission.CAMERA)
    fun setVisible(visible: Boolean) {
        isVisible.value = visible
    }

    /** Whether any camera reaches this frame rate. */
    fun isFpsSupported(fps: Int): Boolean = cameras.isSupported(fps)

    fun retryCamera() = attempt.update { it + 1 }

    /** Zoom, torch and focus start over, because they belong to one camera. */
    fun switchCamera() = mutableCamera.update {
        it.copy(facing = it.facing.other(), controls = CameraControls(isStabilized = it.controls.isStabilized))
    }

    /** Changes the running camera, also while live. */
    fun adjustCamera(change: (CameraControls) -> CameraControls) = mutableCamera.update {
        val controls = change(it.controls)
        it.copy(controls = controls.copy(zoom = controls.zoom.coerceIn(it.zoomRange)))
    }

    /** Works before and during a stream. */
    fun toggleMute() = mutableIsMuted.update { !it }

    /** [address] is a full RTMP or SRT address with the key. Returns whether it starts, with the result in [live]. */
    @RequiresPermission(allOf = [Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO])
    fun startStream(address: String, settings: StreamSettings): Boolean {
        val parsed = if (live.value.status == LiveStatus.OFF) parse(address) else null
        if (parsed != null) {
            launchStream(parsed, settings)
        }
        return parsed != null
    }

    private fun parse(address: String): StreamAddress? =
        try {
            StreamAddress.parse(address)
        } catch (exception: IllegalArgumentException) {
            mutableLive.value = LiveState(problem = exception.message)
            null
        }

    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    private fun launchStream(address: StreamAddress, settings: StreamSettings) {
        fps.value = settings.fps
        mutableLive.value = LiveState(LiveStatus.CONNECTING)
        stop = Job()
        stream = scope.launch {
            var problem: String? = null
            val controls = StreamControls(stop, mutableIsMuted::value) { mutableStats.value = it }
            try {
                keepLive(RECONNECT_DELAY, stop::isCompleted, ::showLost) { onLive ->
                    broadcast(address, settings, renderer, controls) {
                        onLive()
                        showLive()
                    }
                }
            } catch (exception: IOException) {
                problem = exception.message ?: "The connection failed"
            } catch (exception: EncoderException) {
                problem = exception.message
            } finally {
                mutableStats.value = null
                mutableLive.value = LiveState(problem = problem)
            }
        }
    }

    private fun showLive() = mutableLive.update {
        LiveState(LiveStatus.LIVE, liveSince = it.liveSince ?: System.currentTimeMillis())
    }

    private fun showLost(exception: IOException) {
        mutableStats.value = null
        mutableLive.update { it.copy(status = LiveStatus.RECONNECTING, problem = exception.message) }
    }

    fun stopStream() {
        when (live.value.status) {
            LiveStatus.CONNECTING, LiveStatus.RECONNECTING -> stream?.cancel()
            LiveStatus.LIVE -> {
                mutableLive.update { it.copy(status = LiveStatus.STOPPING) }
                stop.complete()
            }
            LiveStatus.OFF, LiveStatus.STOPPING -> Unit
        }
    }

    /**
     * Runs the selected camera until cancelled or until it fails. While live it tries again, because nobody
     * may be looking at the phone. For example, another app can take the camera for a moment.
     */
    private suspend fun runCamera() {
        while (true) {
            mutableCamera.update { it.copy(problem = null) }
            try {
                coroutineScope {
                    launch { deviceRotation(context).collect(renderer::setDeviceRotation) }
                    combine(camera.map { it.facing }, fps, ::Pair).distinctUntilChanged()
                        .collectLatest { (facing, fps) -> capture(facing, fps) }
                }
            } catch (exception: CameraException) {
                mutableCamera.update { it.copy(problem = exception.message) }
            }
            if (live.value.status == LiveStatus.OFF) {
                return
            }
            delay(RETRY_DELAY)
        }
    }

    @SuppressLint("MissingPermission") // Checked by the functions that make the camera needed.
    private suspend fun capture(facing: CameraFacing, fps: Int) {
        val info = cameras.find(facing, fps)
            ?: cameras.find(facing.other(), fps)
            ?: throw CameraException("This device has no camera")
        mutableCamera.update {
            it.copy(zoomRange = info.zoomRange, hasTorch = info.hasTorch, hasManualFocus = info.hasManualFocus)
        }
        renderer.setInputSize(info.size)
        val controls = camera.map { it.controls }.distinctUntilChanged()
        cameras.capture(info, renderer.input, controls)
    }

    private companion object {
        val RETRY_DELAY = 2.seconds
        val RECONNECT_DELAY = 5.seconds // As in Moblin.
    }
}

private fun CameraFacing.other() = if (this == CameraFacing.BACK) CameraFacing.FRONT else CameraFacing.BACK
