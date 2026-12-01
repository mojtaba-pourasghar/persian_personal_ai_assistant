package ir.alita.nlp

/**
 * Persian-aware fuzzy matching. Letters that sound the same in Persian are folded into one
 * class before computing a normalized Levenshtein similarity, so STT spelling variants
 * («ذهرا»/«زهرا»، «صالحی»/«سالحی») still match.
 */
object Fuzzy {
    private val phoneticClasses: Map<Char, Char> = buildMap {
        "زذضظ".forEach { put(it, 'ز') }
        "سصث".forEach { put(it, 'س') }
        "تط".forEach { put(it, 'ت') }
        "هح".forEach { put(it, 'ه') }
        "قغ".forEach { put(it, 'ق') }
        "اآأإع".forEach { put(it, 'ا') }
        put('ء', 'ا'); put('ئ', 'ی')
    }

    fun phoneticKey(s: String): String = buildString(s.length) {
        for (c in s) if (c != ' ') append(phoneticClasses[c] ?: c)
    }

    fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
            }
            val t = prev; prev = cur; cur = t
        }
        return prev[b.length]
    }

    /** Similarity in 0..1 (1 = identical after phonetic folding). */
    fun similarity(a: String, b: String): Float {
        val x = phoneticKey(a); val y = phoneticKey(b)
        if (x.isEmpty() || y.isEmpty()) return 0f
        if (x == y) return 1f
        val d = levenshtein(x, y)
        return 1f - d.toFloat() / maxOf(x.length, y.length)
    }

    data class Match<T>(val item: T, val score: Float)

    fun <T> best(query: String, items: Collection<T>, threshold: Float, keys: (T) -> List<String>): List<Match<T>> =
        items.mapNotNull { item ->
            val s = keys(item).maxOfOrNull { similarity(query, it) } ?: 0f
            if (s >= threshold) Match(item, s) else null
        }.sortedByDescending { it.score }
}
