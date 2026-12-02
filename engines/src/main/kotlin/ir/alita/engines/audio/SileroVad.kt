package ir.alita.engines.audio

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ir.alita.core.domain.audio.AudioFrame
import ir.alita.core.domain.audio.VadDecision
import ir.alita.core.domain.audio.VoiceActivityDetector
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer

/**
 * Silero VAD (MIT) through ONNX Runtime. Supports the v5 (`state`) and v4 (`h`/`c`) exports.
 * Processes 512-sample windows (32 ms) and applies hysteresis + hangover.
 */
class SileroVad(model: File) : VoiceActivityDetector, AutoCloseable {
    private val env = OrtEnvironment.getEnvironment()
    private val session = env.createSession(model.absolutePath, OrtSession.SessionOptions().apply { setIntraOpNumThreads(1) })
    private val v5 = "state" in session.inputNames
    private var state = FloatArray(2 * 1 * 128)
    private var h = FloatArray(2 * 1 * 64)
    private var c = FloatArray(2 * 1 * 64)
    private val window = FloatArray(512)
    /** Silero v5+ expects the last 64 samples of the previous window in front of the new one. */
    private val context = FloatArray(64)
    private var filled = 0
    private var speech = false
    private var hangover = 0
    private var lastProb = 0f
    private var startProb = 0.5f
    private var stopProb = 0.35f

    override fun setSensitivity(value: Float) {
        val s = value.coerceIn(0f, 1f)
        startProb = 0.6f - 0.35f * s  // 0.6 … 0.25
        stopProb = (startProb - 0.15f).coerceAtLeast(0.1f)
    }

    override fun process(frame: AudioFrame): VadDecision {
        for (s in frame.samples) {
            window[filled++] = s / 32768f
            if (filled == window.size) {
                lastProb = infer()
                filled = 0
                if (lastProb > startProb) { speech = true; hangover = 8 }
                else if (lastProb < stopProb) { if (hangover > 0) hangover-- else speech = false }
            }
        }
        return VadDecision(speech, lastProb)
    }

    private fun infer(): Float {
        val data = if (v5) FloatArray(context.size + window.size).also {
            System.arraycopy(context, 0, it, 0, context.size)
            System.arraycopy(window, 0, it, context.size, window.size)
        } else window
        System.arraycopy(window, window.size - context.size, context, 0, context.size)
        val input = OnnxTensor.createTensor(env, FloatBuffer.wrap(data), longArrayOf(1, data.size.toLong()))
        val sr = OnnxTensor.createTensor(env, LongBuffer.wrap(longArrayOf(16000)), longArrayOf(1))
        val inputs = if (v5) {
            mapOf("input" to input, "sr" to OnnxTensor.createTensor(env, LongBuffer.wrap(longArrayOf(16000)), longArrayOf()),
                "state" to OnnxTensor.createTensor(env, FloatBuffer.wrap(state), longArrayOf(2, 1, 128)))
        } else {
            mapOf("input" to input, "sr" to sr,
                "h" to OnnxTensor.createTensor(env, FloatBuffer.wrap(h), longArrayOf(2, 1, 64)),
                "c" to OnnxTensor.createTensor(env, FloatBuffer.wrap(c), longArrayOf(2, 1, 64)))
        }
        try {
            session.run(inputs).use { out ->
                @Suppress("UNCHECKED_CAST")
                val prob = (out[0].value as Array<FloatArray>)[0][0]
                if (v5) {
                    state = flatten(out[1].value)
                } else {
                    h = flatten(out[1].value); c = flatten(out[2].value)
                }
                return prob
            }
        } finally {
            inputs.values.forEach { it.close() }
            sr.close()
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun flatten(v: Any): FloatArray = (v as Array<Array<FloatArray>>).flatMap { a -> a.flatMap { it.asList() } }.toFloatArray()

    override fun reset() {
        state.fill(0f); h.fill(0f); c.fill(0f); context.fill(0f); filled = 0; speech = false; hangover = 0
    }

    override fun close() = session.close()
}
