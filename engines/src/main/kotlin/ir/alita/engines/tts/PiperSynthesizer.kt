package ir.alita.engines.tts

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ir.alita.core.domain.speech.SpeechOptions
import ir.alita.core.domain.speech.SpeechSynthesizer
import ir.alita.tts.PersianG2P
import ir.alita.tts.PiperPhonemeEncoder
import ir.alita.tts.TtsTextNormalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer

/**
 * Alita's own offline Persian voice: a Piper/VITS ONNX model trained with Alita's G2P (see
 * docs/TTS_AND_DIACRITIZATION.md and tools/tts-training). Text → normalizer → G2P (personal
 * dictionary + lexicon + diacritics) → phoneme ids → VITS → AudioTrack. Synthesis is done
 * sentence by sentence so speech starts quickly and can be interrupted at any time.
 */
class PiperSynthesizer(
    modelDir: File,
    private val lexicon: () -> Map<String, String>,
    private val personal: suspend () -> Map<String, String>,
) : SpeechSynthesizer, AutoCloseable {
    private val onnx = modelDir.walkTopDown().first { it.name.endsWith(".onnx") }
    private val config = File(onnx.path + ".json").takeIf { it.exists() } ?: modelDir.walkTopDown().first { it.name.endsWith(".onnx.json") || it.name == "config.json" }
    private val json = config.readText()
    private val encoder = PiperPhonemeEncoder(PiperPhonemeEncoder.parseIdMap(json))
    private val sampleRate = PiperPhonemeEncoder.parseNumber(json, "sample_rate", 22050.0).toInt()
    private val noiseScale = PiperPhonemeEncoder.parseNumber(json, "noise_scale", 0.667).toFloat()
    private val lengthScale = PiperPhonemeEncoder.parseNumber(json, "length_scale", 1.0).toFloat()
    private val noiseW = PiperPhonemeEncoder.parseNumber(json, "noise_w", 0.8).toFloat()
    private val env = OrtEnvironment.getEnvironment()
    private val session = env.createSession(onnx.absolutePath, OrtSession.SessionOptions().apply { setIntraOpNumThreads(2) })
    private val player = PcmPlayer()
    @Volatile private var cancelled = false

    override val engineName = "صدای آلیتا (${modelDir.name})"

    fun synthesize(phonemes: String, rate: Float): FloatArray {
        val ids = encoder.encode(phonemes).ids
        val inputs = mutableMapOf(
            "input" to OnnxTensor.createTensor(env, LongBuffer.wrap(ids), longArrayOf(1, ids.size.toLong())),
            "input_lengths" to OnnxTensor.createTensor(env, LongBuffer.wrap(longArrayOf(ids.size.toLong())), longArrayOf(1)),
            "scales" to OnnxTensor.createTensor(env, FloatBuffer.wrap(floatArrayOf(noiseScale, lengthScale / rate.coerceIn(0.5f, 2f), noiseW)), longArrayOf(3)),
        )
        if ("sid" in session.inputNames) inputs["sid"] = OnnxTensor.createTensor(env, LongBuffer.wrap(longArrayOf(0)), longArrayOf(1))
        try {
            session.run(inputs).use { out ->
                @Suppress("UNCHECKED_CAST")
                return (out[0].value as Array<Array<Array<FloatArray>>>)[0][0][0]
            }
        } finally {
            inputs.values.forEach { it.close() }
        }
    }

    override suspend fun speak(text: String, options: SpeechOptions) {
        cancelled = false
        val g2p = PersianG2P(lexicon(), personal())
        for (sentence in TtsTextNormalizer.sentences(TtsTextNormalizer.normalize(text))) {
            if (cancelled) break
            val audio = withContext(Dispatchers.Default) { synthesize(g2p.phonemize(sentence), options.rate) }
            if (cancelled) break
            player.play(audio, sampleRate, options.volume)
        }
    }

    override fun stop() {
        cancelled = true
        player.stop()
    }

    override fun close() = session.close()
}
