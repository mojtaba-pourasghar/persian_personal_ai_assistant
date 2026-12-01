package ir.alita.core.audio

import kotlin.math.sqrt

/** Embedding arithmetic for speaker verification (model-agnostic). */
object SpeakerMath {
    fun l2Normalize(v: FloatArray): FloatArray {
        var n = 0.0
        for (x in v) n += x * x
        val s = sqrt(n).toFloat().coerceAtLeast(1e-9f)
        return FloatArray(v.size) { v[it] / s }
    }

    fun cosine(a: FloatArray, b: FloatArray): Float {
        require(a.size == b.size) { "embedding size mismatch ${a.size} vs ${b.size}" }
        var dot = 0.0; var na = 0.0; var nb = 0.0
        for (i in a.indices) { dot += a[i] * b[i]; na += a[i] * a[i]; nb += b[i] * b[i] }
        if (na == 0.0 || nb == 0.0) return 0f
        return (dot / (sqrt(na) * sqrt(nb))).toFloat()
    }

    fun mean(vectors: List<FloatArray>): FloatArray {
        require(vectors.isNotEmpty())
        val out = FloatArray(vectors[0].size)
        for (v in vectors) for (i in v.indices) out[i] += v[i] / vectors.size
        return l2Normalize(out)
    }

    /** Slow adaptation of the profile toward a confidently accepted sample. */
    fun adapt(profile: FloatArray, sample: FloatArray, weight: Float = 0.05f): FloatArray {
        val p = l2Normalize(profile); val s = l2Normalize(sample)
        return l2Normalize(FloatArray(p.size) { (1 - weight) * p[it] + weight * s[it] })
    }

    fun toBytes(v: FloatArray): ByteArray {
        val bb = java.nio.ByteBuffer.allocate(v.size * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        v.forEach { bb.putFloat(it) }
        return bb.array()
    }

    fun fromBytes(b: ByteArray): FloatArray {
        val bb = java.nio.ByteBuffer.wrap(b).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        return FloatArray(b.size / 4) { bb.float }
    }
}
