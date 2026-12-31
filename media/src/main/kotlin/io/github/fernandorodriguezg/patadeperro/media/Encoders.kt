package io.github.fernandorodriguezg.patadeperro.media

import android.Manifest
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTimestamp
import android.media.MediaCodec
import android.media.MediaCodecInfo.CodecCapabilities
import android.media.MediaCodecInfo.CodecProfileLevel
import android.media.MediaCodecInfo.EncoderCapabilities
import android.media.MediaFormat
import android.media.MediaRecorder
import android.os.Bundle
import androidx.annotation.RequiresPermission
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.IOException

/** Data from an encoder. [timeUs] is in microseconds of the clock of `System.nanoTime()`. */
class EncodedData(val bytes: ByteArray, val timeUs: Long, val isConfig: Boolean, val isKeyFrame: Boolean)

/** The device could not record or encode. */
class EncoderException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** [mimeType] is a constant of `MediaFormat`, such as `MIMETYPE_VIDEO_AVC`. */
data class VideoEncoderSettings(val mimeType: String, val size: VideoSize, val fps: Int, val bitrate: Int)

/** Encodes what [renderer] draws until the coroutine is cancelled. [bitrate] is asked all the time. */
suspend fun encodeVideo(
    renderer: VideoRenderer,
    settings: VideoEncoderSettings,
    bitrate: () -> Int = settings::bitrate,
    onData: (EncodedData) -> Unit,
) = encode(settings.mimeType, { it.videoFormat(settings) }) { codec ->
        val surface = codec.createInputSurface()
        try {
            codec.start()
            var currentBitrate = settings.bitrate
            fun followBitrate() {
                val wanted = bitrate()
                if (wanted != currentBitrate) {
                    val parameters = Bundle()
                    parameters.putInt(MediaCodec.PARAMETER_KEY_VIDEO_BITRATE, wanted)
                    codec.setParameters(parameters)
                    currentBitrate = wanted
                }
            }
            followBitrate()
            renderer.setEncoder(surface, settings.size)
            while (true) {
                currentCoroutineContext().ensureActive()
                followBitrate()
                codec.takeOutput(timeoutUs = 10_000, onData)
            }
        } finally {
            renderer.setEncoder(null, settings.size)
            surface.release()
        }
    }

/**
 * Records and encodes the microphone as AAC, 48 kHz mono, until the coroutine is cancelled. While [isMuted]
 * it encodes silence, because servers and players expect sound without gaps.
 */
@RequiresPermission(Manifest.permission.RECORD_AUDIO)
suspend fun encodeMicrophone(bitrate: Int, isMuted: () -> Boolean, onData: (EncodedData) -> Unit) =
    encode(MediaFormat.MIMETYPE_AUDIO_AAC, { audioFormat(bitrate) }) { codec ->
        val bufferSize = AudioRecord.getMinBufferSize(AUDIO_SAMPLE_RATE, CHANNEL, PCM).coerceAtLeast(SAMPLES * 2 * 8)
        // This source is tuned for video: it uses the microphone that points where the camera does.
        val source = MediaRecorder.AudioSource.CAMCORDER
        val record = AudioRecord(source, AUDIO_SAMPLE_RATE, CHANNEL, PCM, bufferSize)
        try {
            if (record.state != AudioRecord.STATE_INITIALIZED) {
                throw EncoderException("The microphone is not available")
            }
            codec.start()
            record.startRecording()
            record.copyTo(codec, isMuted, onData)
        } finally {
            record.release()
        }
    }

const val AUDIO_SAMPLE_RATE = 48_000
private const val CHANNEL = AudioFormat.CHANNEL_IN_MONO
private const val PCM = AudioFormat.ENCODING_PCM_16BIT

/** An AAC frame always holds this many samples. */
private const val SAMPLES = 1024

