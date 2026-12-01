package ir.alita.core.audio

import kotlin.math.min
import kotlin.math.sqrt

/** Dynamic Time Warping on feature sequences with cosine distance. */
object Dtw {
    fun cosineDistance(a: FloatArray, b: FloatArray): Double {
        var dot = 0.0; var na = 0.0; var nb = 0.0
        for (i in a.indices) {
            dot += a[i] * b[i]; na += a[i] * a[i]; nb += b[i] * b[i]
        }
        if (na == 0.0 || nb == 0.0) return 1.0
        return 1.0 - dot / (sqrt(na) * sqrt(nb))
    }

    /**
     * Distance between [template] and the best-matching *prefix* of [query] (open end),
     * normalized by the warping path length. Sakoe–Chiba band limits pathological warps.
     * Open-end matching lets «سلام آلیتا، تلگرام رو باز کن» match without waiting for a pause.
     */
    fun openEndDistance(template: Array<FloatArray>, query: Array<FloatArray>, band: Double = 0.4): Double {
        val n = template.size
        val m = query.size
        if (n == 0 || m == 0) return Double.MAX_VALUE
        val maxM = min(m, (n * 1.8).toInt() + 1)
        val w = maxOf((maxOf(n, maxM) * band).toInt(), kotlin.math.abs(n - maxM) + 2)
        val inf = Double.MAX_VALUE / 4
        var prev = DoubleArray(maxM + 1) { inf }
        var prevLen = IntArray(maxM + 1)
        var cur = DoubleArray(maxM + 1)
        var curLen = IntArray(maxM + 1)
        prev[0] = 0.0
        for (i in 1..n) {
            cur.fill(inf)
            cur[0] = inf
            val center = (i.toDouble() * maxM / n).toInt()
            val jFrom = maxOf(1, center - w)
            val jTo = minOf(maxM, center + w)
            for (j in jFrom..jTo) {
                val d = cosineDistance(template[i - 1], query[j - 1])
                var best = prev[j - 1]; var len = prevLen[j - 1]
                if (prev[j] < best) { best = prev[j]; len = prevLen[j] }
                if (cur[j - 1] < best) { best = cur[j - 1]; len = curLen[j - 1] }
                cur[j] = best + d
                curLen[j] = len + 1
            }
            val t = prev; prev = cur; cur = t
            val tl = prevLen; prevLen = curLen; curLen = tl
        }
        // Open end: allow the template to end anywhere in a plausible range of the query.
        var best = Double.MAX_VALUE
        val minEnd = maxOf(1, (n * 0.6).toInt())
        for (j in minEnd..maxM) {
            if (prev[j] < inf / 2) best = min(best, prev[j] / prevLen[j])
        }
        return best
    }
}
