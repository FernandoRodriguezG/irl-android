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

/** A steady [fps] if possible. Otherwise the range that reaches it and slows down the least in the dark. */
internal fun chooseFpsRange(available: List<IntRange>, fps: Int): IntRange =
    available.filter { it.last == fps }.maxByOrNull { it.first }
        ?: available.filter { fps in it }.maxByOrNull { it.first }
        ?: available.maxBy { it.last }
