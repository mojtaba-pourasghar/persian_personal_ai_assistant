package ir.alita.nlp

/**
 * Many Iranians save contacts in Finglish («Elham», «Maryam Ahmadi», «Fateme»). The recognizer
 * always outputs Persian script, so names are compared by a consonant skeleton that both
 * scripts share: vowels and the half-vowels و/ی (o/u/v, i/y) are dropped, sounds that Persian
 * writes with several letters are merged (ت/ط → t, س/ص/ث → s, ز/ذ/ض/ظ → z, ه/ح → h, ق/غ → q),
 * and a word-final «ه/h» (فاطمه / Fateme) is ignored.
 *
 *   الهام → lhm   ←  elham        مریم → mrm  ←  maryam
 *   فاطمه → ftm   ←  fateme(h)    خسرو → xsr  ←  khosro
 */
object Translit {
    private val fa = mapOf(
        'ب' to "b", 'پ' to "p", 'ت' to "t", 'ط' to "t", 'ث' to "s", 'س' to "s", 'ص' to "s",
        'ج' to "j", 'چ' to "c", 'ح' to "h", 'ه' to "h", 'خ' to "x", 'د' to "d",
        'ذ' to "z", 'ز' to "z", 'ض' to "z", 'ظ' to "z", 'ژ' to "z", 'ر' to "r",
        'ش' to "S", 'غ' to "q", 'ق' to "q", 'ف' to "f", 'ک' to "k", 'گ' to "g",
        'ل' to "l", 'م' to "m", 'ن' to "n",
    ) // ا آ ع ء ئ ؤ و ی → dropped

    private val latinDigraphs = listOf("kh" to "x", "gh" to "q", "sh" to "S", "ch" to "c", "zh" to "z", "ph" to "f", "th" to "t")

    fun isLatin(s: String): Boolean = s.any { it in 'a'..'z' || it in 'A'..'Z' }

    /** Consonant skeleton of one word in either script. */
    fun skeleton(word: String): String {
        val w = word.lowercase().trim()
        val raw = if (isLatin(w)) {
            var s = w.filter { it in 'a'..'z' }
            latinDigraphs.forEach { (d, r) -> s = s.replace(d, r) }
            s.replace("c", "k").replace("w", "").replace("v", "").replace("y", "")
                .filter { it !in "aeiou" }
        } else {
            w.mapNotNull { fa[it] }.joinToString("")
        }
        // doubled consonants (Ali/Alli, Mohammad/Mohamad) and final h (فاطمه / Fateme)
        return raw.replace(Regex("(.)\\1+"), "$1").removeSuffix("h")
    }

    /** True when a spoken Persian word and a (possibly Finglish) name word sound the same. */
    /** Everyday command words whose skeletons look like short names («پیام» ↔ Payam). */
    private val notNames = setOf("پیام", "بگو", "بده", "بزن", "زنگ", "کن", "بکن", "بفرست", "باز", "برای", "بهش", "اون", "این", "رو", "را", "بنویس", "تماس", "بگیر")

    fun sameName(spoken: String, name: String): Boolean {
        if (spoken.trim() in notNames) return false
        val a = skeleton(spoken); val b = skeleton(name)
        if (a.length < 2 || b.length < 2) return false
        if (a == b) return true
        return a.length >= 4 && b.length >= 4 && Fuzzy.levenshtein(a, b) <= 1
    }
}
