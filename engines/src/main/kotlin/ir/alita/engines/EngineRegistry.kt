package ir.alita.engines

import android.content.Context
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import dagger.hilt.android.qualifiers.ApplicationContext
import ir.alita.assistant.EngineProvider
import ir.alita.assistant.EngineSet
import ir.alita.core.audio.DigitalAgc
import ir.alita.core.audio.EnergyVad
import ir.alita.core.audio.PreprocessorChain
import ir.alita.core.audio.SpectralNoiseSuppressor
import ir.alita.core.common.TimeProvider
import ir.alita.core.data.dao.LearningDao
import ir.alita.core.data.dao.VoiceProfileDao
import ir.alita.core.domain.audio.AudioPreprocessor
import ir.alita.core.domain.settings.AssistantSettings
import ir.alita.core.domain.settings.NoiseEngine
import ir.alita.core.domain.settings.SettingsRepository
import ir.alita.core.domain.speech.SpeechSynthesizer
import ir.alita.engines.audio.AndroidAudioCapture
import ir.alita.engines.audio.SileroVad
import ir.alita.engines.models.ModelKind
import ir.alita.engines.models.ModelManager
import ir.alita.engines.speaker.OnnxSpeakerVerifier
import ir.alita.engines.stt.HybridSpeechRecognizer
import ir.alita.engines.stt.VoskSpeechRecognizer
import ir.alita.engines.stt.WhisperSpeechRecognizer
import ir.alita.engines.tts.PiperSynthesizer
import ir.alita.engines.tts.PrerecordedSynthesizer
import ir.alita.engines.tts.SystemSynthesizer
import ir.alita.engines.wake.PersonalWakeWordDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.GZIPInputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Builds the live engine set from what is actually installed: downloaded models, the owner's
 * voice profile and wake-phrase recordings, and the user's audio settings. Heavy models are
 * loaded once and reused; [reload] is called after downloads/enrollment/settings changes.
 */
