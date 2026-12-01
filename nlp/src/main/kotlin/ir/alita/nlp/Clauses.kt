package ir.alita.nlp

import ir.alita.core.common.PersianTextNormalizer

/** A token that keeps both the display form (raw) and the matching form (key). */
data class Token(val raw: String, val key: String) {
    val isSeparator: Boolean get() = key.isEmpty() && raw.any { it in SEPARATORS }

    companion object {
        const val SEPARATORS = "،,؛;.!?؟"
    }
}

class Clause(val tokens: List<Token>) {
    val keys: List<String> = tokens.mapNotNull { it.key.takeIf(String::isNotEmpty) }
    val key: String = keys.joinToString(" ")
    val raw: String = tokens.joinToString(" ") { it.raw }.trim()

    /** Raw text after the first token whose key matches [marker] (e.g. message body after «بگو»). */
    fun rawAfter(vararg markers: String): String? {
        val idx = tokens.indexOfFirst { t -> markers.any { t.key == it } }
        if (idx < 0) return null
        return tokens.drop(idx + 1).filterNot { it.isSeparator }.joinToString(" ") { it.raw }.trim().ifEmpty { null }
    }

    fun rawBetween(start: Int, endExclusive: Int): String =
        tokens.subList(start, endExclusive).filterNot { it.isSeparator }.joinToString(" ") { it.raw }.trim()

    override fun toString() = raw
}

object Tokenizer {
    fun tokenize(text: String): List<Token> {
        val normalized = PersianTextNormalizer.normalize(text)
        val spaced = buildString {
            for (c in normalized) {
                if (c in Token.SEPARATORS) append(' ').append(c).append(' ') else append(c)
            }
        }
        return spaced.split(' ').filter { it.isNotBlank() }.map { Token(it, Text.key(it)) }
    }
}

/**
 * Splits «مرورگر رو باز کن، سایت گوگل رو بیار و عبارت X رو جستجو کن» into three clauses.
 * A split only happens when both sides contain an action verb, and never inside the body of a
 * message being dictated («بهش بگو فردا میام و زنگ می‌زنم» stays one clause).
 */
object ClauseSplitter {
    private val connectorWords = setOf("و", "بعد", "بعدش", "سپس", "اول", "بعدشم", "آخرش", "درنهایت")
    private val dictationMarkers = setOf("بگو", "بنویس", "که", "بفرست", "بفرستش")

    fun split(tokens: List<Token>): List<Clause> {
        val clauses = mutableListOf<Clause>()
        var start = 0
        var i = 0
        while (i < tokens.size) {
            val t = tokens[i]
            val isSep = t.isSeparator || t.key in connectorWords
            if (isSep && i > start) {
                val left = tokens.subList(start, i)
                val leftKey = left.joinToString(" ") { it.key }
                // next non-connector position
                var j = i
                while (j < tokens.size && (tokens[j].isSeparator || tokens[j].key in connectorWords)) j++
                val right = tokens.subList(j, tokens.size)
                val rightKey = right.joinToString(" ") { it.key }
                val dictating = left.any { it.key in dictationMarkers } && left.indexOfLast { it.key in dictationMarkers } < left.size
                if (!dictating && Text.hasVerb(leftKey) && Text.hasVerb(rightKey) && endsWithVerb(leftKey)) {
                    clauses += Clause(left)
                    start = j
                    i = j
                    continue
                }
            }
            i++
        }
        val tail = tokens.subList(start, tokens.size).dropWhile { it.isSeparator || it.key in connectorWords }
        if (tail.isNotEmpty()) clauses += Clause(tail)
        return clauses.ifEmpty { listOf(Clause(tokens)) }
    }

    /** Persian is verb-final: a finished command clause ends with its verb. */
    private fun endsWithVerb(key: String): Boolean {
        val trimmed = key.trim()
        return Text.VERB_MARKERS.any { trimmed.endsWith(it) } ||
            Regex("(کن|بکن|کنی|بزن|بگیر|بده|بیار|برو|بخون|ببند|بفرست|بگرد|بذار|کنید|بشه|بنداز)$").containsMatchIn(trimmed)
    }
}
