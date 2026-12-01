package ir.alita.nlp

import ir.alita.core.domain.learning.LearnedTargetType
import ir.alita.core.domain.nlp.DialogueContext
import ir.alita.core.domain.nlp.KnowledgeSnapshot
import ir.alita.core.domain.nlp.ParseResult
import ir.alita.core.domain.nlp.TeachRequest

/**
 * Recognizes requests to teach the assistant:
 *  • «وقتی گفتم تلگ یعنی تلگرام»                         → alias
 *  • «می‌خوام وقتی گفتم شروع کار، اول تقویم رو باز کنی بعد یادآوری‌ها رو بخونی» → workflow
 *  • «مرورگر پیش‌فرض من کروم است»، «پاسخ‌ها رو کوتاه بده»، «آدرس خونه‌ام …» → preference / place
 * Nothing is stored here: the result is a proposal that the user must confirm.
 */
class TeachingParser(private val engine: PersianNlpEngine) {

    private val whenSaid = Regex("^(?:میخوام |می خوام |میخواهم )?(?:وقتی|هر وقت|هروقت|هرموقع|هر موقع) (?:من )?(?:گفتم|میگم|بگم|گفتم که)(?: که)? ")
    private val aliasSep = Regex(" (?:یعنی|منظورم|منظورم هست|منظورم اینه که|منظورم اینه|منظور من) ")
    private val learnAlias = Regex("^(?:یاد بگیر|از این به بعد|بدون)(?: که)? (.+?) (?:یعنی|همون|برابر|همان) (.+)$")

    fun parse(tokens: List<Token>, key: String, ctx: DialogueContext, kb: KnowledgeSnapshot): ParseResult? {
        preference(key, kb)?.let { return ParseResult.Teach(it) }

        learnAlias.find(key)?.let { m -> return alias(m.groupValues[1], m.groupValues[2], kb) }

        val head = whenSaid.find(key) ?: return null
        val rest = key.substring(head.range.last + 1)
        aliasSep.find(rest)?.let { sep ->
            val spoken = rest.substring(0, sep.range.first)
            val target = rest.substring(sep.range.last + 1)
            return alias(spoken, target, kb)
        }
        return workflow(tokens, ctx, kb)
    }

    private fun clean(s: String) = s.trim()
        .removeSuffix(" است").removeSuffix(" هست").removeSuffix(" ه").removeSuffix(" باشه").removeSuffix(" باشد")
        .removePrefix("برنامه ").removePrefix("اپ ").trim()

    private fun alias(spokenRaw: String, targetRaw: String, kb: KnowledgeSnapshot): ParseResult {
        val spoken = clean(spokenRaw)
        val target = clean(targetRaw)
        if (spoken.isEmpty() || target.isEmpty()) return ParseResult.NotUnderstood("$spokenRaw|$targetRaw")
        val ex = EntityExtractor(kb.copy(aliases = emptyList()))
        ex.resolveApp(target)?.let {
            return ParseResult.Teach(TeachRequest.Alias(spoken, LearnedTargetType.APP, it.value, it.label))
        }
        when (val c = ex.resolveContact(target)) {
            is EntityExtractor.ContactResolution.Resolved ->
                return ParseResult.Teach(TeachRequest.Alias(spoken, LearnedTargetType.CONTACT, c.entity.value, c.entity.label))
            is EntityExtractor.ContactResolution.Ambiguous ->
                return ParseResult.Teach(TeachRequest.Alias(spoken, LearnedTargetType.CONTACT, c.options[0].value, c.options[0].label))
            else -> Unit
        }
        Regex("^(?:آدرس|ادرس) (.+)$").find(target)?.let {
            return ParseResult.Teach(TeachRequest.Alias(spoken, LearnedTargetType.PLACE, it.groupValues[1], it.groupValues[1]))
        }
        kb.triggers.firstOrNull { it.key == Text.key(target) }?.let {
            return ParseResult.Teach(TeachRequest.Alias(spoken, LearnedTargetType.COMMAND, it.commandId.toString(), it.commandName))
        }
        return ParseResult.Teach(TeachRequest.Alias(spoken, LearnedTargetType.OTHER, target, target))
    }

