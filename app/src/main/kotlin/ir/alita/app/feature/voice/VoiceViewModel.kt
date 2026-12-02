package ir.alita.app.feature.voice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import ir.alita.assistant.AssistantRuntime
import ir.alita.core.audio.AudioQuality
import ir.alita.core.audio.BiometricEvaluation
import ir.alita.core.common.TimeProvider
import ir.alita.core.data.dao.EngineDao
import ir.alita.core.data.entity.EvaluationEntity
import ir.alita.core.domain.audio.AudioClip
import ir.alita.core.domain.audio.EnrollmentReport
import ir.alita.core.domain.settings.SettingsRepository
import ir.alita.engines.EngineRegistry
import ir.alita.engines.audio.UtteranceRecorder
import ir.alita.engines.wake.PersonalWakeWordDetector
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class Sample(val clip: AudioClip, val quality: AudioQuality.Result)

data class EnrollState(
    val index: Int = 0,
    val samples: Map<Int, Sample> = emptyMap(),
    val recording: Boolean = false,
    val saving: Boolean = false,
    val report: EnrollmentReport? = null,
    val error: String? = null,
)

data class WakeState(
    val samples: List<Sample> = emptyList(),
    val recording: Boolean = false,
    val trainedCount: Int? = null,
    val rejected: List<Int> = emptyList(),
    val testScore: Float? = null,
    val testDetected: Boolean? = null,
    val error: String? = null,
)

data class SpeakerTest(val score: Float? = null, val accepted: Boolean? = null, val recording: Boolean = false, val error: String? = null)

data class EvalState(
    val genuine: List<Float> = emptyList(),
    val impostor: List<Float> = emptyList(),
    val recording: Boolean = false,
    val report: BiometricEvaluation.Report? = null,
    val error: String? = null,
)

