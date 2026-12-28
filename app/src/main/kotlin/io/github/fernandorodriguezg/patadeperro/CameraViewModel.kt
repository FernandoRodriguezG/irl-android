package io.github.fernandorodriguezg.patadeperro

import android.Manifest
import android.app.Application
import androidx.annotation.RequiresPermission
import androidx.compose.foundation.text.input.TextFieldState
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.fernandorodriguezg.patadeperro.media.Camera
import io.github.fernandorodriguezg.patadeperro.media.CameraException
import io.github.fernandorodriguezg.patadeperro.media.CameraFacing
import io.github.fernandorodriguezg.patadeperro.media.EncoderException
import io.github.fernandorodriguezg.patadeperro.media.VideoRenderer
import io.github.fernandorodriguezg.patadeperro.media.deviceRotation
import io.github.fernandorodriguezg.patadeperro.rtmp.RtmpUrl
import io.github.fernandorodriguezg.patadeperro.streaming.StreamSettings
import io.github.fernandorodriguezg.patadeperro.streaming.broadcast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

data class CameraState(
    val facing: CameraFacing = CameraFacing.BACK,
    val zoom: Float = 1f,
    /** Why there is no picture, if the camera failed. */
    val problem: String? = null,
)

enum class LiveStatus { OFF, CONNECTING, LIVE, STOPPING }

/** [problem] says why the last stream failed. */
data class LiveState(val status: LiveStatus = LiveStatus.OFF, val problem: String? = null)

/** Owns the camera and the renderer. The streaming service will take over this job. */
class CameraViewModel(application: Application) : AndroidViewModel(application) {
    private val camera = Camera(application)
    val renderer = VideoRenderer()

    private val mutableState = MutableStateFlow(CameraState())
    val state: StateFlow<CameraState> = mutableState.asStateFlow()
    private var zoomRange = 1f..1f

    /** Where to stream. Kept only in memory until there is encrypted storage. */
    val server = TextFieldState()
    val streamKey = TextFieldState()
    private val mutableLive = MutableStateFlow(LiveState())
    val live: StateFlow<LiveState> = mutableLive.asStateFlow()
    private var stream: Job? = null
    private var stop = Job()

    /** Runs the selected camera until cancelled or until it fails. */
    @RequiresPermission(Manifest.permission.CAMERA)
    suspend fun run() {
        mutableState.update { it.copy(problem = null) }
        try {
            // Like switchMap: a new value cancels the previous camera, and waits until it is closed.
            coroutineScope {
                launch { deviceRotation(getApplication()).collect(renderer::setDeviceRotation) }
                state.map { it.facing }.distinctUntilChanged().collectLatest { capture(it) }
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: CameraException) {
            mutableState.update { it.copy(problem = exception.message) }
        }
    }

    fun switchCamera() = mutableState.update {
        it.copy(facing = it.facing.other(), zoom = 1f)
    }

    /** [change] is relative: 2 doubles the zoom. */
    fun changeZoom(change: Float) = mutableState.update { it.copy(zoom = (it.zoom * change).coerceIn(zoomRange)) }

    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    fun startStream() {
        if (mutableLive.value.status != LiveStatus.OFF) {
            return
        }
        mutableLive.value = LiveState(LiveStatus.CONNECTING)
        stop = Job()
        stream = viewModelScope.launch {
            var problem: String? = null
            try {
                val url = RtmpUrl.parse("${server.text.trim().trimEnd('/')}/${streamKey.text.trim()}")
                broadcast(url, StreamSettings(), renderer, stop) { mutableLive.value = LiveState(LiveStatus.LIVE) }
            } catch (exception: IllegalArgumentException) {
                problem = exception.message
            } catch (exception: IOException) {
                problem = exception.message ?: "The connection failed"
            } catch (exception: EncoderException) {
                problem = exception.message
            } finally {
                mutableLive.value = LiveState(problem = problem)
            }
        }
    }

    fun stopStream() {
        when (mutableLive.value.status) {
            LiveStatus.CONNECTING -> stream?.cancel()
            LiveStatus.LIVE -> {
                mutableLive.value = LiveState(LiveStatus.STOPPING)
                stop.complete()
            }
            LiveStatus.OFF, LiveStatus.STOPPING -> Unit
        }
    }

    override fun onCleared() = renderer.close()

    @RequiresPermission(Manifest.permission.CAMERA)
    private suspend fun capture(facing: CameraFacing) {
        val info = camera.find(facing)
            ?: camera.find(facing.other())
            ?: throw CameraException("This device has no camera")
        zoomRange = info.zoomRange
        renderer.setInputSize(info.size)
        camera.capture(info, renderer.input, state.map { it.zoom }.distinctUntilChanged())
    }
}

private fun CameraFacing.other() = if (this == CameraFacing.BACK) CameraFacing.FRONT else CameraFacing.BACK
