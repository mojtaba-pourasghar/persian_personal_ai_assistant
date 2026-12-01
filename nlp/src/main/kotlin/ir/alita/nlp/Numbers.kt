package ir.alita.nlp

/** Parses Persian number words and digits: «بیست و پنج» → 25, «۲۵» → 25, «نیم» → 0.5 handled by callers. */
object Numbers {
    private val units = mapOf(
        "صفر" to 0, "یک" to 1, "یه" to 1, "دو" to 2, "سه" to 3, "چهار" to 4, "پنج" to 5, "شش" to 6, "شیش" to 6,
        "هفت" to 7, "هشت" to 8, "نه" to 9, "ده" to 10, "یازده" to 11, "دوازده" to 12, "سیزده" to 13, "چهارده" to 14,
        "پانزده" to 15, "پونزده" to 15, "شانزده" to 16, "شونزده" to 16, "هفده" to 17, "هیفده" to 17, "هجده" to 18,
        "هیجده" to 18, "نوزده" to 19, "بیست" to 20, "سی" to 30, "چهل" to 40, "پنجاه" to 50, "شصت" to 60,
        "هفتاد" to 70, "هشتاد" to 80, "نود" to 90, "صد" to 100, "یکصد" to 100, "دویست" to 200, "سیصد" to 300,
        "چهارصد" to 400, "پانصد" to 500, "پونصد" to 500, "ششصد" to 600, "هفتصد" to 700, "هشتصد" to 800, "نهصد" to 900,
    )

    fun isNumberWord(t: String) = t in units || t == "هزار" || t.all { it.isDigit() } && t.isNotEmpty()

    /**
     * Parses the longest number starting at token index [start].
     * Returns (value, tokensConsumed) or null.
     */
    fun parseAt(tokens: List<String>, start: Int): Pair<Int, Int>? {
        if (start >= tokens.size) return null
        tokens[start].toIntOrNull()?.let { return it to 1 }
        var total = 0
        var current = 0
        var i = start
        var consumed = 0
        var expectNumber = true
        while (i < tokens.size) {
            val t = tokens[i]
            when {
                expectNumber && t in units -> { current += units.getValue(t); consumed = i - start + 1; expectNumber = false }
                expectNumber && t == "هزار" -> { total += maxOf(current, 1) * 1000; current = 0; consumed = i - start + 1; expectNumber = false }
                !expectNumber && t == "هزار" -> { total += maxOf(current, 1) * 1000; current = 0; consumed = i - start + 1 }
                !expectNumber && t == "و" && i + 1 < tokens.size && (tokens[i + 1] in units || tokens[i + 1] == "هزار") -> expectNumber = true
                else -> break
            }
            i++
        }
        if (consumed == 0) return null
        return (total + current) to consumed
    }

    /** First number appearing anywhere in the tokens. */
    fun firstIn(tokens: List<String>): Int? {
        for (i in tokens.indices) parseAt(tokens, i)?.let { return it.first }
        return null
    }
}
