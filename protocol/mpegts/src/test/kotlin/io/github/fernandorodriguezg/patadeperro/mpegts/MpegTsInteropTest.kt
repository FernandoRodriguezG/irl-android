package io.github.fernandorodriguezg.patadeperro.mpegts

import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import java.io.File
import kotlin.test.Test

/** Packs real video. Run it with `scripts/test-mpegts-interop.sh`, which then checks the files with FFmpeg. */
@EnabledIfEnvironmentVariable(named = "INTEROP_MEDIA", matches = ".+")
class MpegTsInteropTest {
    private val media = File(System.getenv("INTEROP_MEDIA").orEmpty())

    @Test
    fun `packs H264 and AAC`() = pack(TsVideoCodec.H264, "h264")

    @Test
    fun `packs H265 and AAC`() = pack(TsVideoCodec.H265, "h265")

    private fun pack(codec: TsVideoCodec, name: String) {
        val writer = MpegTsWriter(codec, SAMPLE_RATE, channels = 2)
        val video = splitFrames(codec, media.resolve("video.$name").readBytes()).mapIndexed { index, frame ->
            index * 1_000_000L / FPS to { timeUs: Long -> writer.writeVideo(timeUs, index % KEY_INTERVAL == 0, frame) }
        }
        val audio = splitAdts(media.resolve("audio.aac").readBytes()).mapIndexed { index, frame ->
            index * 1024 * 1_000_000L / SAMPLE_RATE to { timeUs: Long -> writer.writeAudio(timeUs, frame) }
        }
        media.resolve("$name.ts").outputStream().use { file ->
            (video + audio).sortedBy { it.first }.forEach { (timeUs, write) -> file.write(write(timeUs)) }
        }
    }

    /** The files are made with a delimiter before every frame. The writer adds its own. */
    private fun splitFrames(codec: TsVideoCodec, data: ByteArray): List<ByteArray> {
        val starts = (0..data.size - codec.delimiter.size).filter { start ->
            // The last byte of the delimiter depends on the kind of frame.
            (0 until codec.delimiter.size - 1).all { data[start + it] == codec.delimiter[it] }
        }
        return (starts + data.size).zipWithNext { start, end -> data.copyOfRange(start + codec.delimiter.size, end) }
    }

    private fun splitAdts(data: ByteArray): List<ByteArray> =
        buildList {
            var offset = 0
            while (offset < data.size) {
                fun byte(index: Int) = data[offset + index].toInt() and 0xFF
                val size = ((byte(3) and 3) shl 11) or (byte(4) shl 3) or (byte(5) shr 5)
                add(data.copyOfRange(offset + 7, offset + size))
                offset += size
            }
        }

    private companion object {
        const val FPS = 30
        const val KEY_INTERVAL = 30
        const val SAMPLE_RATE = 48_000
    }
}
