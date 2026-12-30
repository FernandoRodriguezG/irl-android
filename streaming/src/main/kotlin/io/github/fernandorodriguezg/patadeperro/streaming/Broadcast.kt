package io.github.fernandorodriguezg.patadeperro.streaming

import android.Manifest
import android.media.MediaFormat
import androidx.annotation.RequiresPermission
import io.github.fernandorodriguezg.patadeperro.media.AUDIO_SAMPLE_RATE
import io.github.fernandorodriguezg.patadeperro.media.VideoEncoderSettings
import io.github.fernandorodriguezg.patadeperro.media.VideoRenderer
import io.github.fernandorodriguezg.patadeperro.media.VideoSize
import io.github.fernandorodriguezg.patadeperro.media.encodeMicrophone
import io.github.fernandorodriguezg.patadeperro.media.encodeVideo
import io.github.fernandorodriguezg.patadeperro.rtmp.RtmpClient
import io.github.fernandorodriguezg.patadeperro.rtmp.RtmpMetadata
import io.github.fernandorodriguezg.patadeperro.rtmp.VideoCodec
import io.github.fernandorodriguezg.patadeperro.srt.SrtClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Streams what [renderer] draws, with the microphone, until `controls.stop` completes. The shape of the video cannot
 * change while live, because servers do not expect it. If the device is held differently, black bars fill the rest.
 *
 * [onLive] is called when the server accepts the stream. Throws `IOException` for network problems and
 * `EncoderException` for problems of the device.
 */
@RequiresPermission(Manifest.permission.RECORD_AUDIO)
suspend fun broadcast(
    address: StreamAddress,
    settings: StreamSettings,
    renderer: VideoRenderer,
    controls: StreamControls,
    onLive: () -> Unit = {},
) = coroutineScope {
    val size = if (settings.isPortrait) settings.size.rotated() else settings.size
    when (address) {
        is StreamAddress.Rtmp -> {
            val metadata = RtmpMetadata(
                videoCodec = settings.codec,
                width = size.width,
                height = size.height,
                fps = settings.fps.toDouble(),
                videoBitrate = settings.videoBitrate,
                audioBitrate = settings.audioBitrate,
                audioSampleRate = AUDIO_SAMPLE_RATE,
            )
            val packager = StreamPackager(FlvFormat(settings.codec))
            val live = encodeWhenLive(packager, size, settings, renderer, controls)
            RtmpClient().publish(address.url, metadata, packager.output) {
                onLive()
                live.complete(Unit)
            }
        }
        is StreamAddress.Srt -> {
            val packager = StreamPackager(MpegTsFormat(settings.codec))
            val live = encodeWhenLive(packager, size, settings, renderer, controls)
            SrtClient().publish(address.url, packager.output) {
                onLive()
                live.complete(Unit)
            }
        }
    }
    coroutineContext.cancelChildren()
}

/** Prepares both encoders. They start when the returned value completes, and `controls.stop` ends the output. */
@RequiresPermission(Manifest.permission.RECORD_AUDIO)
private fun CoroutineScope.encodeWhenLive(
    packager: StreamPackager<*>,
    size: VideoSize,
    settings: StreamSettings,
    renderer: VideoRenderer,
    controls: StreamControls,
): CompletableDeferred<Unit> {
    val mimeType = when (settings.codec) {
        VideoCodec.H264 -> MediaFormat.MIMETYPE_VIDEO_AVC
        VideoCodec.H265 -> MediaFormat.MIMETYPE_VIDEO_HEVC
    }
    val video = VideoEncoderSettings(mimeType, size, settings.fps, settings.videoBitrate)
    val live = CompletableDeferred<Unit>()
    launch {
        live.await()
        launch { encodeVideo(renderer, video, packager::addVideo) }
        launch { encodeMicrophone(settings.audioBitrate, controls.isMuted, packager::addAudio) }
    }
    launch {
        controls.stop.join()
        packager.close()
    }
    return live
}
