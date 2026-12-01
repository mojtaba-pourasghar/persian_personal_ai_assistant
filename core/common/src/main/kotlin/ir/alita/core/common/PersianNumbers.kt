package ir.alita.core.common

/** Helpers for Persian / Arabic-Indic / Latin digits and Persian number words. */
object PersianNumbers {
    private const val PERSIAN = "۰۱۲۳۴۵۶۷۸۹"
    private const val ARABIC = "٠١٢٣٤٥٦٧٨٩"

    fun toPersianDigits(input: String): String = buildString(input.length) {
        for (c in input) append(if (c in '0'..'9') PERSIAN[c - '0'] else c)
    }

    fun toLatinDigits(input: String): String = buildString(input.length) {
        for (c in input) {
            val p = PERSIAN.indexOf(c)
            val a = ARABIC.indexOf(c)
            append(
                when {
                    p >= 0 -> '0' + p
                    a >= 0 -> '0' + a
                    else -> c
                },
            )
        }
    }

    fun format(value: Number): String = toPersianDigits(value.toString())

    private val ONES = listOf("", "یک", "دو", "سه", "چهار", "پنج", "شش", "هفت", "هشت", "نه")
    private val TEENS = listOf(
        "ده", "یازده", "دوازده", "سیزده", "چهارده", "پانزده", "شانزده", "هفده", "هجده", "نوزده",
    )
    private val TENS = listOf("", "", "بیست", "سی", "چهل", "پنجاه", "شصت", "هفتاد", "هشتاد", "نود")
    private val HUNDREDS = listOf(
        "", "صد", "دویست", "سیصد", "چهارصد", "پانصد", "ششصد", "هفتصد", "هشتصد", "نهصد",
    )
    private val SCALES = listOf("", "هزار", "میلیون", "میلیارد", "تریلیون")

    /** Converts an integer to Persian words, e.g. 1405 -> «هزار و چهارصد و پنج». Used by TTS. */
    fun toWords(number: Long): String {
        if (number == 0L) return "صفر"
        if (number < 0) return "منفی " + toWords(-number)
        val groups = mutableListOf<Int>()
        var n = number
        while (n > 0) {
            groups += (n % 1000).toInt()
            n /= 1000
        }
        require(groups.size <= SCALES.size) { "number too large: $number" }
        val parts = mutableListOf<String>()
        for (i in groups.indices.reversed()) {
            val g = groups[i]
            if (g == 0) continue
            val words = if (i == 1 && g == 1) "" else threeDigits(g)
            parts += listOf(words, SCALES[i]).filter { it.isNotEmpty() }.joinToString(" ")
        }
        return parts.joinToString(" و ")
    }

    private fun threeDigits(n: Int): String {
        val h = n / 100
        val rest = n % 100
        val parts = mutableListOf<String>()
        if (h > 0) parts += HUNDREDS[h]
        when {
            rest in 10..19 -> parts += TEENS[rest - 10]
            rest > 0 -> {
                val t = rest / 10
                val o = rest % 10
                if (t > 0) parts += TENS[t]
                if (o > 0) parts += ONES[o]
            }
        }
        return parts.joinToString(" و ")
    }
}