@HiltViewModel
class VoiceViewModel @Inject constructor(
    private val recorder: UtteranceRecorder,
    private val engines: EngineRegistry,
    private val wake: PersonalWakeWordDetector,
    private val runtime: AssistantRuntime,
    private val settings: SettingsRepository,
    private val engineDao: EngineDao,
    private val time: TimeProvider,
    private val voice: ir.alita.app.service.AlitaVoice,
) : ViewModel() {
    fun promptEnroll() = voice.say(ir.alita.assistant.UiPhrase.NEXT_ENROLL)
    fun promptWake() = voice.say(ir.alita.assistant.UiPhrase.NEXT_WAKE)

    val level = MutableStateFlow(0f)
    private val _enroll = MutableStateFlow(EnrollState())
    val enroll: StateFlow<EnrollState> = _enroll.asStateFlow()
    private val _wake = MutableStateFlow(WakeState())
    val wakeState: StateFlow<WakeState> = _wake.asStateFlow()
    private val _speaker = MutableStateFlow(SpeakerTest())
    val speaker: StateFlow<SpeakerTest> = _speaker.asStateFlow()
    private val _eval = MutableStateFlow(EvalState())
    val eval: StateFlow<EvalState> = _eval.asStateFlow()

    val speakerModelReady: Boolean get() = engines.speakerVerifier() != null
    val hasProfile: Boolean get() = engines.speakerVerifier()?.hasProfile == true
    val wakeReady: Boolean get() = wake.isReady
    val threshold: StateFlow<Float> = settings.settings.map { it.speakerThreshold }.stateIn(viewModelScope, SharingStarted.Eagerly, 0.5f)
    val sensitivity: StateFlow<Float> = settings.settings.map { it.wakeSensitivity }.stateIn(viewModelScope, SharingStarted.Eagerly, 0.5f)
    val latestEval = engineDao.observeLatestEvaluation("speaker").stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private var job: Job? = null

    private suspend fun recordOnce(maxMs: Long = 8_000): AudioClip? {
        runtime.paused = true
        try {
            return recorder.record(maxMillis = maxMs) { level.value = it }
        } finally {
            runtime.paused = false
        }
    }

    // ---------------- enrollment ----------------
    fun recordSentence() {
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            _enroll.update { it.copy(recording = true, error = null) }
            val clip = recordOnce()
            _enroll.update { s ->
                if (clip == null) s.copy(recording = false, error = "صدایی دریافت نشد.")
                else {
                    val q = AudioQuality.assess(clip.samples, minSpeechMs = 1200)
                    s.copy(recording = false, samples = s.samples + (s.index to Sample(clip, q)), error = q.issues.joinToString(" ").ifEmpty { null })
                }
            }
        }
    }

    fun nextSentence() = _enroll.update { s -> if (s.samples[s.index]?.quality?.ok == true) s.copy(index = (s.index + 1).coerceAtMost(EnrollmentSentences.lastIndex), error = null) else s }
    fun goTo(i: Int) = _enroll.update { it.copy(index = i, error = null) }
    fun restartEnrollment() = _enroll.update { EnrollState() }

    fun saveProfile() = viewModelScope.launch {
        val verifier = engines.speakerVerifier() ?: return@launch _enroll.update { it.copy(error = "مدل تشخیص هویت نصب نشده است.") }
        _enroll.update { it.copy(saving = true) }
        val report = runCatching { verifier.enroll(_enroll.value.samples.values.map { it.clip }) }
        _enroll.update { it.copy(saving = false, report = report.getOrNull(), error = report.exceptionOrNull()?.message) }
        engines.reload()
    }

    // ---------------- wake word ----------------
    fun recordWake() {
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            _wake.update { it.copy(recording = true, error = null) }
            val clip = recordOnce(4_000)
            _wake.update { s ->
                if (clip == null) s.copy(recording = false, error = "صدایی دریافت نشد.")
                else {
                    val q = AudioQuality.assess(clip.samples, minSpeechMs = 400)
                    if (!q.ok) s.copy(recording = false, error = q.issues.joinToString(" "))
                    else s.copy(recording = false, samples = s.samples + Sample(clip, q))
                }
            }
        }
    }

    fun removeWakeSample(i: Int) = _wake.update { it.copy(samples = it.samples.filterIndexed { idx, _ -> idx != i }) }

    fun trainWake() = viewModelScope.launch {
        val r = runCatching { wake.train(_wake.value.samples.map { it.clip }) }
        r.onSuccess { t -> _wake.update { it.copy(trainedCount = t.accepted, rejected = t.rejectedIndices, error = if (t.rejectedIndices.isEmpty()) null else "نمونه‌های ${t.rejectedIndices.joinToString("، ") { (it + 1).toString() }} با بقیه متفاوت بودند و کنار گذاشته شدند.") } }
            .onFailure { e -> _wake.update { it.copy(error = e.message) } }
        engines.reload()
    }

    fun testWake() {
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            _wake.update { it.copy(recording = true, testScore = null, testDetected = null) }
            val clip = recordOnce(4_000)
            val score = clip?.let { wake.detect(it) }
            _wake.update { it.copy(recording = false, testScore = score?.score, testDetected = score?.detected, error = if (clip == null) "صدایی دریافت نشد." else null) }
        }
    }

    fun setSensitivity(v: Float) = viewModelScope.launch {
        settings.update { it.copy(wakeSensitivity = v) }
        wake.sensitivity = v
    }

    // ---------------- speaker test & evaluation ----------------
    fun testSpeaker() {
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            _speaker.update { SpeakerTest(recording = true) }
            val clip = recordOnce()
            val v = engines.speakerVerifier()
            val score = clip?.let { v?.score(it) }
            val thr = settings.settings.first().speakerThreshold
            _speaker.value = SpeakerTest(score, score?.let { it >= thr }, false, if (score == null) "امتیاز محاسبه نشد (پروفایل یا گفتار کافی نیست)." else null)
        }
    }

    fun recordTrial(owner: Boolean) {
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            _eval.update { it.copy(recording = true, error = null) }
            val clip = recordOnce()
            val score = clip?.let { engines.speakerVerifier()?.score(it) }
            _eval.update { s ->
                when {
                    score == null -> s.copy(recording = false, error = "امتیاز محاسبه نشد.")
                    owner -> s.copy(recording = false, genuine = s.genuine + score)
                    else -> s.copy(recording = false, impostor = s.impostor + score)
                }
            }
        }
    }

    fun computeEvaluation() = viewModelScope.launch {
        val s = _eval.value
        if (s.genuine.isEmpty() || s.impostor.isEmpty()) return@launch _eval.update { it.copy(error = "هم آزمایش صاحب گوشی و هم آزمایش افراد دیگر لازم است.") }
        val thr = settings.settings.first().speakerThreshold
        val r = BiometricEvaluation.evaluate(s.genuine, s.impostor, thr)
        _eval.update { it.copy(report = r) }
        engineDao.insertEvaluation(
            EvaluationEntity(kind = "speaker", genuineTrials = r.genuineTrials, impostorTrials = r.impostorTrials, threshold = thr,
                far = r.atThreshold.far, frr = r.atThreshold.frr, eer = r.eer, eerThreshold = r.eerThreshold, createdAt = time.nowMillis()),
        )
    }

    fun applyEerThreshold() = viewModelScope.launch {
        val t = _eval.value.report?.eerThreshold ?: return@launch
        settings.update { it.copy(speakerThreshold = t) }
        engines.reload()
    }

    fun resetEvaluation() = _eval.update { EvalState() }
}