    private fun workflow(tokens: List<Token>, ctx: DialogueContext, kb: KnowledgeSnapshot): ParseResult? {
        // tokens: [... گفتم] NAME [، | اول] STEPS...
        val saidIdx = tokens.indexOfFirst { it.key in setOf("گفتم", "میگم", "بگم") }
        if (saidIdx < 0) return null
        var nameEnd = -1
        var stepsStart = -1
        for (i in saidIdx + 1 until tokens.size) {
            val t = tokens[i]
            if (t.isSeparator || t.key == "اول") {
                nameEnd = i
                stepsStart = i + 1
                while (stepsStart < tokens.size && (tokens[stepsStart].isSeparator || tokens[stepsStart].key == "اول")) stepsStart++
                break
            }
        }
        if (nameEnd <= saidIdx + 1 || stepsStart >= tokens.size) return null
        val name = tokens.subList(saidIdx + 1, nameEnd).filter { it.key.isNotEmpty() && it.key != "که" }.joinToString(" ") { it.raw }
        val body = tokens.subList(stepsStart, tokens.size).joinToString(" ") { it.raw }
        // «تقویم رو باز کنی» → imperative-ish; the rules accept «کنی/بخونی» forms too.
        val normalizedBody = body.replace(Regex("کنی(?=\\s|$|،)"), "کن").replace(Regex("بخونی(?=\\s|$|،)"), "بخون")
            .replace(Regex("بفرستی(?=\\s|$|،)"), "بفرست").replace(Regex("بزنی(?=\\s|$|،)"), "بزن").replace(Regex("بگی(?=\\s|$|،)"), "بگو")
            .replace(Regex("بیاری(?=\\s|$|،)"), "بیار").replace(Regex("بری(?=\\s|$|،)"), "برو")
        return when (val r = engine.parseText(normalizedBody, ctx, kb.copy(triggers = emptyList()))) {
            is ParseResult.Understood -> ParseResult.Teach(TeachRequest.Workflow(name, listOf(name), r.command.steps))
            else -> ParseResult.NotUnderstood("workflow:$name")
        }
    }

    private fun preference(key: String, kb: KnowledgeSnapshot): TeachRequest? {
        Regex("مرورگر پیش ?فرض(?: من|م)? (.+?)(?: است| هست| ه| باشه| باشد)?$").find(key)?.let { m ->
            val app = EntityExtractor(kb).resolveApp(m.groupValues[1])
            return TeachRequest.Preference("default_browser", "مرورگر پیش‌فرض", app?.label ?: m.groupValues[1])
        }
        if (Regex("(پاسخ|جواب)(ها|هات|های|هایت)? ?(رو|را)? ?(کوتاه|خلاصه|مختصر) (بده|کن|باشه|بگو)").containsMatchIn(key)) {
            return TeachRequest.Preference("short_replies", "پاسخ‌های کوتاه", "بله")
        }
        if (Regex("(پاسخ|جواب)(ها|هات|های)? ?(رو|را)? ?(کامل|مفصل|بلند) (بده|کن|باشه|بگو)").containsMatchIn(key)) {
            return TeachRequest.Preference("short_replies", "پاسخ‌های کوتاه", "خیر")
        }
        Regex("^(?:آدرس|ادرس) (خونه|خانه|محل کار|سر کار|کار)(?:م| من|ام)? (.+?)(?: است| هست| ه)?$").find(key)?.let { m ->
            val place = if (m.groupValues[1] in setOf("خونه", "خانه")) "خونه" else "محل کار"
            return TeachRequest.Preference("place:$place", "آدرس $place", m.groupValues[2])
        }
        return null
    }
}
