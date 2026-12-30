package io.github.fernandorodriguezg.patadeperro.streaming

import io.github.fernandorodriguezg.patadeperro.media.CameraFacing

data class CameraState(
    val facing: CameraFacing = CameraFacing.BACK,
    val zoom: Float = 1f,
    /** Why there is no picture, if the camera failed. */
    val problem: String? = null,
)
