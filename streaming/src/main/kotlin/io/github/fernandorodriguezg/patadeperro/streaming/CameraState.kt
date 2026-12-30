package io.github.fernandorodriguezg.patadeperro.streaming

import io.github.fernandorodriguezg.patadeperro.media.CameraControls
import io.github.fernandorodriguezg.patadeperro.media.CameraFacing

data class CameraState(
    val facing: CameraFacing = CameraFacing.BACK,
    val controls: CameraControls = CameraControls(),
    val zoomRange: ClosedFloatingPointRange<Float> = 1f..1f,
    val hasTorch: Boolean = false,
    val hasManualFocus: Boolean = false,
    /** Why there is no picture, if the camera failed. */
    val problem: String? = null,
)
