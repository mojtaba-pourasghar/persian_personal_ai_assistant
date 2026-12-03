package ir.alita.assistant

import ir.alita.core.audio.PcmMath
import ir.alita.core.audio.QuietSpeechBoost
import ir.alita.core.audio.SpeechSegmenter
import ir.alita.core.domain.assistant.AssistantEvent
import ir.alita.core.domain.audio.AudioClip
import ir.alita.core.domain.audio.AudioFrame
import ir.alita.core.domain.audio.AudioFormatSpec
import ir.alita.core.domain.audio.CaptureStatus
import ir.alita.core.domain.audio.VerificationResult
import ir.alita.core.domain.nlp.Intent
import ir.alita.core.domain.nlp.Utterance
import ir.alita.core.domain.settings.AssistantSettings
import ir.alita.core.domain.settings.UnknownSpeakerBehavior
import ir.alita.core.domain.speech.RecognitionEvent
import ir.alita.core.domain.speech.RecognitionMode
import ir.alita.core.domain.speech.SpeechOptions
import ir.alita.core.domain.speech.Vocabulary
import ir.alita.nlp.Fuzzy
import ir.alita.nlp.Text
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import ir.alita.core.domain.action.PlannedStep
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.min

/**
 * The always-listening loop:
 *
 *  mic → preprocess (NS/AGC) → VAD → segmenter ─┐  (cheap, runs continuously)
 *                                               ▼  only finished speech segments:
 *          wake word (personal DTW) → STT wake confirmation → speaker verification
 *                                               ▼
 *          STT (command) → DialogueManager → plan/execute → TTS → follow-up window
 *
 * The heavy engines never run on silence. Every state change is dispatched to
 * [AssistantManager] so the UI reflects the real pipeline.
 */
