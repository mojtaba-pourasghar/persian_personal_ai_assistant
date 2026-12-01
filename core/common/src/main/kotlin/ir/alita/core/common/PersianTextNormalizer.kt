package ir.alita.core.common

/**
 * Orthographic normalizer for Persian text. This is the first, deterministic layer of the NLP
 * pipeline (colloquial → formal rewriting is layered on top in the NLP engine, phase 4).
 *
 *  - Arabic ي/ى/ك/ة/ۀ variants → Persian ی/ک/ه
 *  - Arabic / Persian digits → Latin digits (canonical form for matching)
 *  - Removes diacritics (اعراب) and tatweel (ـ)
 *  - Unifies zero-width-non-joiner usage and collapses whitespace
 *  - Attaches the verbal prefix «می»/«نمی» with ZWNJ («می خوام» → «می‌خوام»)
 */
object PersianTextNormalizer {
    const val ZWNJ = '\u200C'

    private val charMap: Map<Char, Char> = mapOf(
        'ي' to 'ی', 'ى' to 'ی', 'ئ' to 'ی',
        'ك' to 'ک',
        'ة' to 'ه', 'ۀ' to 'ه',
        'أ' to 'ا', 'إ' to 'ا', 'ٱ' to 'ا',
        'ؤ' to 'و',
        '\u00A0' to ' ',
    )

    // Arabic diacritics (fatha, kasra, damma, tanwin, shadda, sukun, superscript alef...)
    private val diacritics = Regex("[\u064B-\u065F\u0670\u06D6-\u06ED]")
    private val tatweel = Regex("\u0640")
    private val zeroWidth = Regex("[\u200B\u200D\u200E\u200F\uFEFF]")
    private val spaces = Regex("[ \t\r\n]+")
    private val zwnjAroundSpace = Regex("\\s*\u200C+\\s*")
    private val multiZwnj = Regex("\u200C{2,}")
    private val miPrefix = Regex("(^|\\s)(ن?می)\\s+(?=[آ-ی])")
    private val punctuation = Regex("[!?؟،,.؛;:«»\"'()\\[\\]{}…]")

    /** Full normalization used for display-safe canonical text. */
    fun normalize(input: String): String {
        var s = buildString(input.length) { for (c in input) append(charMap[c] ?: c) }
        s = PersianNumbers.toLatinDigits(s)
        s = diacritics.replace(s, "")
        s = tatweel.replace(s, "")
        s = zeroWidth.replace(s, "")
        s = zwnjAroundSpace.replace(s) { m -> if (m.value.any { it.isWhitespace() }) " " else "$ZWNJ" }
        s = multiZwnj.replace(s, "$ZWNJ")
        s = spaces.replace(s, " ").trim()
        s = miPrefix.replace(s) { m -> m.groupValues[1] + m.groupValues[2] + ZWNJ }
        return s
    }

    /**
     * Matching key: normalized, lower-cased, punctuation removed and ZWNJ replaced by nothing so
     * that «می‌خوام», «میخوام» and «می خوام» all map to the same key.
     */
    fun matchKey(input: String): String {
        val n = normalize(input).lowercase()
        return spaces.replace(punctuation.replace(n, " ").replace(ZWNJ.toString(), ""), " ").trim()
    }
}
