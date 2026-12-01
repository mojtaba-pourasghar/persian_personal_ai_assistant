package ir.alita.core.audio

import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sqrt

/** Compares FbankExtractor with kaldi-native-fbank output (skipped unless ALITA_FBANK_REF points to the folder). */
class FbankReferenceTest {
    @Test fun matchesKaldiReference() {
        val dir = System.getenv("ALITA_FBANK_REF")
        assumeTrue(dir != null)
        val raw = File(dir, "x.pcm").readBytes()
        val bb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
        val pcm = ShortArray(raw.size / 2) { bb.getShort(it * 2) }
        val ref = File(dir, "ref_fbank.csv").readLines().map { l -> l.split(',').map { it.toFloat() } }
        val mine = FbankExtractor().compute(pcm)
        println("frames mine=${mine.size} ref=${ref.size}")
        val n = minOf(mine.size, ref.size)
        var maxAbs = 0.0; var sumAbs = 0.0; var count = 0
        for (t in 0 until n) for (d in 0 until 80) {
            val e = abs(mine[t][d] - ref[t][d]).toDouble(); maxAbs = maxOf(maxAbs, e); sumAbs += e; count++
        }
        println("FBANK_COMPARE frames=$n meanAbsErr=${sumAbs / count} maxAbsErr=$maxAbs")
        check(mine.size == ref.size) { "frame count differs" }
        check(sumAbs / count < 0.01) { "mean error too large: ${sumAbs / count}" }
    }
}
