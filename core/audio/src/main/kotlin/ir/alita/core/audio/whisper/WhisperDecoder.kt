package ir.alita.core.audio.whisper

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ir.alita.core.audio.WhisperFeatures
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.util.Base64

/** Special token ids and shapes, from `whisper.json` written by tools/model-server/export_whisper.py. */
data class WhisperConfig(
    val sot: Long,
    val lang: Long,
    val transcribe: Long,
    val noTimestamps: Long,
    val eot: Int,
    val timestampBegin: Int,
    val suppress: IntArray,
    val beginSuppress: IntArray,
    val layers: Int,
    val heads: Int,
    val headDim: Int,
) {
    companion object {
        /** `whisper.json` is flat (ints and int arrays), so a regex reader is enough. */
        fun parse(json: String): WhisperConfig {
            fun int(k: String) = Regex("\"$k\"\\s*:\\s*(-?\\d+)").find(json)?.groupValues?.get(1)?.toInt()
                ?: throw IllegalArgumentException("whisper.json: $k")
            fun ints(k: String) = Regex("\"$k\"\\s*:\\s*\\[([^\\]]*)]").find(json)?.groupValues?.get(1)
                ?.split(',')?.mapNotNull { it.trim().toIntOrNull() }?.toIntArray() ?: IntArray(0)
            return WhisperConfig(
                sot = int("sot").toLong(), lang = int("lang").toLong(), transcribe = int("transcribe").toLong(),
                noTimestamps = int("notimestamps").toLong(), eot = int("eot"), timestampBegin = int("timestamp_begin"),
                suppress = ints("suppress"), beginSuppress = ints("begin_suppress"),
                layers = int("layers"), heads = int("heads"), headDim = int("head_dim"),
            )
        }
    }
}

data class WhisperResult(val text: String, val avgLogProb: Float, val tokens: Int)

/**
 * Offline Whisper (encoder + merged decoder with KV cache, int8 ONNX), greedy decoding forced to
 * Persian transcription without timestamps. Thread-confined: call [transcribe] from one thread.
 */
class WhisperDecoder(
    dir: File,
    threads: Int = 4,
    private val config: WhisperConfig = WhisperConfig.parse(File(dir, "whisper.json").readText()),
) : AutoCloseable {
    private val env = OrtEnvironment.getEnvironment()
    private val opts = OrtSession.SessionOptions().apply {
        setIntraOpNumThreads(threads)
        setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
    }
    private val encoder = env.createSession(File(dir, "encoder.onnx").absolutePath, opts)
    private val decoder = env.createSession(File(dir, "decoder.onnx").absolutePath, opts)
    private val features = WhisperFeatures(readFloats(File(dir, "mel_filters.bin")))
    private val tokenBytes: List<ByteArray> = File(dir, "tokens.txt").readLines().map { Base64.getDecoder().decode(it.trim()) }
    private val pastNames = decoder.inputNames.filter { it.startsWith("past_key_values") }
    private val outNames = decoder.outputNames.toList()

    fun transcribe(pcm16: ShortArray, maxTokens: Int = 96): WhisperResult {
        val mel = features.compute(pcm16)
        val melTensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(mel), longArrayOf(1, WhisperFeatures.MELS.toLong(), WhisperFeatures.FRAMES.toLong()))
        val encOut = melTensor.use { encoder.run(mapOf(encoder.inputNames.first() to it)) }
        val toClose = mutableListOf<AutoCloseable>(encOut)
        try {
            val hidden = encOut.get(0) as OnnxTensor
            val past = HashMap<String, OnnxTensor>()
            val empty = FloatBuffer.allocate(0)
            for (n in pastNames) {
                OnnxTensor.createTensor(env, empty, longArrayOf(1, config.heads.toLong(), 0, config.headDim.toLong())).also { past[n] = it; toClose += it }
            }
            var ids = longArrayOf(config.sot, config.lang, config.transcribe, config.noTimestamps)
            val out = ArrayList<Int>()
            var logProbSum = 0.0
            for (step in 0 until maxTokens) {
                val inputIds = OnnxTensor.createTensor(env, LongBuffer.wrap(ids), longArrayOf(1, ids.size.toLong()))
                val useCache = OnnxTensor.createTensor(env, booleanArrayOf(step > 0))
                val feeds = HashMap<String, OnnxTensor>(past)
                feeds["input_ids"] = inputIds
                feeds["encoder_hidden_states"] = hidden
                feeds["use_cache_branch"] = useCache
                val res = decoder.run(feeds)
                inputIds.close(); useCache.close()
                toClose += res

                val logits = (res.get(0) as OnnxTensor)
                val shape = logits.info.shape // [1, seq, vocab]
                val vocab = shape[2].toInt()
                val buf = logits.floatBuffer
                val row = FloatArray(vocab).also { buf.position(((shape[1] - 1) * vocab).toInt()); buf.get(it) }
                for (t in config.suppress) if (t < vocab) row[t] = Float.NEGATIVE_INFINITY
                for (t in config.timestampBegin until vocab) row[t] = Float.NEGATIVE_INFINITY
                if (step == 0) for (t in config.beginSuppress) if (t < vocab) row[t] = Float.NEGATIVE_INFINITY
                var best = 0
                for (t in 1 until vocab) if (row[t] > row[best]) best = t
                logProbSum += logSoftmaxAt(row, best)

                for (i in 1 until outNames.size) {
                    val key = outNames[i].replace("present", "past_key_values")
                    if (step > 0 && ".encoder." in key) continue // cross-attention cache stays from step 0
                    past[key] = res.get(i) as OnnxTensor
                }
                if (best == config.eot) break
                out += best
                val loop = repeatLength(out)
                if (loop > 0) { repeat(2 * loop) { out.removeAt(out.size - 1) }; break }
                ids = longArrayOf(best.toLong())
            }
            val text = decode(out)
            return WhisperResult(text, if (out.isEmpty()) -10f else (logProbSum / (out.size + 1)).toFloat(), out.size)
        } finally {
            toClose.asReversed().forEach { runCatching { it.close() } }
        }
    }

    fun decode(ids: List<Int>): String {
        val bytes = java.io.ByteArrayOutputStream()
        for (i in ids) tokenBytes.getOrNull(i)?.let(bytes::write)
        return bytes.toString(Charsets.UTF_8.name()).trim()
    }

    override fun close() {
        decoder.close(); encoder.close(); opts.close()
    }

    companion object {
        fun readFloats(f: File): FloatArray {
            val bb = ByteBuffer.wrap(f.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
            return FloatArray(bb.remaining() / 4) { bb.float }
        }

        private fun logSoftmaxAt(row: FloatArray, i: Int): Double {
            var max = Float.NEGATIVE_INFINITY
            for (v in row) if (v > max) max = v
            var sum = 0.0
            for (v in row) if (v != Float.NEGATIVE_INFINITY) sum += Math.exp((v - max).toDouble())
            return (row[i] - max) - Math.log(sum)
        }

        /**
         * Greedy decoding can loop («بله بله بله …»). Returns the length of a block repeated three
         * times at the end (one copy is kept), or 0.
         */
        internal fun repeatLength(t: List<Int>): Int {
            for (n in 1..8) {
                if (t.size < n * 3) break
                val a = t.subList(t.size - n, t.size)
                if (a == t.subList(t.size - 2 * n, t.size - n) && a == t.subList(t.size - 3 * n, t.size - 2 * n)) return n
            }
            return 0
        }
    }
}