@Singleton
class EngineRegistry @Inject constructor(
    @ApplicationContext private val context: Context,
    private val models: ModelManager,
    private val capture: AndroidAudioCapture,
    private val wake: PersonalWakeWordDetector,
    private val voiceDao: VoiceProfileDao,
    private val learningDao: LearningDao,
    private val settings: SettingsRepository,
    private val time: TimeProvider,
) : EngineProvider {
    private val mutex = Mutex()
    private val _engines = MutableStateFlow(EngineSet(capture = capture, vad = EnergyVad()))
    val live: StateFlow<EngineSet> = _engines

    private var sttDir: String? = null
    private var stt: VoskSpeechRecognizer? = null
    private var whisperDir: String? = null
    private var whisper: WhisperSpeechRecognizer? = null
    private var speakerPath: String? = null
    private var speaker: OnnxSpeakerVerifier? = null
    private var ttsPath: String? = null
    private var tts: SpeechSynthesizer? = null
    private var lexicon: Map<String, String> = emptyMap()
    @Volatile private var speakerThreshold = 0.5f

    /** Errors while loading a model (shown in the models screen, never hidden). */
    val loadErrors = MutableStateFlow<Map<ModelKind, String>>(emptyMap())

    override fun engines(): EngineSet = _engines.value

    fun speakerVerifier(): OnnxSpeakerVerifier? = speaker

    suspend fun reload() = mutex.withLock {
        withContext(Dispatchers.IO) {
            models.loadInstalled()
            val s = settings.settings.first()
            speakerThreshold = s.speakerThreshold
            wake.sensitivity = s.wakeSensitivity
            wake.load()
            val errors = mutableMapOf<ModelKind, String>()

            fun <T> attempt(kind: ModelKind, block: () -> T): T? = try {
                block()
            } catch (e: Throwable) {
                errors[kind] = e.message ?: e.javaClass.simpleName
                null
            }

            val sttPath = models.installedPath(ModelKind.STT)
            if (sttPath?.absolutePath != sttDir) {
                stt?.close(); stt = null
                stt = sttPath?.let { attempt(ModelKind.STT) { VoskSpeechRecognizer(it) } }
                sttDir = sttPath?.absolutePath
            }
            val whisperPath = models.installedPath(ModelKind.WHISPER)
            if (whisperPath?.absolutePath != whisperDir) {
                whisper?.close(); whisper = null
                whisper = whisperPath?.let { attempt(ModelKind.WHISPER) { WhisperSpeechRecognizer(it) } }
                whisperDir = whisperPath?.absolutePath
            }

            val spk = models.installedPath(ModelKind.SPEAKER)
            if (spk?.absolutePath != speakerPath) {
                speaker?.close(); speaker = null
                speaker = spk?.let { f ->
                    val file = if (f.isDirectory) f.walkTopDown().first { it.name.endsWith(".onnx") } else f
                    attempt(ModelKind.SPEAKER) { OnnxSpeakerVerifier(file, "${f.parentFile?.parentFile?.name}:${f.parentFile?.name}", models.installedOptions(ModelKind.SPEAKER), voiceDao, time) { speakerThreshold } }
                }
                speakerPath = spk?.absolutePath
            }
            speaker?.load()

            lexicon = models.installedPath(ModelKind.LEXICON)?.let { f -> attempt(ModelKind.LEXICON) { loadLexicon(f) } } ?: emptyMap()

            val ttsDir = models.installedPath(ModelKind.TTS)
            if (ttsDir?.absolutePath != ttsPath || tts == null) {
                (tts as? AutoCloseable)?.close()
                val live = ttsDir?.let { d -> attempt(ModelKind.TTS) { PiperSynthesizer(d, { lexicon }, ::personalPronunciations) } }
                    ?: SystemSynthesizer.create(context)
                // Pre-recorded female voice for fixed sentences, live engine for the rest.
                val pack = PrerecordedSynthesizer.loadIndex(context)
                tts = if (pack.isEmpty) live else PrerecordedSynthesizer(context, pack, live)
                ttsPath = ttsDir?.absolutePath
            }

            val vadFile = models.installedPath(ModelKind.VAD)
            val vad = vadFile?.let { f -> attempt(ModelKind.VAD) { SileroVad(if (f.isDirectory) f.walkTopDown().first { it.name.endsWith(".onnx") } else f) } } ?: EnergyVad()

            loadErrors.value = errors
            _engines.value = EngineSet(
                capture = capture,
                preprocessor = preprocessor(s),
                vad = vad,
                wakeWord = wake,
                speaker = speaker,
                stt = stt?.let { HybridSpeechRecognizer(it, whisper) },
                tts = tts,
            )
        }
    }

    /** Software DSP only where the hardware path is unavailable or the user chose software. */
    private fun preprocessor(s: AssistantSettings): AudioPreprocessor? {
        val stages = mutableListOf<AudioPreprocessor>()
        // Phone noise suppressors are often weak or absent, so Alita's own spectral suppressor
        // always runs when noise removal is on. Level control is done afterwards by the
        // runtime's speech-following boost (it adapts to the owner's loud or quiet voice).
        if (s.noiseSuppression) stages += SpectralNoiseSuppressor()
        return if (stages.isEmpty()) null else PreprocessorChain(stages)
    }

    private suspend fun personalPronunciations(): Map<String, String> =
        learningDao.pronunciationList().associate { it.word to it.pronunciation }

    /** TSV lexicon: word<TAB>phonemes (phonemes in Alita's alphabet). */
    private fun loadLexicon(f: File): Map<String, String> {
        val file = if (f.isDirectory) f.walkTopDown().first { it.isFile } else f
        val stream = if (file.name.endsWith(".gz")) GZIPInputStream(file.inputStream()) else file.inputStream()
        return stream.bufferedReader().useLines { lines ->
            lines.mapNotNull { line ->
                val i = line.indexOf('\t')
                if (i <= 0) null else line.substring(0, i) to line.substring(i + 1).trim()
            }.toMap()
        }
    }
}
