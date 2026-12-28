package io.github.fernandorodriguezg.patadeperro.media

import android.content.Context
import android.view.OrientationEventListener
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.abs

/**
 * How the user holds the device, from the motion sensor, in the same degrees as the rotation of the screen.
 * They differ when the user has turned off automatic rotation. Reports nothing while the device lies flat.
 */
fun deviceRotation(context: Context): Flow<Int> =
    callbackFlow {
        var current: Int? = null
        val listener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(orientation: Int) {
                if (orientation != ORIENTATION_UNKNOWN) {
                    current = nextRotation(current, orientation).also { trySend(it) }
                }
            }
        }
        listener.enable()
        awaitClose { listener.disable() }
    }.conflate().distinctUntilChanged()

/**
 * [tilt] is how far the device is turned clockwise, from 0 to 359. Keeps [current] until the device is clearly
 * in another position, so that the picture does not flip back and forth when it is held diagonally.
 */
internal fun nextRotation(current: Int?, tilt: Int): Int {
    // The rotation of the screen counts counterclockwise.
    val exact = (360 - tilt) % 360
    val nearest = (exact + 45) / 90 * 90 % 360
    val distance = abs(exact - nearest).let { minOf(it, 360 - it) }
    return if (current == null || distance <= MAX_DISTANCE) nearest else current
}

private const val MAX_DISTANCE = 30
