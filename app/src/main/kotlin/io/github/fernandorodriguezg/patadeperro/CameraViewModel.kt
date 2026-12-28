package io.github.fernandorodriguezg.patadeperro

import android.Manifest
import android.app.Application
import androidx.annotation.RequiresPermission
import androidx.lifecycle.AndroidViewModel
import io.github.fernandorodriguezg.patadeperro.media.Camera
import io.github.fernandorodriguezg.patadeperro.media.CameraException
import io.github.fernandorodriguezg.patadeperro.media.CameraFacing
import io.github.fernandorodriguezg.patadeperro.media.VideoRenderer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

data class CameraState(
    val facing: CameraFacing = CameraFacing.BACK,
    val zoom: Float = 1f,
    /** Why there is no picture, if the camera failed. */
    val problem: String? = null,
)

/** Owns the camera and the renderer. The streaming service will take over this job. */
class CameraViewModel(application: Application) : AndroidViewModel(application) {
    private val camera = Camera(application)
    val renderer = VideoRenderer()

    private val mutableState = MutableStateFlow(CameraState())
    val state: StateFlow<CameraState> = mutableState.asStateFlow()
    private var zoomRange = 1f..1f

    /** Runs the selected camera until cancelled or until it fails. */
    @RequiresPermission(Manifest.permission.CAMERA)
    suspend fun run() {
        mutableState.update { it.copy(problem = null) }
        try {
            // Like switchMap: a new value cancels the previous camera, and waits until it is closed.
            state.map { it.facing }.distinctUntilChanged().collectLatest { capture(it) }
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
