package ir.alita.core.audio

import ir.alita.core.domain.audio.AudioClip
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Personal (few-shot) wake-word model: the owner records the wake phrase ~10 times; each
 * recording becomes a template. Detection = open-end DTW against all templates on MFCC+Δ
 * features with per-utterance mean normalization.
 *
 * Threshold calibration uses leave-one-out distances between the enrollment templates.
 */
class WakeWordMatcher(private val extractor: FbankExtractor = FbankExtractor(numMelBins = 40)) {

    data class Model(val templates: List<Array<FloatArray>>, val meanSelf: Double, val stdSelf: Double)

    data class Calibration(val model: Model, val rejectedIndices: List<Int>)

    /** Trims silence with an energy criterion and extracts normalized features. */
    fun features(clip: AudioClip): Array<FloatArray> {
        val trimmed = trimSilence(clip.samples)
        val logMel = extractor.compute(trimmed)
        val mfcc = FeatureOps.mfcc(logMel, numCeps = 13)
        return FeatureOps.withDeltas(FeatureOps.meanNormalize(mfcc))
    }

    fun trimSilence(pcm: ShortArray, frame: Int = 160): ShortArray {
        if (pcm.size < frame * 3) return pcm
        val energies = (0 until pcm.size / frame).map { PcmMath.dbfs(PcmMath.rms(pcm, it * frame, (it + 1) * frame)) }
        val peak = energies.maxOrNull() ?: return pcm
        val thr = maxOf(peak - 30.0, energies.sorted()[energies.size / 10] + 6.0)
        val first = energies.indexOfFirst { it > thr }
        val last = energies.indexOfLast { it > thr }
        if (first < 0 || last < first) return pcm
        val from = maxOf(0, (first - 5) * frame)
        val to = minOf(pcm.size, (last + 6) * frame)
        return pcm.copyOfRange(from, to)
    }

    /**
     * Builds the model. Templates whose mean distance to the others is an outlier (bad take:
     * cough, cut-off, noise) are dropped and reported so the UI can ask for a re-record.
     */
    fun enroll(clips: List<AudioClip>): Calibration {
        require(clips.size >= 3) { "at least 3 samples are required" }
        val feats = clips.map { features(it) }
        val meanDist = feats.indices.map { i ->
            feats.indices.filter { it != i }.map { j -> symmetric(feats[i], feats[j]) }.average()
        }
        val mu = meanDist.average()
        val sd = sqrt(meanDist.map { (it - mu) * (it - mu) }.average())
        val rejected = meanDist.indices.filter { meanDist[it] > mu + 2.0 * sd && meanDist[it] > mu * 1.25 }
        val kept = feats.filterIndexed { i, _ -> i !in rejected }
        val pair = kept.indices.flatMap { i -> kept.indices.filter { it > i }.map { j -> symmetric(kept[i], kept[j]) } }
        val m = pair.average()
        val s = sqrt(pair.map { (it - m) * (it - m) }.average())
        return Calibration(Model(kept, m, max(s, 0.01)), rejected)
    }

    private fun symmetric(a: Array<FloatArray>, b: Array<FloatArray>) =
        (Dtw.openEndDistance(a, b) + Dtw.openEndDistance(b, a)) / 2

    /**
     * Distance threshold derived from enrollment statistics. sensitivity 0 = strict (fewer
     * false alarms), 1 = lenient (fewer misses).
     */
    fun threshold(model: Model, sensitivity: Float): Double =
        model.meanSelf + (0.8 + 2.2 * sensitivity.coerceIn(0f, 1f)) * model.stdSelf

    /**
     * Detection entry point. Only the beginning of the utterance (≈1.4× the longest template)
     * is analysed and normalized, so a command spoken right after the wake phrase does not
     * bias the features.
     */
    fun detectDistance(model: Model, clip: AudioClip): Double {
        val maxFrames = model.templates.maxOf { it.size }
        val leading = trimLeading(clip.samples)
        val samples = minOf(leading.size, (maxFrames * 1.4 + 3).toInt() * extractor.frameShift + extractor.frameLength)
        val logMel = extractor.compute(leading.copyOfRange(0, samples))
        val feats = FeatureOps.withDeltas(FeatureOps.meanNormalize(FeatureOps.mfcc(logMel, numCeps = 13)))
        return distance(model, feats)
    }

    private fun trimLeading(pcm: ShortArray, frame: Int = 160): ShortArray {
        if (pcm.size < frame * 3) return pcm
        val energies = (0 until pcm.size / frame).map { PcmMath.dbfs(PcmMath.rms(pcm, it * frame, (it + 1) * frame)) }
        val peak = energies.max()
        val thr = maxOf(peak - 30.0, energies.sorted()[energies.size / 10] + 6.0)
        val first = energies.indexOfFirst { it > thr }
        return if (first <= 0) pcm else pcm.copyOfRange(maxOf(0, (first - 5) * frame), pcm.size)
    }

    /** Best (lowest) distance of the query against the templates. */
    fun distance(model: Model, query: Array<FloatArray>): Double =
        model.templates.minOf { Dtw.openEndDistance(it, query) }

    /** Maps a distance to a 0..1 confidence for UI display (1 = identical). */
    fun confidence(model: Model, distance: Double, sensitivity: Float): Float {
        val thr = threshold(model, sensitivity)
        val x = (thr - distance) / model.stdSelf
        return FeatureOps.softmaxLike(x).toFloat()
    }

    // --- Serialization (stored encrypted in the database) ---
    fun serialize(model: Model): ByteArray {
        val bos = java.io.ByteArrayOutputStream()
        java.io.DataOutputStream(bos).use { out ->
            out.writeInt(1)
            out.writeDouble(model.meanSelf); out.writeDouble(model.stdSelf)
            out.writeInt(model.templates.size)
            for (t in model.templates) {
                out.writeInt(t.size); out.writeInt(if (t.isEmpty()) 0 else t[0].size)
                for (row in t) for (v in row) out.writeFloat(v)
            }
        }
        return bos.toByteArray()
    }

    fun deserialize(bytes: ByteArray): Model {
        java.io.DataInputStream(bytes.inputStream()).use { inp ->
            require(inp.readInt() == 1) { "unsupported wake model version" }
            val mean = inp.readDouble(); val std = inp.readDouble()
            val templates = List(inp.readInt()) {
                val n = inp.readInt(); val d = inp.readInt()
                Array(n) { FloatArray(d) { inp.readFloat() } }
            }
            return Model(templates, mean, std)
        }
    }
}
