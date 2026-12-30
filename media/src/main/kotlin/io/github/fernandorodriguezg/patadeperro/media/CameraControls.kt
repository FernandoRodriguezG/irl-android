package io.github.fernandorodriguezg.patadeperro.media

/** What can change while the camera runs. Values that the camera does not support are ignored. */
data class CameraControls(
    val zoom: Float = 1f,
    val isTorchOn: Boolean = false,
    /** Null for automatic focus. Otherwise from 0, far away, to 1, as near as the lens can. */
    val focus: Float? = null,
    val isStabilized: Boolean = false,
)

/** Zoom levels for buttons: the widest one if it is wider than the normal lens, and the usual ones in [range]. */
fun zoomPresets(range: ClosedFloatingPointRange<Float>): List<Float> =
    listOfNotNull(range.start.takeIf { it < 1f }) + listOf(1f, 2f, 5f).filter { it in range }
