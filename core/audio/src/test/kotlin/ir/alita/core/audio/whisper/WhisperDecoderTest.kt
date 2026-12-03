package ir.alita.core.audio.whisper

import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class WhisperDecoderTest {
    @Test fun repeatsAreCut() {
        assertEquals(0, WhisperDecoder.repeatLength(listOf(1, 2, 3, 4)))
        assertEquals(2, WhisperDecoder.repeatLength(listOf(9, 5, 6, 5, 6, 5, 6)))
        assertEquals(1, WhisperDecoder.repeatLength(listOf(7, 7, 7)))
    }

    @Test fun configParses() {
        val c = WhisperConfig.parse("""{"sot": 50258, "lang": 50300, "transcribe": 50360, "notimestamps": 50364, "eot": 50257,
            "timestamp_begin": 50365, "suppress": [1, 2,
             7], "begin_suppress": [220, 50257], "layers": 6, "heads": 8, "head_dim": 64, "vocab": 51865}""")
        assertEquals(50300L, c.lang)
        assertEquals(listOf(1, 2, 7), c.suppress.toList())
        assertEquals(64, c.headDim)
    }

    /**
     * End-to-end on an exported model: -PwhisperDir=<dir> with `expected.tsv`
     * (raw 16-bit little-endian PCM file name ⇥ text from the Python reference decoder).
     */
    @Test fun matchesReferenceDecoder() {
        val dir = System.getProperty("whisperDir")?.let(::File)
        assumeTrue(dir != null && File(dir, "expected.tsv").exists())
        WhisperDecoder(dir!!).use { w ->
            for (line in File(dir, "expected.tsv").readLines()) {
                val (pcmFile, expected) = line.split('\t')
                val bb = ByteBuffer.wrap(File(dir, pcmFile).readBytes()).order(ByteOrder.LITTLE_ENDIAN)
                val pcm = ShortArray(bb.remaining() / 2) { bb.short }
                val t0 = System.nanoTime()
                val r = w.transcribe(pcm)
                println("${(System.nanoTime() - t0) / 1_000_000} ms  logp=${r.avgLogProb}  ${r.text}")
                if (expected != "X") assertEquals(expected, r.text)
            }
        }
    }
}
