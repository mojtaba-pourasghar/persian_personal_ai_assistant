package ir.alita.tts

import ir.alita.core.common.JalaliDate
import ir.alita.core.common.PersianNumbers
import ir.alita.core.common.PersianTextNormalizer

/**
 * Prepares text for speech: digits → Persian words, times, Jalali dates, percentages,
 * common abbreviations and symbols. Output is plain Persian text (diacritics preserved).
 */
object TtsTextNormalizer {
    private val ordinalSuffix = mapOf(1 to "اول", 2 to "دوم", 3 to "سوم")

    fun ordinal(n: Int): String = ordinalSuffix[n] ?: (PersianNumbers.toWords(n.toLong()).let { w ->
        when {
            w.endsWith("سه") -> w.dropLast(2) + "سوم"
            w.endsWith("سی") -> w + "ام"
            else -> w + "م"
        }
    })

    private val replacements = listOf(
        Regex("ق\\.?ظ") to "قبل از ظهر", Regex("ب\\.?ظ") to "بعد از ظهر",
        Regex("(?<=\\s|^)ج\\.?ا\\.?ا(?=\\s|$)") to "جمهوری اسلامی ایران",
        Regex("%|٪") to " درصد", Regex("&") to " و ", Regex("\\+") to " به علاوه ",
        Regex("@") to " اَت ", Regex("#") to " هشتگ ",
    )

    fun normalize(input: String): String {
        // Keep diacritics: use a light normalization (letters only), not the matching one.
        var s = buildString { for (c in input) append(when (c) { 'ي', 'ى' -> 'ی'; 'ك' -> 'ک'; else -> c }) }
        s = PersianNumbers.toLatinDigits(s)
        // Jalali date 1405/09/07
        s = Regex("(\\d{4})/(\\d{1,2})/(\\d{1,2})").replace(s) { m ->
            val (y, mo, d) = m.destructured
            val month = mo.toInt()
            if (month in 1..12) "${ordinal(d.toInt())} ${JalaliDate.MONTH_NAMES[month - 1]} ${PersianNumbers.toWords(y.toLong())}" else m.value
        }
        // Time 10:30
        s = Regex("(\\d{1,2}):(\\d{2})").replace(s) { m ->
            val h = m.groupValues[1].toInt(); val min = m.groupValues[2].toInt()
            when (min) {
                0 -> PersianNumbers.toWords(h.toLong())
                30 -> "${PersianNumbers.toWords(h.toLong())} و نیم"
                else -> "${PersianNumbers.toWords(h.toLong())} و ${PersianNumbers.toWords(min.toLong())} دقیقه"
            }
        }
        replacements.forEach { (rx, rep) -> s = rx.replace(s, rep) }
        // Decimal numbers 2.5 → دو ممیز پنج
        s = Regex("(\\d+)[.٫](\\d+)").replace(s) { m ->
            "${PersianNumbers.toWords(m.groupValues[1].toLong())} ممیز ${PersianNumbers.toWords(m.groupValues[2].toLong())}"
        }
        s = Regex("\\d+").replace(s) { m ->
            if (m.value.length > 15) m.value.map { PersianNumbers.toWords((it - '0').toLong()) }.joinToString(" ")
            else PersianNumbers.toWords(m.value.toLong())
        }
        return s.replace(Regex("\\s+"), " ").trim()
    }

    /** Splits long responses into sentences so synthesis can start (and be interrupted) early. */
    fun sentences(text: String): List<String> =
        text.split(Regex("(?<=[.!؟?])\\s+|\\n+")).map { it.trim() }.filter { it.isNotEmpty() }

    fun matchKey(word: String) = PersianTextNormalizer.matchKey(word)
}
