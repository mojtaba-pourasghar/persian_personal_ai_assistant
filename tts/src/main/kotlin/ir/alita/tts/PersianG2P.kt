package ir.alita.tts

/**
 * Persian grapheme-to-phoneme conversion producing a compact single-character IPA string.
 *
 * Priority: (1) the user's personal pronunciation dictionary, (2) the downloaded lexicon,
 * (3) explicit diacritics in the text («عَلی»), (4) letter rules with short-vowel heuristics.
 * Persian script omits short vowels, so (4) is a best effort; (1)–(3) make it exact.
 *
 * Phoneme alphabet (one character each, shared with the voice training pipeline):
 *   vowels  æ e o ɒ i u      consonants b p t d k g ɢ ʔ f v s z ʃ ʒ x h ʧ ʤ m n l r j
 */
class PersianG2P(
    private val lexicon: Map<String, String> = emptyMap(),
    private val personal: Map<String, String> = emptyMap(),
) {
    companion object {
        const val VOWELS = "æeoɒiu"
        val PHONEMES: Set<Char> = "æeoɒiubpdtkgɢʔfvszʃʒxhʧʤmnlrj".toSet()
        const val PUNCTUATION = ",.?!"

        private val consonants = mapOf(
            'ب' to "b", 'پ' to "p", 'ت' to "t", 'ط' to "t", 'ث' to "s", 'س' to "s", 'ص' to "s",
            'ج' to "ʤ", 'چ' to "ʧ", 'ح' to "h", 'خ' to "x", 'د' to "d", 'ذ' to "z", 'ز' to "z",
            'ض' to "z", 'ظ' to "z", 'ر' to "r", 'ژ' to "ʒ", 'ش' to "ʃ", 'ع' to "ʔ", 'غ' to "ɢ",
            'ق' to "ɢ", 'ف' to "f", 'ک' to "k", 'گ' to "g", 'ل' to "l", 'م' to "m", 'ن' to "n",
            'ء' to "ʔ", 'ئ' to "ʔ", 'ؤ' to "ʔ",
        )
        private const val FATHA = 'َ'
        private const val KASRA = 'ِ'
        private const val DAMMA = 'ُ'
        private const val SHADDA = 'ّ'
        private const val SUKUN = 'ْ'
        private const val TANWIN_FATH = 'ً'
        private val diacritics = setOf(FATHA, KASRA, DAMMA, SHADDA, SUKUN, TANWIN_FATH)

        /** Frequent words (bootstrap lexicon; the downloaded lexicon extends/overrides it). */
        val CORE_LEXICON: Map<String, String> = mapOf(
            "و" to "va", "به" to "be", "که" to "ke", "از" to "æz", "با" to "bɒ", "را" to "rɒ", "رو" to "ro",
            "این" to "ʔin", "آن" to "ʔɒn", "اون" to "ʔun", "من" to "mæn", "تو" to "to", "او" to "ʔu", "ما" to "mɒ",
            "شما" to "ʃomɒ", "است" to "ʔæst", "هست" to "hæst", "هستم" to "hæstæm", "هستی" to "hæsti", "هستند" to "hæstænd", "بله" to "bæle", "نه" to "næ", "آره" to "ʔɒre",
            "سلام" to "sælɒm", "آلیتا" to "ʔɒlitɒ", "گوش" to "guʃ", "می‌کنم" to "mikonæm", "میکنم" to "mikonæm",
            "باز" to "bɒz", "شد" to "ʃod", "نشد" to "næʃod", "پیام" to "pæjɒm", "پیام‌ها" to "pæjɒmhɒ", "جدید" to "ʤædid",
            "داری" to "dɒri", "داره" to "dɒre", "منظورت" to "mænzuræt", "هست" to "hæst", "عملیات" to "ʔæmæliɒt",
            "نیاز" to "nijɒz", "تأیید" to "tæʔjid", "تایید" to "tæʔjid", "تلگرام" to "telegerɒm", "واتساپ" to "vɒtsɒp",
            "یک" to "jek", "دو" to "do", "سه" to "se", "چهار" to "ʧæhɒr", "پنج" to "pænʤ", "شش" to "ʃeʃ", "هفت" to "hæft",
            "هشت" to "hæʃt", "نه‌" to "noh", "ده" to "dæh", "صد" to "sæd", "هزار" to "hezɒr", "ساعت" to "sɒʔæt",
            "دقیقه" to "dæɢiɢe", "امروز" to "ʔemruz", "فردا" to "færdɒ", "دیروز" to "diruz", "چه" to "ʧe", "چی" to "ʧi",
            "متوجه" to "motevæʤʤeh", "نشدم" to "næʃodæm", "انجام" to "ʔænʤɒm", "دادم" to "dɒdæm", "یاد" to "jɒd",
            "گرفتم" to "gereftæm", "باشه" to "bɒʃe", "کن" to "kon", "کنم" to "konæm", "بخون" to "bexun", "خوندم" to "xundæm",
            "علی" to "ʔæli", "احمدی" to "ʔæhmædi", "رضا" to "rezɒ", "محمد" to "mohæmmæd", "زهرا" to "zæhrɒ", "فاطمه" to "fɒteme",
            "مریم" to "mærjæm", "سارا" to "sɒrɒ", "مامان" to "mɒmɒn", "بابا" to "bɒbɒ", "شارژ" to "ʃɒrʒ", "درصد" to "dærsæd",
            "تقویم" to "tæɢvim", "یادآوری" to "jɒdɒværi", "یادآوری‌ها" to "jɒdɒværihɒ", "نداری" to "nædɒri",
            "ممنون" to "mæmnun", "خواهش" to "xɒheʃ", "خیلی" to "xejli", "خوب" to "xub", "حالا" to "hɒlɒ", "الان" to "ʔælɒn",
        )
    }

    fun phonemize(text: String): String {
        val out = StringBuilder()
        val tokens = Regex("[\\u0600-\\u06FF\\u200C\\u064B-\\u0652]+|[a-zA-Z]+|[،,.؟?!؛:]").findAll(text).map { it.value }.toList()
        for (tok in tokens) {
            when {
                tok in setOf("،", ",", "؛", ":") -> punct(out, ", ")
                tok in setOf(".", "!") -> punct(out, ". ")
                tok in setOf("؟", "?") -> punct(out, "? ")
                tok.first() in 'a'..'z' || tok.first() in 'A'..'Z' -> out.append(latin(tok)).append(' ')
                else -> out.append(word(tok)).append(' ')
            }
        }
        return out.toString().trim()
    }

    private fun punct(out: StringBuilder, mark: String) {
        while (out.isNotEmpty() && out.last() == ' ') out.setLength(out.length - 1)
        out.append(mark)
    }

    fun word(raw: String): String {
        val bare = raw.filterNot { it in diacritics }
        // Personal entries are either IPA (from the TTS settings) or a diacritized spelling.
        (personal[bare] ?: personal[raw])?.let { v ->
            return if (v.any { it in '\u0600'..'\u06FF' }) {
                if (v.any { it in diacritics }) phonemizeDiacritized(v) else rules(v.filterNot { it in diacritics })
            } else v
        }
        lexicon[bare]?.let { return it }
        CORE_LEXICON[bare]?.let { return it }
        if (raw.any { it in diacritics }) return phonemizeDiacritized(raw)
        // ZWNJ-joined compounds: «یادآوری‌ها» → یادآوری + ها
        if ('‌' in bare) return bare.split('‌').joinToString("") { word(it) }
        // Plural / common suffixes on known stems
        for (suffix in listOf("ها", "های", "هایی", "ام", "ات", "اش", "مان", "تان", "شان")) {
            if (bare.length > suffix.length + 1 && bare.endsWith(suffix)) {
                val stem = bare.dropLast(suffix.length)
                val known = personal[stem] ?: lexicon[stem] ?: CORE_LEXICON[stem]
                if (known != null) return known + rules(suffix, suffixMode = true)
            }
        }
        return rules(bare)
    }

    /** Text with explicit harakat: every short vowel is given, so conversion is deterministic. */
    fun phonemizeDiacritized(s: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            val next = s.getOrNull(i + 1)
            when {
                c == FATHA -> sb.append('æ')
                c == KASRA -> sb.append('e')
                c == DAMMA -> sb.append('o')
                c == TANWIN_FATH -> sb.append("æn")
                c == SUKUN || c == '‌' -> Unit
                c == SHADDA -> {
                    // gemination: duplicate the last consonant (shadda may come before or after the vowel mark)
                    val idx = (sb.length - 1 downTo 0).firstOrNull { sb[it] !in VOWELS }
                    if (idx != null) sb.insert(idx + 1, sb[idx])
                }
                c == 'آ' -> { if (i == 0) sb.append('ʔ'); sb.append('ɒ') }
                c == 'ا' -> if (i == 0) {
                    sb.append('ʔ')
                    if (next != null && next !in diacritics) sb.append('ɒ')
                } else if (sb.lastOrNull() !in VOWELS.toSet()) sb.append('ɒ') else sb.append("")
                c == 'و' -> sb.append(if (i == 0 || sb.lastOrNull()?.let { it in VOWELS } == true || next in diacritics) "v" else "u")
                c == 'ی' -> sb.append(if (i == 0 || sb.lastOrNull()?.let { it in VOWELS } == true || next in diacritics) "j" else "i")
                c == 'ه' || c == 'ة' -> sb.append(if (i == s.lastIndex && sb.lastOrNull() !in VOWELS.toSet()) "e" else "h")
                else -> consonants[c]?.let { sb.append(it) }
            }
            i++
        }
        return sb.toString()
    }

    /** Letter rules for unvowelized words, then Persian syllable-structure repair. */
    fun rules(w: String, suffixMode: Boolean = false): String = repairSyllables(letters(w, suffixMode), suffixMode)

    /**
     * Persian syllables are CV, CVC or CVCC: no initial clusters and never three consonants in a
     * row. Missing short vowels are inserted where the structure requires one (default «æ»,
     * «e» before a final cluster), which turns e.g. «hstm» into «hæstæm».
     */
    fun repairSyllables(p: String, suffixMode: Boolean = false): String {
        if (p.isEmpty()) return p
        val isC = { c: Char -> c !in VOWELS }
        val sb = StringBuilder()
        for (i in p.indices) {
            val c = p[i]
            sb.append(c)
            val n = sb.length
            val startCluster = !suffixMode && n == 2 && isC(sb[0]) && isC(sb[1])
            val triple = n >= 3 && isC(sb[n - 1]) && isC(sb[n - 2]) && isC(sb[n - 3])
            if (startCluster) sb.insert(1, 'æ')
            else if (triple) sb.insert(n - 1, 'æ')
        }
        if (sb.none { it in VOWELS } && sb.length >= 2) sb.insert(1, 'æ')
        // Word-final CC after a short vowel is fine (CVCC) but CCC was already split above.
        return sb.toString()
    }

    private fun letters(w: String, suffixMode: Boolean): String {
        val sb = StringBuilder()
        val n = w.length
        for (i in 0 until n) {
            val c = w[i]
            val prev = sb.lastOrNull()
            val prevIsVowel = prev != null && prev in VOWELS
            val next = w.getOrNull(i + 1)
            when (c) {
                'آ' -> { if (i == 0 && !suffixMode) sb.append('ʔ'); sb.append('ɒ') }
                'ا' -> when {
                    i == 0 && !suffixMode -> {
                        sb.append('ʔ')
                        // «است»، «اسم»: initial alef + cluster → e/æ
                        sb.append(if (next != null && w.getOrNull(i + 2)?.let { it !in "اوی" } == true) 'e' else 'æ')
                    }
                    else -> sb.append('ɒ')
                }
                'و' -> when {
                    i == 0 && !suffixMode -> sb.append('v')
                    n == 1 -> sb.append('o')
                    prevIsVowel -> sb.append('v')
                    next == 'ا' -> sb.append('v')
                    else -> sb.append('u')
                }
                'ی' -> when {
                    i == 0 && !suffixMode -> sb.append('j')
                    prevIsVowel -> sb.append('j')
                    next == 'ا' || next == 'و' -> sb.append(if (i == 0) "j" else "ij")
                    else -> sb.append('i')
                }
                'ه' -> sb.append(if (i == n - 1 && i > 0 && !prevIsVowel) "e" else "h")
                else -> {
                    val cons = consonants[c] ?: continue
                    sb.append(cons)
                    // Two consonants in a row at the word start are impossible in Persian: insert a short vowel.
                    val nxt = next?.let { if (it in "اآویه") null else consonants[it] }
                    if (nxt != null && (i == 0 && !suffixMode)) sb.append('æ')
                }
            }
        }
        return sb.toString()
    }

    private fun latin(w: String): String = w.lowercase().map { ch ->
        when (ch) {
            'a' -> "æ"; 'b' -> "b"; 'c' -> "k"; 'd' -> "d"; 'e' -> "e"; 'f' -> "f"; 'g' -> "g"; 'h' -> "h"
            'i' -> "i"; 'j' -> "ʤ"; 'k' -> "k"; 'l' -> "l"; 'm' -> "m"; 'n' -> "n"; 'o' -> "o"; 'p' -> "p"
            'q' -> "k"; 'r' -> "r"; 's' -> "s"; 't' -> "t"; 'u' -> "u"; 'v' -> "v"; 'w' -> "v"; 'x' -> "ks"
            'y' -> "j"; 'z' -> "z"; else -> ""
        }
    }.joinToString("")
}
