package io.github.fernandorodriguezg.patadeperro.rtmp

enum class VideoCodec { H264, H265 }

/** Encoded audio or video, ready to publish. [timestampMs] counts from the start of the stream. */
class FlvTag private constructor(val type: Int, val timestampMs: UInt, val payload: ByteArray) {
    /**
     * Builds tags as `RtmpStream.swift` in Moblin does, Copyright (c) 2023 Erik Moqvist, MIT License.
     * H.265 uses the "enhanced RTMP" header, because the original format has no code for it.
     */
    companion object {
        private const val KEY_FRAME = 1
        private const val INTER_FRAME = 2
        private const val AVC = 7
        private const val HEVC_FOURCC = 0x68766331u // "hvc1"
        private const val EXTENDED_HEADER = 0x80
        private const val CONFIG = 0
        private const val FRAME = 1

        /** AAC, "44 kHz", 16 bits, stereo. Players take the real values from the AAC configuration. */
        private const val AAC = 0xAF

        /** [config] is the record built by [h264Config] or [h265Config]. */
        fun videoConfig(codec: VideoCodec, timestampMs: UInt, config: ByteArray): FlvTag =
            video(codec, CONFIG, isKeyFrame = true, timestampMs, config)

        /** [annexB] is one encoded frame with start codes, as `MediaCodec` returns it. */
        fun videoFrame(codec: VideoCodec, timestampMs: UInt, isKeyFrame: Boolean, annexB: ByteArray): FlvTag =
            video(codec, FRAME, isKeyFrame, timestampMs, annexBToLengthPrefixed(codec, annexB))

        /** [config] is the AudioSpecificConfig, which `MediaCodec` returns as `csd-0`. */
        fun aacConfig(timestampMs: UInt, config: ByteArray): FlvTag = aac(CONFIG, timestampMs, config)

        /** [frame] is one raw AAC frame, without an ADTS header. */
        fun aacFrame(timestampMs: UInt, frame: ByteArray): FlvTag = aac(FRAME, timestampMs, frame)

        private fun aac(packetType: Int, timestampMs: UInt, data: ByteArray): FlvTag =
            FlvTag(RtmpMessage.TYPE_AUDIO, timestampMs, byteArrayOf(AAC.toByte(), packetType.toByte()) + data)

        private fun video(
            codec: VideoCodec,
            packetType: Int,
            isKeyFrame: Boolean,
            timestampMs: UInt,
            data: ByteArray,
        ): FlvTag {
            val frameType = if (isKeyFrame) KEY_FRAME else INTER_FRAME
            val writer = ByteWriter()
            when (codec) {
                VideoCodec.H264 -> {
                    writer.writeUInt8((frameType shl 4) or AVC)
                    writer.writeUInt8(packetType)
                }
                VideoCodec.H265 -> {
                    writer.writeUInt8(EXTENDED_HEADER or (frameType shl 4) or packetType)
                    writer.writeUInt32(HEVC_FOURCC)
                }
            }
            if (codec == VideoCodec.H264 || packetType == FRAME) {
                writer.writeUInt24(0) // Composition time. Always 0 because we never encode B-frames.
            }
            writer.writeBytes(data)
            return FlvTag(RtmpMessage.TYPE_VIDEO, timestampMs, writer.toByteArray())
        }
    }
}
