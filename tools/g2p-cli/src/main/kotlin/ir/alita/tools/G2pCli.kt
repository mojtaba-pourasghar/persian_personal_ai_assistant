package ir.alita.tools

import ir.alita.tts.PersianG2P
import ir.alita.tts.TtsTextNormalizer
import java.io.File
import java.util.zip.GZIPInputStream
import kotlin.system.exitProcess

/**
 * Converts a TTS dataset transcript (LJSpeech format: `id|text` per line) into Alita phonemes
 * (`id|phonemes`) using EXACTLY the same normalizer and G2P as the app, so the trained voice
 * and the on-device front-end agree symbol for symbol.
 *
 * Usage: g2p-cli <metadata.csv> <out.csv> [lexicon.tsv[.gz]]
 */
fun main(args: Array<String>) {
    if (args.size < 2) {
        System.err.println("usage: g2p-cli <metadata.csv> <out.csv> [lexicon.tsv[.gz]]")
        exitProcess(2)
    }
    val lexicon = args.getOrNull(2)?.let { path ->
        val f = File(path)
        val input = if (f.name.endsWith(".gz")) GZIPInputStream(f.inputStream()) else f.inputStream()
        input.bufferedReader().useLines { lines ->
            lines.mapNotNull { l -> l.indexOf('\t').takeIf { it > 0 }?.let { l.substring(0, it) to l.substring(it + 1).trim() } }.toMap()
        }
    } ?: emptyMap()
    val g2p = PersianG2P(lexicon)
    var n = 0
    val symbols = sortedSetOf<Char>()
    File(args[1]).bufferedWriter().use { out ->
        File(args[0]).bufferedReader().useLines { lines ->
            for (line in lines) {
                val sep = line.indexOf('|')
                if (sep <= 0) continue
                val id = line.substring(0, sep)
                val text = line.substring(line.lastIndexOf('|') + 1)
                val phonemes = g2p.phonemize(TtsTextNormalizer.normalize(text))
                if (phonemes.isBlank()) continue
                symbols.addAll(phonemes.toSet())
                out.write("$id|$phonemes\n")
                n++
            }
        }
    }
    System.err.println("$n utterances written. Symbol set (${symbols.size}): ${symbols.joinToString("")}")
}
