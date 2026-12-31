package io.github.fernandorodriguezg.patadeperro.srt

/** A packet with data. Its [bytes] include the header. Times are in microseconds. */
internal class DataPacket(val sequence: Int, val bytes: ByteArray, val createdUs: Long) {
    var resentUs: Long? = null
}

/**
 * Keeps packets until the server has them. Sequence numbers have 31 bits and start again at 0, so they are
 * only compared by their distance.
 */
internal class SendBuffer {
    private val waiting = ArrayDeque<DataPacket>()
    private val inFlight = LinkedHashMap<Int, DataPacket>()
    private val lost = LinkedHashSet<Int>()

    val isEmpty: Boolean
        get() = waiting.isEmpty() && inFlight.isEmpty()

    /** How many packets the server has not confirmed. */
    val size: Int
        get() = waiting.size + inFlight.size

    /** How many packets could be sent now. */
    val pending: Int
        get() = waiting.size + lost.size

    fun add(packet: DataPacket) {
        waiting += packet
    }

    /** Lost packets go first, because the viewer needs them earlier. */
    fun next(nowUs: Long, roundTripUs: Long): DataPacket? {
        while (lost.isNotEmpty()) {
            val packet = inFlight[lost.first()]
            lost.remove(lost.first())
            // The server repeats its reports. The last copy may still be on its way.
            if (packet != null && nowUs - (packet.resentUs ?: Long.MIN_VALUE / 2) >= roundTripUs) {
                packet.resentUs = nowUs
                return packet
            }
        }
        return waiting.removeFirstOrNull()?.also { inFlight[it.sequence] = it }
    }

    /** The server has everything before [sequence]. */
    fun acknowledge(sequence: Int) = removeWhile { isBefore(it.sequence, sequence) }

    /** Reports from [first] to [last]. Returns how many numbers it looked at. */
    fun reportLost(first: Int, last: Int, limit: Int): Int {
        val count = ((last - first) and MAX_SEQUENCE).toLong() + 1
        if (count > limit) {
            return 0
        }
        for (offset in 0 until count.toInt()) {
            val sequence = (first + offset) and MAX_SEQUENCE
            if (sequence in inFlight) {
                lost += sequence
            }
        }
        return count.toInt()
    }

    /** Sends everything again that the server has not confirmed. */
    fun reportAllLost() {
        lost += inFlight.keys
    }

    /** Forgets packets that would arrive too late to be shown. */
    fun dropOlderThan(timeUs: Long) {
        removeWhile { it.createdUs < timeUs }
        while (waiting.isNotEmpty() && waiting.first().createdUs < timeUs) {
            waiting.removeFirst()
        }
    }

    private fun removeWhile(condition: (DataPacket) -> Boolean) {
        val packets = inFlight.values.iterator()
        while (packets.hasNext()) {
            val packet = packets.next()
            if (!condition(packet)) {
                return
            }
            packets.remove()
            lost.remove(packet.sequence)
        }
    }

    private fun isBefore(sequence: Int, other: Int): Boolean = ((sequence - other) and MAX_SEQUENCE) > MAX_SEQUENCE / 2
}