private suspend fun encode(
    mimeType: String,
    format: (MediaCodec) -> MediaFormat,
    block: suspend (MediaCodec) -> Unit,
) = withContext(Dispatchers.IO) {
    try {
        val codec = MediaCodec.createEncoderByType(mimeType)
        try {
            codec.configure(format(codec), null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            block(codec)
        } finally {
            codec.release()
        }
    } catch (exception: MediaCodec.CodecException) {
        throw EncoderException("The encoder failed: ${exception.diagnosticInfo}", exception)
    } catch (exception: IllegalArgumentException) {
        throw EncoderException("The encoder does not support these settings", exception)
    } catch (exception: IOException) {
        throw EncoderException("This device has no encoder for $mimeType", exception)
    }
}

private fun MediaCodec.videoFormat(settings: VideoEncoderSettings): MediaFormat {
    val format = MediaFormat.createVideoFormat(settings.mimeType, settings.size.width, settings.size.height)
    format.setInteger(MediaFormat.KEY_COLOR_FORMAT, CodecCapabilities.COLOR_FormatSurface)
    format.setInteger(MediaFormat.KEY_BIT_RATE, settings.bitrate)
    format.setInteger(MediaFormat.KEY_FRAME_RATE, settings.fps)
    format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2) // Seconds. Twitch and YouTube ask for this.
    format.setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0) // They add delay, and FlvTag relies on not having them.
    format.setInteger(MediaFormat.KEY_PRIORITY, 0) // Real time.
    val capabilities = codecInfo.getCapabilitiesForType(settings.mimeType)
    // Streaming servers and mobile networks cope better with a constant bitrate.
    if (capabilities.encoderCapabilities?.isBitrateModeSupported(EncoderCapabilities.BITRATE_MODE_CBR) == true) {
        format.setInteger(MediaFormat.KEY_BITRATE_MODE, EncoderCapabilities.BITRATE_MODE_CBR)
    }
    if (settings.mimeType == MediaFormat.MIMETYPE_VIDEO_AVC) {
        // The default is often the Baseline profile, which looks worse at the same bitrate.
        capabilities.profileLevels
            .filter { it.profile == CodecProfileLevel.AVCProfileHigh }
            .maxOfOrNull { it.level }
            ?.let { best ->
                format.setInteger(MediaFormat.KEY_PROFILE, CodecProfileLevel.AVCProfileHigh)
                format.setInteger(MediaFormat.KEY_LEVEL, minOf(best, CodecProfileLevel.AVCLevel42))
            }
    }
    return format
}

private fun audioFormat(bitrate: Int): MediaFormat {
    val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, AUDIO_SAMPLE_RATE, 1)
    format.setInteger(MediaFormat.KEY_AAC_PROFILE, CodecProfileLevel.AACObjectLC)
    format.setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
    format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, SAMPLES * 2)
    return format
}

private suspend fun AudioRecord.copyTo(codec: MediaCodec, isMuted: () -> Boolean, onData: (EncodedData) -> Unit) {
    val clock = AudioClock(AUDIO_SAMPLE_RATE)
    val stamp = AudioTimestamp()
    val samples = ByteArray(SAMPLES * 2)
    while (true) {
        currentCoroutineContext().ensureActive()
        val size = read(samples, 0, samples.size)
        if (size < 0) {
            throw EncoderException("The microphone failed with error $size")
        }
        if (isMuted()) {
            samples.fill(0)
        }
        val hasStamp = getTimestamp(stamp, AudioTimestamp.TIMEBASE_MONOTONIC) == AudioRecord.SUCCESS
        val time = clock.next(
            count = size / 2,
            now = System.nanoTime(),
            stampSamples = stamp.framePosition.takeIf { hasStamp },
            stampTime = stamp.nanoTime.takeIf { hasStamp },
        )
        val index = codec.dequeueInputBuffer(1_000_000)
        if (index < 0) {
            throw EncoderException("The audio encoder does not respond")
        }
        checkNotNull(codec.getInputBuffer(index)).put(samples, 0, size)
        codec.queueInputBuffer(index, 0, size, time / 1000, 0)
        while (codec.takeOutput(timeoutUs = 0, onData)) {
            // Take all that is ready.
        }
    }
}

/** Returns whether there was something to take. */
private fun MediaCodec.takeOutput(timeoutUs: Long, onData: (EncodedData) -> Unit): Boolean {
    val info = MediaCodec.BufferInfo()
    val index = dequeueOutputBuffer(info, timeoutUs)
    if (index < 0) {
        // The other possible answer is that the output format is known now, which we do not need.
        return index != MediaCodec.INFO_TRY_AGAIN_LATER
    }
    val bytes = ByteArray(info.size)
    val buffer = checkNotNull(getOutputBuffer(index))
    buffer.position(info.offset)
    buffer.get(bytes)
    releaseOutputBuffer(index, false)
    if (bytes.isNotEmpty()) {
        val isConfig = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
        val isKeyFrame = info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0
        onData(EncodedData(bytes, info.presentationTimeUs, isConfig, isKeyFrame))
    }
    return true
}
