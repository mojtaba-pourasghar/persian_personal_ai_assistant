package ir.aria.assistant

import ir.aria.core.audio.PcmMath
import ir.aria.core.audio.SpeechSegmenter
import ir.aria.core.domain.assistant.AssistantEvent
import ir.aria.core.domain.audio.AudioClip
import ir.aria.core.domain.audio.AudioFrame
import ir.aria.core.domain.audio.AudioFormatSpec
import ir.aria.core.domain.audio.CaptureStatus
import ir.aria.core.domain.audio.VerificationResult
import ir.aria.core.domain.nlp.Intent
import ir.aria.core.domain.nlp.Utterance
import ir.aria.core.domain.settings.AssistantSettings
import ir.aria.core.domain.settings.UnknownSpeakerBehavior
import ir.aria.core.domain.speech.RecognitionEvent
import ir.aria.core.domain.speech.RecognitionMode
import ir.aria.core.domain.speech.SpeechOptions
import ir.aria.core.domain.speech.Vocabulary
import ir.aria.nlp.Fuzzy
import ir.aria.nlp.Text
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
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
    private var pendingAnswer: CompletableDeferred<AudioClip>? = null
    private lateinit var settingsProvider: suspend () -> AssistantSettings
    private lateinit var scope: CoroutineScope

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
        val segments = Channel<AudioClip>(capacity = 4)
        job = scope.launch {
            launch { for (clip in segments) safely { onSegment(clip) } }
            val segmenter = SpeechSegmenter(endSilenceMs = 700)
            capture.start()
            manager.dispatch(AssistantEvent.EnginesReady)
            try {
                capture.frames().collect { raw ->
                    if (capture.status.value is CaptureStatus.Silenced) return@collect
                    val frame = engines.preprocessor?.process(raw) ?: raw
                    manager.audioLevel.value = levelOf(frame)
                    val vad = engines.vad!!.process(frame)
                    when (val ev = segmenter.process(frame, vad)) {
                        is SpeechSegmenter.Event.SegmentEnded -> {
                            val waiter = pendingAnswer
                            if (waiter != null) waiter.complete(ev.clip) else segments.trySend(ev.clip)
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

    private suspend fun onSegment(clip: AudioClip) {
        if (paused) return
        val engines = manager.engines
        val settings = settingsProvider()

        if (speaking) {
            // Barge-in: only the verified owner saying the wake phrase interrupts the TTS.
            // (The assistant's own voice never passes speaker verification.)
            if (engines.wakeWord?.detect(clip)?.detected == true &&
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
            if (!verified) return // someone else talking during the window: ignore
            handleCommand(clip, verified, settings, stripWake = false)
            return
        }
        if (mode == Mode.COMMAND) {
            mode = Mode.WAKE
            manager.dispatch(AssistantEvent.Cancel)
        }

        // ---- wake word stage ----
        val wake = engines.wakeWord ?: return
        if (!wake.detect(clip).detected) return
        manager.dispatch(AssistantEvent.WakeWordDetected)

        // Stage 2: the recognizer must also hear «آریا» (cuts DTW false alarms).
        val heard = recognize(clip, RecognitionMode.DICTATION)
        if (heard != null && !containsWakeName(heard.text)) {
            manager.dispatch(AssistantEvent.Cancel)
            return
        }

        // Stage 3: speaker verification on the same audio.
        manager.dispatch(AssistantEvent.VerificationStarted)
        when (engines.speaker?.verify(clip)) {
            is VerificationResult.Accepted -> manager.dispatch(AssistantEvent.SpeakerAccepted)
            else -> {
                manager.dispatch(AssistantEvent.SpeakerRejected)
                if (settings.unknownSpeakerBehavior == UnknownSpeakerBehavior.SHORT_REPLY) say(ResponseComposer.UNKNOWN_SPEAKER, settings)
                return
            }
        }

        // «سلام آریا، تلگرام رو باز کن» in one breath
        val rest = heard?.let { stripWakeName(it.text) }.orEmpty()
        if (rest.isNotBlank()) {
            process(Utterance(rest, heard!!.alternatives.map(::stripWakeName)), verified = true, settings = settings)
        } else {
            startCommandWindow(verified = true)
            say(ResponseComposer.LISTENING, settings)
            manager.dispatch(AssistantEvent.PushToTalk)
        }
    }

    private fun startCommandWindow(verified: Boolean) {
        mode = Mode.COMMAND
        commandVerified = verified
        commandDeadline = System.currentTimeMillis() + FOLLOW_UP_MS
    }

    private suspend fun handleCommand(clip: AudioClip, verified: Boolean, settings: AssistantSettings, stripWake: Boolean) {
        val utterance = recognize(clip, RecognitionMode.DICTATION)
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
        val turn = dialogue.handle(utterance, verified, settings.shortReplies, settings.mediumRiskNeedsSpokenConfirm) { i, count, step ->
            manager.dispatch(AssistantEvent.StepStarted(step.action.label + (step.targetLabel?.let { " — $it" } ?: ""), i + 1, count))
        }
        say(turn.reply, settings)
        if (turn.expectsReply || turn.intent == Intent.LISTEN) {
            startCommandWindow(verified)
            manager.dispatch(AssistantEvent.PushToTalk)
        }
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
        const val FOLLOW_UP_MS = 8_000L
        private val WAKE_NAMES = listOf("آریا", "اریا")
        private val YES = listOf("بله", "آره", "اره", "باشه", "حتما", "بفرست", "انجام بده", "درسته")
        private val NO = listOf("نه", "نخیر", "نمیخوام", "لغو", "بیخیال")
        private val YES_NO = Vocabulary((YES + NO).toSet())

        fun containsWakeName(text: String): Boolean =
            Text.tokens(Text.key(text)).any { tok -> WAKE_NAMES.any { Fuzzy.similarity(tok, it) >= 0.75f } }

        /** «سلام آریا تلگرام رو باز کن» → «تلگرام رو باز کن» */
        fun stripWakeName(text: String): String {
            val tokens = text.trim().split(Regex("\\s+"))
            val idx = tokens.take(4).indexOfFirst { tok -> WAKE_NAMES.any { Fuzzy.similarity(Text.key(tok), it) >= 0.75f } }
            if (idx < 0) return text.trim()
            return tokens.drop(idx + 1).joinToString(" ").trim().trimStart('،', ',', ' ')
        }
    }
}
