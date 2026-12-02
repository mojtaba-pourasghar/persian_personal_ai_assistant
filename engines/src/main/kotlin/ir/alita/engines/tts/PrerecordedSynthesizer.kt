package ir.alita.engines.tts

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import ir.alita.core.domain.speech.SpeechOptions
import ir.alita.core.domain.speech.SpeechSynthesizer
import ir.alita.tts.PhraseIndex
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Plays the pre-recorded female voice (assets/voice) for Alita's fixed sentences and hands
 * everything else to [fallback] (Piper model or the device voice), sentence by sentence.
 * Works fully offline and starts instantly. With no pack installed it is a pure pass-through.
 */
class PrerecordedSynthesizer(
    private val context: Context,
    private val index: PhraseIndex,
    private val fallback: SpeechSynthesizer?,
) : SpeechSynthesizer {
    override val engineName: String =
        "صدای ضبط‌شده (${index.size} جمله)" + (fallback?.let { " + ${it.engineName}" } ?: "")

    @Volatile private var player: MediaPlayer? = null
    @Volatile private var cancelled = false

    override suspend fun speak(text: String, options: SpeechOptions) {
        cancelled = false
        for (piece in index.plan(text)) {
            if (cancelled) return
            when (piece) {
                is PhraseIndex.Piece.Clip -> playClip(piece.file, options)
                is PhraseIndex.Piece.Live -> fallback?.speak(piece.text, options)
            }
        }
    }

    private suspend fun playClip(file: String, options: SpeechOptions) = suspendCancellableCoroutine { cont ->
        val mp = MediaPlayer()
        player = mp
        fun done() { runCatching { mp.release() }; if (player === mp) player = null; if (cont.isActive) cont.resume(Unit) }
        try {
            context.assets.openFd("voice/$file").use { fd -> mp.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length) }
            mp.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            mp.setVolume(options.volume, options.volume)
            mp.setOnCompletionListener { done() }
            mp.setOnErrorListener { _, _, _ -> done(); true }
            mp.prepare()
            mp.start()
        } catch (e: Exception) {
            done()
        }
        cont.invokeOnCancellation { runCatching { mp.stop() }; runCatching { mp.release() } }
    }

    override fun stop() {
        cancelled = true
        runCatching { player?.stop() }
        fallback?.stop()
    }

    companion object {
        fun loadIndex(context: Context): PhraseIndex = runCatching {
            PhraseIndex.parse(context.assets.open("voice/index.tsv").bufferedReader().use { it.readText() })
        }.getOrDefault(PhraseIndex(emptyMap()))
    }
}
