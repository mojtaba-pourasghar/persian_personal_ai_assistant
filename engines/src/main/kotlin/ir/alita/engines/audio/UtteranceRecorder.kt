package ir.alita.engines.audio

import ir.alita.core.audio.EnergyVad
import ir.alita.core.audio.PcmMath
import ir.alita.core.audio.SpeechSegmenter
import ir.alita.core.domain.audio.AudioClip
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/**
 * Records one utterance (start → end of speech) for enrollment, wake-word training and
 * evaluation trials. Audio stays in memory only; nothing is written to disk.
 */
class UtteranceRecorder @Inject constructor(private val capture: AndroidAudioCapture) {

    suspend fun record(
        maxMillis: Long = 8_000,
        endSilenceMs: Int = 900,
        onLevel: (Float) -> Unit = {},
    ): AudioClip? {
        capture.start()
        try {
            val vad = EnergyVad()
            val segmenter = SpeechSegmenter(preRollMs = 400, endSilenceMs = endSilenceMs, minSpeechMs = 300, maxSegmentMs = maxMillis.toInt())
            val result = Channel<AudioClip>(1)
            return withTimeoutOrNull(maxMillis + 3_000) {
                coroutineScope {
                    val job = launch {
                        capture.frames().collect { f ->
                            val db = PcmMath.dbfs(PcmMath.rms(f.samples))
                            onLevel(((db + 60) / 50).toFloat().coerceIn(0f, 1f))
                            val ev = segmenter.process(f, vad.process(f))
                            if (ev is SpeechSegmenter.Event.SegmentEnded) result.trySend(ev.clip)
                        }
                    }
                    val clip = result.receive()
                    job.cancel()
                    clip
                }
            }
        } finally {
            onLevel(0f)
            capture.stop()
        }
    }
}
