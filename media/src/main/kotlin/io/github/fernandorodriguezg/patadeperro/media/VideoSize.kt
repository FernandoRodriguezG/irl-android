package io.github.fernandorodriguezg.patadeperro.media

/** Like `android.util.Size`, which does not work in unit tests that run without Android. */
data class VideoSize(val width: Int, val height: Int) {
    fun rotated(): VideoSize = VideoSize(height, width)
}

/** The largest 16:9 size up to [limit]. If there is none, the largest of any shape that fits, or the smallest. */
internal fun chooseCaptureSize(available: List<VideoSize>, limit: VideoSize): VideoSize {
    val fitting = available.filter { it.width <= limit.width && it.height <= limit.height }
    val pixels = compareBy<VideoSize> { it.width * it.height }
    return fitting.filter { it.width * 9 == it.height * 16 }.maxWithOrNull(pixels)
        ?: fitting.maxWithOrNull(pixels)
        ?: available.minWith(pixels)
}

/** Leaves out ranges that are too fast for the capture size, which needs [frameDuration] nanoseconds per frame. */
internal fun possibleFpsRanges(available: List<IntRange>, frameDuration: Long): List<IntRange> {
    // Android reports 0 if it does not know. The tolerance is for durations that are rounded up.
    val possible = available.filter { it.last * frameDuration <= 1_010_000_000L }
    return possible.ifEmpty { available }
}

/**
 * A steady [fps] if possible. Otherwise the range that reaches it and slows down the least in the dark. If
 * none reaches it, the fastest.
 */
internal fun chooseFpsRange(available: List<IntRange>, fps: Int): IntRange =
    available.filter { it.last == fps }.maxByOrNull { it.first }
        ?: available.filter { fps in it }.maxByOrNull { it.first }
        ?: available.maxWith(compareBy({ it.last }, { it.first }))
