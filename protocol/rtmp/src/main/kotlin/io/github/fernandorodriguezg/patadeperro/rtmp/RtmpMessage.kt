package io.github.fernandorodriguezg.patadeperro.rtmp

/**
 * One RTMP message. [timestamp] is in milliseconds and wraps around after about 49 days.
 *
 * Not a data class: arrays compare by identity, which makes a generated `equals` misleading.
 */
class RtmpMessage(
    val type: Int,
    val streamId: UInt,
    val timestamp: UInt,
    val payload: ByteArray,
) {
    companion object {
        const val TYPE_SET_CHUNK_SIZE = 1
        const val TYPE_ABORT = 2
        const val TYPE_ACKNOWLEDGEMENT = 3
        const val TYPE_USER_CONTROL = 4
        const val TYPE_WINDOW_ACKNOWLEDGEMENT_SIZE = 5
        const val TYPE_SET_PEER_BANDWIDTH = 6
        const val TYPE_AUDIO = 8
        const val TYPE_VIDEO = 9
        const val TYPE_DATA_AMF0 = 18
        const val TYPE_COMMAND_AMF0 = 20
    }
}
