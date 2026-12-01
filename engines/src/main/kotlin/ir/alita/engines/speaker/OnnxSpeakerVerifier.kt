package ir.alita.engines.speaker

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ir.alita.core.audio.AudioQuality
import ir.alita.core.audio.FbankExtractor
import ir.alita.core.audio.FeatureOps
import ir.alita.core.audio.SpeakerMath
import ir.alita.core.audio.WakeWordMatcher
import ir.alita.core.common.TimeProvider
import ir.alita.core.data.dao.VoiceProfileDao
import ir.alita.core.data.entity.VoiceProfileEntity
import ir.alita.core.domain.audio.AudioClip
import ir.alita.core.domain.audio.EnrollmentReport
import ir.alita.core.domain.audio.SpeakerVerifier
import ir.alita.core.domain.audio.VerificationResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.FloatBuffer

/**
 * Speaker verification with a downloaded ONNX speaker-embedding model (WeSpeaker / 3D-Speaker
 * style: input [1, T, 80] Kaldi fbank, output [1, D] embedding). Cosine scoring against the
 * owner's averaged, L2-normalized embedding.
 *
 * Only the embedding is stored (encrypted DB) — never the enrollment audio. The profile adapts
 * slowly to confidently accepted samples to follow changes in voice/environment.
 */
class OnnxSpeakerVerifier(
    model: File,
    private val modelId: String,
    options: Map<String, String>,
    private val dao: VoiceProfileDao,
    private val time: TimeProvider,
    private val threshold: () -> Float,
) : SpeakerVerifier, AutoCloseable {
    private val env = OrtEnvironment.getEnvironment()
    private val session = env.createSession(model.absolutePath, OrtSession.SessionOptions().apply { setIntraOpNumThreads(2) })
    private val inputName = options["input"] ?: session.inputNames.first()
    private val melBins = options["melBins"]?.toIntOrNull() ?: 80
    private val fbank = FbankExtractor(numMelBins = melBins)
    private val trimmer = WakeWordMatcher()
    @Volatile private var profile: VoiceProfileEntity? = null
    @Volatile private var loaded = false
    private var acceptedSinceSave = 0

    override val hasProfile: Boolean get() = profile?.modelId == modelId

    suspend fun load() {
        profile = dao.owner()?.takeIf { it.modelId == modelId }
        loaded = true
    }

    suspend fun embed(clip: AudioClip): FloatArray = withContext(Dispatchers.Default) {
        val pcm = trimmer.trimSilence(clip.samples)
        val feats = FeatureOps.meanNormalize(fbank.compute(pcm))
        require(feats.size >= 50) { "گفتار برای تشخیص هویت خیلی کوتاه است." }
        val flat = FloatArray(feats.size * melBins)
        feats.forEachIndexed { t, row -> System.arraycopy(row, 0, flat, t * melBins, melBins) }
        OnnxTensor.createTensor(env, FloatBuffer.wrap(flat), longArrayOf(1, feats.size.toLong(), melBins.toLong())).use { tensor ->
            session.run(mapOf(inputName to tensor)).use { out ->
                val v = out[0].value
                val emb = when (v) {
                    is Array<*> -> v[0] as FloatArray
                    is FloatArray -> v
                    else -> error("unexpected embedding output")
                }
                SpeakerMath.l2Normalize(emb)
            }
        }
    }

    override suspend fun enroll(samples: List<AudioClip>): EnrollmentReport {
        val issues = mutableListOf<String>()
        val accepted = mutableListOf<FloatArray>()
        var rejected = 0
        samples.forEachIndexed { i, clip ->
            val q = AudioQuality.assess(clip.samples, minSpeechMs = 1200)
            if (!q.ok) {
                rejected++; issues += "نمونه ${i + 1}: " + q.issues.joinToString(" ")
            } else {
                runCatching { embed(clip) }.onSuccess { accepted += it }.onFailure { rejected++; issues += "نمونه ${i + 1}: ${it.message}" }
            }
        }
        if (accepted.size < 3) return EnrollmentReport(accepted.size, rejected, 0f, issues + "حداقل سه نمونه سالم لازم است.")
        val mean = SpeakerMath.mean(accepted)
        // Consistency: how similar each sample is to the profile (1 = identical).
        val consistency = accepted.map { SpeakerMath.cosine(it, mean) }.average().toFloat()
        val now = time.nowMillis()
        dao.deleteAll()
        val entity = VoiceProfileEntity(
            label = "صاحب گوشی", modelId = modelId, embedding = SpeakerMath.toBytes(mean),
            sampleCount = accepted.size, qualityScore = consistency, createdAt = now, updatedAt = now,
        )
        dao.insert(entity)
        profile = entity
        return EnrollmentReport(accepted.size, rejected, consistency, issues)
    }

    override suspend fun score(audio: AudioClip): Float? {
        if (!loaded) load()
        val p = profile ?: return null
        val emb = runCatching { embed(audio) }.getOrNull() ?: return null
        return SpeakerMath.cosine(emb, SpeakerMath.fromBytes(p.embedding))
    }

    override suspend fun verify(audio: AudioClip): VerificationResult {
        if (!loaded) load()
        val p = profile ?: return VerificationResult.NoProfile()
        val emb = runCatching { embed(audio) }.getOrNull() ?: return VerificationResult.Rejected(0f)
        val ref = SpeakerMath.fromBytes(p.embedding)
        val s = SpeakerMath.cosine(emb, ref)
        val thr = threshold()
        if (s < thr) return VerificationResult.Rejected(s)
        // Slow adaptation only on very confident accepts (never on borderline ones).
        if (s > thr + 0.15f) {
            val adapted = SpeakerMath.adapt(ref, emb)
            profile = p.copy(embedding = SpeakerMath.toBytes(adapted), updatedAt = time.nowMillis())
            if (++acceptedSinceSave >= 5) {
                acceptedSinceSave = 0
                dao.deleteAll(); dao.insert(profile!!.copy(id = 0))
            }
        }
        return VerificationResult.Accepted(s)
    }

    override suspend fun deleteProfile() {
        dao.deleteAll()
        profile = null
    }

    override fun close() = session.close()
}
