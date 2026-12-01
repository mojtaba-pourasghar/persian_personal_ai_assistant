package ir.alita.nlp

/**
 * Light colloquial Persian morphology: detaches the object clitic «و/رو» and pronominal
 * clitics (ـش، ـم، ـت، ـمون، ـتون، ـشون) from a token.  «پیامشو» → base «پیام» + 3sg + object.
 */
object Morphology {
    data class Analysis(val base: String, val person: Person?, val objectMarker: Boolean)

    enum class Person { FIRST_SINGULAR, SECOND_SINGULAR, THIRD_SINGULAR, FIRST_PLURAL, SECOND_PLURAL, THIRD_PLURAL }

    private val pronounClitics = listOf(
        "شون" to Person.THIRD_PLURAL, "تون" to Person.SECOND_PLURAL, "مون" to Person.FIRST_PLURAL,
        "ش" to Person.THIRD_SINGULAR, "ت" to Person.SECOND_SINGULAR, "م" to Person.FIRST_SINGULAR,
    )

    /** Third-person pronoun forms that refer back to the last mentioned person. */
    val THIRD_PERSON_REFS = setOf("بهش", "براش", "باهاش", "ازش", "واسش", "بهشون", "به او", "به اون", "اون", "او", "ایشون", "همون")

    fun analyze(token: String, minBase: Int = 2): Analysis {
        var t = token
        var obj = false
        if (t.length > minBase + 1 && (t.endsWith("رو") || t.endsWith("و")) && !t.endsWith("ئو")) {
            val stripped = if (t.endsWith("رو")) t.dropLast(2) else t.dropLast(1)
            // only treat «و» as object marker after a clitic or a vowel-final word
            if (stripped.length >= minBase && (stripped.last() in "شمته" || t.endsWith("رو"))) {
                t = stripped; obj = true
            }
        }
        for ((suffix, person) in pronounClitics) {
            if (t.length > suffix.length + minBase && t.endsWith(suffix)) {
                val base = t.dropLast(suffix.length).removeSuffix("ه").let { if (it.length >= minBase) it else t.dropLast(suffix.length) }
                return Analysis(base, person, obj)
            }
        }
        return Analysis(t, null, obj)
    }

    /** True when the clause refers to a third person without naming them («بهش بگو»، «پیامشو بخون»). */
    fun refersToThirdPerson(tokens: List<String>): Boolean =
        tokens.any { it in THIRD_PERSON_REFS } ||
            tokens.any { tok -> tok.startsWith("پیام") && analyze(tok).person == Person.THIRD_SINGULAR }
}
