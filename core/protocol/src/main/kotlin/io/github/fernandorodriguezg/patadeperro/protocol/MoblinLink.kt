package io.github.fernandorodriguezg.patadeperro.protocol

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import java.net.URLDecoder

/** The link cannot be used. The message never quotes the link, because it can hold passwords and stream keys. */
class MoblinLinkException(message: String) : Exception(message)

/**
 * Settings from a link `moblin://?<percent-encoded JSON>`, in the format of `MoblinSettingsUrl.swift` of Moblin.
 *
 * Anyone can write such a link. The values are in range, but the user has to confirm them. The members of
 * type [JsonElement] are not read yet. They only tell that the link has such a section.
 */
@Serializable
class MoblinLink internal constructor(
    val streams: List<Stream>? = null,
    val quickButtons: JsonElement? = null,
    val webBrowser: JsonElement? = null,
    val remoteControl: JsonElement? = null,
    val moblinCloud: JsonElement? = null,
) {
    @Suppress("LongParameterList") // They are the members of the JSON object.
    @Serializable
    class Stream internal constructor(
        val name: String,
        /** Holds the stream key. */
        val url: String,
        val selected: Boolean? = null,
        val video: Video? = null,
        val audio: Audio? = null,
        val srt: JsonElement? = null,
        val obs: JsonElement? = null,
        val twitch: JsonElement? = null,
        val kick: JsonElement? = null,
    )

    @Serializable
    class Video internal constructor(
        /** Such as `1920x1080`. */
        val resolution: String? = null,
        val fps: Int? = null,
        /** In bits per second. */
        val bitrate: Int? = null,
        val codec: VideoCodec? = null,
    )

    @Serializable
    enum class VideoCodec {
        @SerialName("H.264/AVC")
        H264,

        @SerialName("H.265/HEVC")
        H265,
    }

    @Serializable
    class Audio internal constructor(val codec: AudioCodec? = null, val bitrate: Int? = null)

    enum class AudioCodec { AAC, OPUS }

    companion object {
        /** Far more than a real link needs. */
        private const val MAX_LENGTH = 64 * 1024
        /** Real links have 5 levels. The JSON library is recursive, so thousands of them would crash the app. */
        private const val MAX_DEPTH = 20
        private const val PREFIX = "moblin://"
        private val RESOLUTION = Regex("\\d{3,4}x\\d{3,4}")
        private val FRAME_RATES = setOf(120, 100, 60, 50, 30, 25, 15)
        private val BITRATES = 50_000..50_000_000
        private val JSON = Json { ignoreUnknownKeys = true }

        /** Throws [MoblinLinkException] if the link is not valid. */
        fun parse(link: String): MoblinLink {
            val json = decodeQuery(link)
            demand(depth(json) <= MAX_DEPTH) { "The link is damaged" }
            val result = try {
                JSON.decodeFromString<MoblinLink>(json)
            } catch (@Suppress("SwallowedException") exception: SerializationException) {
                // Its message quotes the text.
                throw MoblinLinkException("The link is damaged or has unknown values")
            }
            result.streams.orEmpty().mapNotNull { it.video }.forEach(::check)
            return result
        }

        private fun decodeQuery(link: String): String {
            demand(link.length <= MAX_LENGTH) { "The link is too long" }
            val query = link.substringBefore('#').substringAfter('?', missingDelimiterValue = "")
            val hasPath = '/' in link.substringBefore('?').drop(PREFIX.length)
            val isValid = link.startsWith(PREFIX, ignoreCase = true) && !hasPath && query.isNotEmpty()
            demand(isValid) { "This is not a link with settings" }
            return try {
                // This decoder is for web forms, where a plus sign means a space. Here it does not.
                URLDecoder.decode(query.replace("+", "%2B"), "UTF-8")
            } catch (@Suppress("SwallowedException") exception: IllegalArgumentException) {
                throw MoblinLinkException("The link is damaged")
            }
        }

        /** How deep arrays and objects are nested in [json]. Brackets inside of strings do not count. */
        private fun depth(json: String): Int {
            var depth = 0
            var deepest = 0
            var isInString = false
            var isEscaped = false
            for (char in json) {
                when {
                    isEscaped -> isEscaped = false
                    isInString && char == '\\' -> isEscaped = true
                    char == '"' -> isInString = !isInString
                    isInString -> Unit
                    char == '[' || char == '{' -> deepest = maxOf(deepest, ++depth)
                    char == ']' || char == '}' -> depth--
                }
            }
            return deepest
        }

        private inline fun demand(condition: Boolean, message: () -> String) {
            if (!condition) {
                throw MoblinLinkException(message())
            }
        }

        private fun check(video: Video) {
            val problem = when {
                video.resolution?.matches(RESOLUTION) == false -> "resolution"
                video.fps != null && video.fps !in FRAME_RATES -> "frame rate"
                video.bitrate != null && video.bitrate !in BITRATES -> "bitrate"
                else -> return
            }
            throw MoblinLinkException("The link has an invalid $problem")
        }
    }
}
