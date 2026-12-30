package io.github.fernandorodriguezg.patadeperro

import androidx.annotation.StringRes
import io.github.fernandorodriguezg.patadeperro.data.VideoQuality
import io.github.fernandorodriguezg.patadeperro.protocol.MoblinLink
import io.github.fernandorodriguezg.patadeperro.protocol.MoblinLinkException
import io.github.fernandorodriguezg.patadeperro.streaming.StreamAddress

/** A part of a link that this app cannot use yet. */
enum class IgnoredSetting(@param:StringRes val label: Int) {
    OTHER_STREAMS(R.string.link_other_streams),
    RESOLUTION(R.string.settings_resolution),
    FPS(R.string.settings_fps),
    VIDEO_CODEC(R.string.link_video_codec),
    SRT(R.string.link_srt),
    AUDIO(R.string.link_audio),
    OBS(R.string.link_obs),
    CHAT(R.string.link_chat),
    QUICK_BUTTONS(R.string.link_quick_buttons),
    WEB_BROWSER(R.string.link_web_browser),
    REMOTE_CONTROL(R.string.link_remote_control),
    MOBLIN_CLOUD(R.string.link_moblin_cloud),
}

/** What a `moblin://` link would change, to show it before doing anything. [address] holds the stream key. */
class LinkImport(
    val name: String,
    val address: StreamAddress,
    val quality: VideoQuality,
    val ignored: Set<IgnoredSetting>,
) {
    /** The computer that would receive the video. This is what the user has to recognize. */
    val host: String
        get() = "${address.host}:${address.port}"

    companion object {
        private const val MAX_NAME_LENGTH = 40

        /** Throws [MoblinLinkException] if the link is not valid or has nothing for this app. */
        fun parse(link: String, current: VideoQuality): LinkImport {
            val settings = MoblinLink.parse(link)
            val streams = settings.streams.orEmpty()
            val stream = streams.lastOrNull { it.selected == true }
                ?: streams.firstOrNull()
                ?: throw MoblinLinkException("The link has nothing that this app can use yet")
            val video = stream.video
            val height = VideoQuality.HEIGHTS.find { "${it * 16 / 9}x$it" == video?.resolution }
            val fps = video?.fps?.takeIf { it in VideoQuality.FRAME_RATES }
            val ignored = mapOf(
                IgnoredSetting.OTHER_STREAMS to (streams.size > 1),
                IgnoredSetting.RESOLUTION to (video?.resolution != null && height == null),
                IgnoredSetting.FPS to (video?.fps != null && fps == null),
                IgnoredSetting.VIDEO_CODEC to (video?.codec == MoblinLink.VideoCodec.H265),
                IgnoredSetting.SRT to (stream.srt != null),
                IgnoredSetting.AUDIO to (stream.audio != null),
                IgnoredSetting.OBS to (stream.obs != null),
                IgnoredSetting.CHAT to (stream.twitch != null || stream.kick != null),
                IgnoredSetting.QUICK_BUTTONS to (settings.quickButtons != null),
                IgnoredSetting.WEB_BROWSER to (settings.webBrowser != null),
                IgnoredSetting.REMOTE_CONTROL to (settings.remoteControl != null),
                IgnoredSetting.MOBLIN_CLOUD to (settings.moblinCloud != null),
            ).filterValues { it }.keys
            return LinkImport(
                name = clean(stream.name),
                address = parseAddress(stream.url),
                quality = current.copy(
                    height = height ?: current.height,
                    fps = fps ?: current.fps,
                    bitrate = video?.bitrate ?: current.bitrate,
                ),
                ignored = ignored,
            )
        }

        private fun parseAddress(text: String): StreamAddress {
            val compact = text.filterNot { it.isWhitespace() }
            val address = try {
                StreamAddress.parse(compact)
            } catch (@Suppress("SwallowedException") exception: IllegalArgumentException) {
                val isBonded = compact.startsWith("srtla:", ignoreCase = true)
                val problem = if (isBonded) "needs SRTLA, which is not supported yet" else "has an invalid address"
                throw MoblinLinkException("The link $problem")
            }
            // Other characters can be invisible, change the reading direction, or look like Latin letters.
            if (address.server.any { it !in '!'..'~' }) {
                throw MoblinLinkException("The server address has unusual characters")
            }
            return address
        }

        /** The name is free text. Keep it from filling the screen or imitating the rest of the dialog. */
        private fun clean(name: String): String =
            name.filter { it.isLetterOrDigit() || it in " -_.()" }.trim().take(MAX_NAME_LENGTH)
    }
}
