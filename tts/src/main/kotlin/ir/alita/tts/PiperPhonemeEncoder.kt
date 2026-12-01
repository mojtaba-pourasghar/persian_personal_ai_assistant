package ir.alita.tts

/**
 * Encodes a phoneme string into Piper/VITS input ids using the model's `phoneme_id_map`
 * (from `<voice>.onnx.json`). Piper convention: BOS «^», each phoneme followed by PAD «_»,
 * EOS «$». Symbols missing from the map are skipped and reported.
 */
class PiperPhonemeEncoder(private val idMap: Map<String, List<Long>>) {
    data class Encoded(val ids: LongArray, val unknown: Set<String>)

    fun encode(phonemes: String): Encoded {
        val ids = ArrayList<Long>(phonemes.length * 2 + 4)
        val unknown = linkedSetOf<String>()
        fun add(sym: String) = idMap[sym]?.let { ids.addAll(it); true } ?: false
        val pad = idMap[PAD]
        add(BOS)
        pad?.let { ids.addAll(it) }
        for (ch in phonemes) {
            val sym = ch.toString()
            if (add(sym)) pad?.let { ids.addAll(it) } else unknown += sym
        }
        add(EOS)
        return Encoded(ids.toLongArray(), unknown)
    }

    companion object {
        const val BOS = "^"
        const val EOS = "$"
        const val PAD = "_"

        /** Parses the `phoneme_id_map` object out of a Piper JSON config without a JSON library. */
        fun parseIdMap(json: String): Map<String, List<Long>> {
            val start = json.indexOf("\"phoneme_id_map\"")
            require(start >= 0) { "phoneme_id_map not found" }
            val open = json.indexOf('{', start)
            var depth = 0
            var end = open
            for (i in open until json.length) {
                when (json[i]) { '{' -> depth++; '}' -> { depth--; if (depth == 0) { end = i; break } } }
            }
            val body = json.substring(open + 1, end)
            val entry = Regex("\"((?:\\\\.|[^\"\\\\])*)\"\\s*:\\s*\\[([^\\]]*)]")
            return entry.findAll(body).associate { m ->
                unescape(m.groupValues[1]) to m.groupValues[2].split(',').mapNotNull { it.trim().toLongOrNull() }
            }
        }

        fun parseNumber(json: String, key: String, default: Double): Double =
            Regex("\"$key\"\\s*:\\s*(-?[0-9.]+)").find(json)?.groupValues?.get(1)?.toDoubleOrNull() ?: default

        private fun unescape(s: String): String {
            val sb = StringBuilder()
            var i = 0
            while (i < s.length) {
                if (s[i] == '\\' && i + 1 < s.length) {
                    when (s[i + 1]) {
                        'u' -> { sb.append(s.substring(i + 2, i + 6).toInt(16).toChar()); i += 6; continue }
                        'n' -> sb.append('\n'); 't' -> sb.append('\t'); else -> sb.append(s[i + 1])
                    }
                    i += 2
                } else { sb.append(s[i]); i++ }
            }
            return sb.toString()
        }
    }
}
