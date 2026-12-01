package ir.alita.core.audio

/**
 * Biometric evaluation from real trials recorded on the device. No numbers are ever invented:
 * every metric is computed from the scores passed in.
 */
object BiometricEvaluation {
    data class Point(val threshold: Float, val far: Double, val frr: Double)

    data class Report(
        val genuineTrials: Int,
        val impostorTrials: Int,
        val atThreshold: Point,
        val eer: Double,
        val eerThreshold: Float,
        val curve: List<Point>,
    )

    /** Scores are similarities: accept when score >= threshold. */
    fun at(genuine: List<Float>, impostor: List<Float>, threshold: Float): Point {
        val far = if (impostor.isEmpty()) Double.NaN else impostor.count { it >= threshold }.toDouble() / impostor.size
        val frr = if (genuine.isEmpty()) Double.NaN else genuine.count { it < threshold }.toDouble() / genuine.size
        return Point(threshold, far, frr)
    }

    fun evaluate(genuine: List<Float>, impostor: List<Float>, threshold: Float): Report {
        require(genuine.isNotEmpty() && impostor.isNotEmpty()) { "both genuine and impostor trials are required" }
        val candidates = (genuine + impostor).distinct().sorted()
        val curve = candidates.map { at(genuine, impostor, it) }
        val eerPoint = curve.minBy { kotlin.math.abs(it.far - it.frr) }
        return Report(
            genuine.size, impostor.size, at(genuine, impostor, threshold),
            (eerPoint.far + eerPoint.frr) / 2, eerPoint.threshold, curve,
        )
    }
}

/** Quality gate for enrollment recordings, with Persian user-facing issues. */
object AudioQuality {
    data class Result(val ok: Boolean, val score: Float, val issues: List<String>, val levelDbfs: Double, val snrDb: Double)

    fun assess(pcm: ShortArray, sampleRate: Int = 16_000, minSpeechMs: Int = 800): Result {
        val issues = mutableListOf<String>()
        val frame = sampleRate / 100
        val levels = (0 until pcm.size / frame).map { PcmMath.dbfs(PcmMath.rms(pcm, it * frame, (it + 1) * frame)) }.sorted()
        if (levels.isEmpty()) return Result(false, 0f, listOf("صدایی ضبط نشد."), -120.0, 0.0)
        val noise = levels[levels.size / 10]
        val speech = levels[(levels.size * 9) / 10]
        val snr = speech - noise
        val speechFrames = levels.count { it > noise + 10 }
        val clipping = PcmMath.clippingRatio(pcm)
        if (speech < -45) issues += "صدا خیلی ضعیف است؛ کمی بلندتر یا نزدیک‌تر صحبت کنید."
        if (clipping > 0.01) issues += "صدا خیلی بلند است و دچار اعوجاج شده؛ کمی فاصله بگیرید."
        if (snr < 12) issues += "نویز محیط زیاد است؛ در محیط ساکت‌تری ضبط کنید."
        if (speechFrames * 10 < minSpeechMs) issues += "گفتار خیلی کوتاه بود؛ جمله را کامل بخوانید."
        val score = (
            (snr.coerceIn(0.0, 35.0) / 35.0) * 0.6 +
                (if (clipping > 0.01) 0.0 else 0.2) +
                (minOf(speechFrames * 10.0, 2500.0) / 2500.0) * 0.2
            ).toFloat()
        return Result(issues.isEmpty(), score, issues, speech, snr)
    }
}
