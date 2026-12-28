package io.github.fernandorodriguezg.patadeperro.media

import kotlin.math.abs
import kotlin.math.min

/**
 * Whether the matrix of a `SurfaceTexture` turns the picture by 90 or 270 degrees. Camera sensors are
 * mounted sideways in phones, and Android puts the correction in this matrix.
 */
internal fun isSideways(textureMatrix: FloatArray): Boolean = abs(textureMatrix[0]) < abs(textureMatrix[1])

/** The size of the picture as the user sees it, after the screen has turned by [displayRotation] degrees. */
internal fun uprightSize(input: VideoSize, displayRotation: Int): VideoSize =
    if (displayRotation % 180 == 0) input else input.rotated()

/**
 * Where to draw the four corners of the picture so that it is upright, whole and centered in the output.
 *
 * [input] is the size of the picture after the texture matrix, which makes it upright for the natural
 * orientation of the device. [displayRotation] is how far the screen has turned from there, in degrees.
 * Returns x and y in OpenGL coordinates (-1 to 1) for bottom left, bottom right, top left and top right.
 */
internal fun quadPositions(input: VideoSize, displayRotation: Int, output: VideoSize): FloatArray {
    require(displayRotation in setOf(0, 90, 180, 270)) { "Invalid rotation $displayRotation" }
    val upright = uprightSize(input, displayRotation)
    val scale = min(output.width.toFloat() / upright.width, output.height.toFloat() / upright.height)
    val halfWidth = upright.width * scale / output.width
    val halfHeight = upright.height * scale / output.height
    return CORNERS.flatMap { (x, y) ->
        // Turning the device moves the picture the other way, so this turns it back, counterclockwise.
        val (rotatedX, rotatedY) = when (displayRotation) {
            90 -> -y to x
            180 -> -x to -y
            270 -> y to -x
            else -> x to y
        }
        listOf(rotatedX * halfWidth, rotatedY * halfHeight)
    }.toFloatArray()
}

private val CORNERS = listOf(-1f to -1f, 1f to -1f, -1f to 1f, 1f to 1f)