@Singleton
class AssistantRuntime @Inject constructor(
    private val manager: AssistantManager,
    private val dialogue: DialogueManager,
    private val gateway: RuntimeConfirmationGateway,
) {
    private enum class Mode { WAKE, COMMAND }

    private var job: Job? = null
    private var mode = Mode.WAKE
    private var commandDeadline = 0L
    private var commandVerified = false
    @Volatile private var speaking = false
    /** When Alita last finished talking: speech that started before this is her own echo. */
    @Volatile private var speakingUntil = 0L
    private var pendingAnswer: CompletableDeferred<AudioClip>? = null
    private lateinit var settingsProvider: suspend () -> AssistantSettings
    private lateinit var scope: CoroutineScope
    private val boost = QuietSpeechBoost()

    val isRunning: Boolean get() = job?.isActive == true

    /** Paused while the owner records enrollment/training samples in the app. */
    @Volatile var paused: Boolean = false

    fun start(scope: CoroutineScope, settings: suspend () -> AssistantSettings) {
        if (isRunning) return
        this.scope = scope
        this.settingsProvider = settings
        gateway.spoken = ::askSpoken
        val engines = manager.engines
        val capture = engines.capture ?: return manager.dispatch(AssistantEvent.Failure("دریافت صدا در دسترس نیست."))
        val segments = Channel<Pair<AudioClip, Long>>(capacity = 4)
        job = scope.launch {
            boost.reset()
            applySensitivity(settings())
            launch { for ((clip, endedAt) in segments) safely { onSegment(clip, endedAt) } }
            val segmenter = SpeechSegmenter(endSilenceMs = 700)
            capture.start()
            manager.dispatch(AssistantEvent.EnginesReady)
            try {
                capture.frames().collect { raw ->
                    if (capture.status.value is CaptureStatus.Silenced) return@collect
                    // Quiet/distant speech is boosted before the VAD so it is noticed at all.
                    val frame = boost.process(engines.preprocessor?.process(raw) ?: raw)
                    manager.audioLevel.value = levelOf(frame)
                    val vad = engines.vad!!.process(frame)
                    when (val ev = segmenter.process(frame, vad)) {
                        is SpeechSegmenter.Event.SegmentEnded -> {
                            val waiter = pendingAnswer
                            val endedAt = System.currentTimeMillis()
                            val startedAt = endedAt - ev.clip.durationMillis
                            when {
                                // While talking, only a barge-in («آلیتا» by the verified owner) matters.
                                speaking -> segments.trySend(ev.clip to endedAt)
                                // Speech that began while Alita was talking is her own echo, not the user.
                                startedAt < speakingUntil + ECHO_GUARD_MS -> Unit
                                waiter != null -> waiter.complete(ev.clip)
                                else -> segments.trySend(ev.clip to endedAt)
                            }
                        }
                        else -> Unit
                    }
                }
            } finally {
                capture.stop()
                segments.close()
                manager.audioLevel.value = 0f
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        mode = Mode.WAKE
        manager.engines.tts?.stop()
    }

    /** A deliberate tap on the mic button inside the unlocked app counts as owner presence. */
    fun pushToTalk() {
        mode = Mode.COMMAND
        commandVerified = true
        commandDeadline = System.currentTimeMillis() + FOLLOW_UP_MS
        manager.dispatch(AssistantEvent.PushToTalk)
    }

    private suspend fun safely(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            manager.dispatch(AssistantEvent.Failure(e.message ?: "خطای ناشناخته"))
            mode = Mode.WAKE
            kotlinx.coroutines.delay(1500)
            manager.dispatch(AssistantEvent.Cancel)
        }
    }

    private fun applySensitivity(settings: AssistantSettings) {
        // Automatic level: the boost follows the speaker's own loudness (quiet voices are raised,
        // loud ones untouched). Turning off «تنظیم خودکار بلندی صدا» disables it.
        boost.setSensitivity(if (settings.autoGain) settings.micSensitivity else 0f)
        manager.engines.vad?.setSensitivity(settings.micSensitivity)
    }

    /** Shows what the recognizer understood (and what happened with it) on the dashboard. */
    private fun publish(text: String?, note: String) {
        manager.transcript.value = Transcript(text?.takeIf { it.isNotBlank() } ?: "(متنی تشخیص داده نشد)", note, System.currentTimeMillis())
    }

    private suspend fun onSegment(raw: AudioClip, endedAt: Long = System.currentTimeMillis()) {
        if (paused) return
        val engines = manager.engines
        val settings = settingsProvider()
        applySensitivity(settings)
        // Raise quiet utterances to a level the wake matcher and the recognizer handle well.
        val clip = AudioClip(QuietSpeechBoost.normalizeUtterance(raw.samples, maxGainDb = 6.0 + 18.0 * settings.micSensitivity), raw.sampleRate)

        if (speaking) {
            // Barge-in: only the verified owner saying the wake phrase interrupts the TTS.
            // (The assistant's own voice never passes speaker verification.)
            if ((engines.wakeWord?.detect(clip)?.detected == true || recognize(clip, RecognitionMode.WAKE)?.let { containsWakeName(it.text) } == true) &&
                engines.speaker?.verify(clip) is VerificationResult.Accepted
            ) {
                engines.tts?.stop()
                speaking = false
                startCommandWindow(verified = true)
                manager.dispatch(AssistantEvent.WakeWordDetected)
                manager.dispatch(AssistantEvent.SpeakerAccepted)
            }
            return
        }

        if (mode == Mode.COMMAND && System.currentTimeMillis() <= commandDeadline) {
            val verified = commandVerified || engines.speaker?.verify(clip) is VerificationResult.Accepted
            if (!verified) { // someone else talking during the window: ignore
                if (settings.showTranscript) publish(recognize(clip, RecognitionMode.WAKE)?.text, "صدا با پروفایل صوتی شما مطابقت نداشت")
                return
            }
            handleCommand(clip, verified, settings, stripWake = false)
            return
        }
        if (mode == Mode.COMMAND) {
            mode = Mode.WAKE
            manager.dispatch(AssistantEvent.Cancel)
        }

        // ---- wake stage ----
        // Saying the name is enough: «آلیتا»، «آلیتا تلگرام رو باز کن»، «سلام آلیتا، …».
        // Every speech segment is transcribed and the name is looked for in the first words.
        // The optional personal matcher (if recorded) only helps when the recognizer missed
        // the name in a recording it heard as silence.
        if (engines.stt == null) return
        val heard = recognize(clip, RecognitionMode.WAKE)
        val named = heard != null && (containsWakeName(heard.text) || heard.alternatives.any(::containsWakeName))
        val personalHit = !named && heard?.text.isNullOrBlank() && engines.wakeWord?.detect(clip)?.detected == true
        if (!named && !personalHit) {
            if (settings.showTranscript) publish(heard?.text, "نام «آلیتا» شنیده نشد")
            return
        }
        manager.dispatch(AssistantEvent.WakeWordDetected)

        // Stage 3: speaker verification on the same audio.
        manager.dispatch(AssistantEvent.VerificationStarted)
        when (engines.speaker?.verify(clip)) {
            is VerificationResult.Accepted -> manager.dispatch(AssistantEvent.SpeakerAccepted)
            else -> {
                if (settings.showTranscript) publish(heard?.text, "صدا با پروفایل صوتی شما مطابقت نداشت")
                manager.dispatch(AssistantEvent.SpeakerRejected)
                if (settings.unknownSpeakerBehavior == UnknownSpeakerBehavior.SHORT_REPLY) say(ResponseComposer.UNKNOWN_SPEAKER, settings)
                return
            }
        }

        // «آلیتا، تلگرام رو باز کن» in one breath: the quick pass found the name, now the
        // command itself is recognized with both engines (Whisper copes with background noise).
        val rest = heard?.let { stripWakeName(it.text) }.orEmpty()
        if (rest.isNotBlank()) {
            val full = recognize(clip, RecognitionMode.DICTATION)
            val texts = (listOfNotNull(full?.text) + full?.alternatives.orEmpty())
                .filter { containsWakeName(it) }.map(::stripWakeName).filter { it.isNotBlank() }
            val command = (texts + rest + heard!!.alternatives.map(::stripWakeName)).filter { it.isNotBlank() }.distinct()
            if (settings.showTranscript) publish(full?.text ?: heard.text, "بیدار شدم و دستور را اجرا می‌کنم")
            process(Utterance(command.first(), command.drop(1)), verified = true, settings = settings)
        } else {
            startCommandWindow(verified = true)
            say(ResponseComposer.LISTENING, settings)
            manager.dispatch(AssistantEvent.PushToTalk)
        }
    }

    private fun startCommandWindow(verified: Boolean, ms: Long = FOLLOW_UP_MS) {
        mode = Mode.COMMAND
        commandVerified = verified
        commandDeadline = System.currentTimeMillis() + ms
    }

    private suspend fun handleCommand(clip: AudioClip, verified: Boolean, settings: AssistantSettings, stripWake: Boolean) {
        val utterance = recognize(clip, RecognitionMode.DICTATION)
        if (settings.showTranscript) publish(utterance?.text, "دستور")
        if (utterance == null || utterance.text.isBlank()) {
            say("چیزی نشنیدم.", settings)
            mode = Mode.WAKE
            return
        }
        val text = if (stripWake) stripWakeName(utterance.text) else utterance.text
        process(utterance.copy(text = text), verified, settings)
    }

    private suspend fun process(utterance: Utterance, verified: Boolean, settings: AssistantSettings) {
        mode = Mode.WAKE
        manager.dispatch(AssistantEvent.FinalTranscript(utterance.text))
        var filler: Job? = null
        val observer = object : ExecutionObserver {
            override fun onStep(index: Int, count: Int, step: PlannedStep) {
                manager.dispatch(AssistantEvent.StepStarted(step.action.label + (step.targetLabel?.let { " — $it" } ?: ""), index + 1, count))
            }

            // The LLM server on a CPU needs a few seconds: say so instead of going silent.
            override fun onThinking() {
                filler = scope.launch { say(THINKING, settings) }
            }
        }
        val turn = dialogue.handle(utterance, verified, settings.shortReplies, settings.mediumRiskNeedsSpokenConfirm, observer)
        filler?.join()
        say(turn.reply, settings)
        // Conversation mode: after every answer Alita keeps listening for a while, so the owner
        // can simply continue talking without saying «آلیتا» again. Follow-ups are still
        // checked against the owner's voice profile.
        startCommandWindow(verified = false, ms = if (turn.expectsReply) FOLLOW_UP_MS else CONVERSATION_MS)
        manager.dispatch(AssistantEvent.PushToTalk)
    }

    private suspend fun say(text: String, settings: AssistantSettings) {
        manager.dispatch(AssistantEvent.Speak(text))
        val tts = manager.engines.tts
        if (tts != null) {
            speaking = true
            try {
                tts.speak(text, SpeechOptions(settings.ttsRate, settings.ttsVolume))
            } finally {
                speaking = false
                speakingUntil = System.currentTimeMillis()
            }
        }
        manager.dispatch(AssistantEvent.SpeechFinished)
    }

    /** Used by [RuntimeConfirmationGateway] for MEDIUM-risk spoken confirmations. */
    private suspend fun askSpoken(question: String): Boolean? {
        val settings = settingsProvider()
        say(question, settings)
        val waiter = CompletableDeferred<AudioClip>()
        pendingAnswer = waiter
        val clip = try {
            withTimeoutOrNull(FOLLOW_UP_MS) { waiter.await() }
        } finally {
            pendingAnswer = null
        }
        clip ?: return null
        if (manager.engines.speaker?.verify(clip) !is VerificationResult.Accepted) return false
        val heard = recognize(clip, RecognitionMode.COMMAND, YES_NO) ?: return null
        val key = Text.key(heard.text)
        return when {
            YES.any { key.contains(it) } -> true
            NO.any { key.contains(it) } -> false
            else -> null
        }
    }

    private suspend fun recognize(clip: AudioClip, mode: RecognitionMode, vocabulary: Vocabulary = Vocabulary(emptySet())): Utterance? {
        val stt = manager.engines.stt ?: return null
        val frames = clip.samples.toList().chunked(AudioFormatSpec.FRAME_SAMPLES * 10).mapIndexed { i, c ->
            AudioFrame(c.toShortArray(), i * 100_000_000L)
        }
        val final = stt.recognize(frames.asFlow(), mode, vocabulary)
            .filterIsInstance<RecognitionEvent.Final>()
            .firstOrNull() ?: return null
        val best = final.alternatives.firstOrNull() ?: return null
        return Utterance(best.text, final.alternatives.drop(1).map { it.text })
    }

    private fun levelOf(frame: AudioFrame): Float {
        val db = PcmMath.dbfs(PcmMath.rms(frame.samples))
        return min(1f, ((db + 60) / 50).toFloat().coerceAtLeast(0f))
    }

    companion object {
        const val THINKING = "یه لحظه فکر کنم."
        const val FOLLOW_UP_MS = 12_000L
        /** How long the conversation stays open after an answer. */
        const val CONVERSATION_MS = 25_000L
        /** Speech that began within this time after Alita stopped talking is treated as echo. */
        const val ECHO_GUARD_MS = 250L
        /**
         * «آلیتا» is rare, so a general Persian STT model may not have it in its vocabulary and
         * splits it into known words («الی تا»، «عالی تا»، «علیتا»). Matching therefore compares
         * 1–3 adjacent words glued together, after phonetic folding (ع/ا, ت/ط, ه/ح…).
         */
        private val WAKE_NAMES = listOf("آلیتا", "الیتا", "علیتا", "آلیته", "الیته")
        private const val WAKE_SIMILARITY = 0.72f
        private val YES = listOf("بله", "آره", "اره", "باشه", "حتما", "بفرست", "انجام بده", "درسته")
        private val NO = listOf("نه", "نخیر", "نمیخوام", "لغو", "بیخیال")
        private val YES_NO = Vocabulary((YES + NO).toSet())

        /** Returns the token range of the wake name within the first words, or null. */
        fun wakeNameSpan(text: String): IntRange? {
            val tokens = text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
            val keys = tokens.map { Text.key(it) }
            for (start in 0 until minOf(keys.size, 5)) {
                for (len in 3 downTo 1) {
                    if (start + len > keys.size) continue
                    val glued = keys.subList(start, start + len).joinToString("")
                    if (glued.length < 3) continue
                    if (WAKE_NAMES.any { Fuzzy.similarity(glued, it) >= WAKE_SIMILARITY }) return start until start + len
                }
            }
            return null
        }

        fun containsWakeName(text: String): Boolean = wakeNameSpan(text) != null

        /** «سلام آلیتا تلگرام رو باز کن» → «تلگرام رو باز کن» */
        fun stripWakeName(text: String): String {
            val span = wakeNameSpan(text) ?: return text.trim()
            val tokens = text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
            return tokens.drop(span.last + 1).joinToString(" ").trim().trimStart('،', ',', ' ')
        }
    }
}
