package ir.alita.engines.tts

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Streams synthesized PCM through AudioTrack with the «assistant» audio usage. */
class PcmPlayer {
    @Volatile private var track: AudioTrack? = null
    @Volatile private var stopped = false

    suspend fun play(samples: FloatArray, sampleRate: Int, volume: Float) = withContext(Dispatchers.IO) {
        stopped = false
        val pcm = ShortArray(samples.size) { (samples[it].coerceIn(-1f, 1f) * 32767).toInt().toShort() }
        val min = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val t = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(sampleRate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
            .setBufferSizeInBytes(maxOf(min, sampleRate / 5 * 2))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        track = t
        try {
            t.setVolume(volume.coerceIn(0f, 1f))
            t.play()
            var off = 0
            val chunk = sampleRate / 10
            while (off < pcm.size && !stopped) {
                currentCoroutineContext().ensureActive()
                val n = t.write(pcm, off, minOf(chunk, pcm.size - off))
                if (n <= 0) break
                off += n
            }
            if (!stopped) {
                // wait for the tail to drain
                val total = pcm.size
                while (!stopped && t.playbackHeadPosition < total) { Thread.sleep(20) }
            }
        } finally {
            runCatching { t.stop() }
            t.release()
            track = null
        }
    }

    fun stop() {
        stopped = true
        runCatching { track?.pause(); track?.flush() }
    }
}
