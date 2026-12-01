package ir.alita.engines.wake

import ir.alita.core.audio.WakeWordMatcher
import ir.alita.core.common.TimeProvider
import ir.alita.core.data.dao.EngineDao
import ir.alita.core.data.entity.WakeModelEntity
import ir.alita.core.domain.audio.AudioClip
import ir.alita.core.domain.audio.WakeScore
import ir.alita.core.domain.audio.WakeWordDetector
import ir.alita.core.domain.settings.AssistantSettings
import javax.inject.Inject
import javax.inject.Singleton

/** «سلام آلیتا» detector built from the owner's own recordings (few-shot DTW, no model download). */
@Singleton
class PersonalWakeWordDetector @Inject constructor(
    private val dao: EngineDao,
    private val time: TimeProvider,
) : WakeWordDetector {
    private val matcher = WakeWordMatcher()
    @Volatile private var model: WakeWordMatcher.Model? = null
    @Volatile var sensitivity: Float = 0.5f

    override val phrase: String = AssistantSettings.DEFAULT_WAKE_PHRASE
    override val isReady: Boolean get() = model != null

    suspend fun load() {
        model = dao.wakeModel()?.let { runCatching { matcher.deserialize(it.data) }.getOrNull() }
    }

    data class TrainingResult(val accepted: Int, val rejectedIndices: List<Int>)

    suspend fun train(samples: List<AudioClip>): TrainingResult {
        val cal = matcher.enroll(samples)
        dao.saveWakeModel(WakeModelEntity(phrase = phrase, data = matcher.serialize(cal.model), sampleCount = cal.model.templates.size, createdAt = time.nowMillis()))
        model = cal.model
        return TrainingResult(cal.model.templates.size, cal.rejectedIndices)
    }

    suspend fun delete() {
        dao.deleteWakeModel()
        model = null
    }

    override fun detect(segment: AudioClip): WakeScore {
        val m = model ?: return WakeScore(0f, false)
        // Wake phrases are short; very long segments are speech, not a wake call.
        if (segment.durationMillis < 350) return WakeScore(0f, false)
        val d = matcher.detectDistance(m, segment)
        val thr = matcher.threshold(m, sensitivity)
        return WakeScore(matcher.confidence(m, d, sensitivity), d <= thr, d)
    }
}
