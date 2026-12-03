package ir.alita.nlp

import ir.alita.core.domain.learning.LearnedTargetType
import ir.alita.core.domain.nlp.AppEntry
import ir.alita.core.domain.nlp.ContactEntry
import ir.alita.core.domain.nlp.DialogueContext
import ir.alita.core.domain.nlp.Entity
import ir.alita.core.domain.nlp.EntityType
import ir.alita.core.domain.nlp.KnowledgeSnapshot

/** Resolves apps, contacts, sites and settings pages in a clause. */
class EntityExtractor(private val kb: KnowledgeSnapshot) {

    sealed interface ContactResolution {
        data class Resolved(val entity: Entity) : ContactResolution
        data class Ambiguous(val heard: String, val options: List<Entity>) : ContactResolution
        data class Uncertain(val heard: String, val candidate: Entity) : ContactResolution
        data object None : ContactResolution
    }

    private data class AppKey(val app: AppEntry, val keys: List<String>)

    private val appIndex: List<AppKey> by lazy {
        kb.apps.map { a ->
            val label = a.label.lowercase()
            AppKey(a, listOf(Text.key(a.label), label, a.packageName.lowercase()))
        }
    }

    /** All contiguous n-grams (longest first) that do not start/end with a stopword. */
    fun spans(tokens: List<String>, maxLen: Int = 3): List<Pair<IntRange, String>> {
        val out = mutableListOf<Pair<IntRange, String>>()
        for (len in maxLen downTo 1) {
            for (i in 0..tokens.size - len) {
                val slice = tokens.subList(i, i + len)
                if (slice.first() in Text.STOPWORDS || slice.last() in Text.STOPWORDS) continue
                out += (i until i + len) to slice.joinToString(" ")
            }
        }
        return out
    }

    /* ----------------------------- Apps ----------------------------- */

    fun findApp(tokens: List<String>): Entity? {
        for ((_, span) in spans(tokens)) {
            resolveApp(span)?.let { return it }
            // «تلگرامو» → «تلگرام»
            if (span.endsWith("و") && span.length > 3) resolveApp(span.dropLast(1))?.let { return it }
        }
        return null
    }

    fun resolveApp(phrase: String): Entity? {
        val key = Text.key(phrase)
        if (key.isEmpty()) return null
        // 1. Learned aliases have priority («تلگ» → Telegram)
        kb.aliases.firstOrNull { it.key == key && it.type == LearnedTargetType.APP }?.let {
            return Entity(EntityType.APP, phrase, it.value, 1f, it.label)
        }
        if (key in Lexicon.BROWSER_WORDS) {
            val pref = kb.preferences["default_browser"]
            val app = pref?.let { p -> resolveApp(p)?.takeIf { it.value != Lexicon.BROWSER } }
            return app?.copy(raw = phrase) ?: Entity(EntityType.APP, phrase, Lexicon.BROWSER, 0.95f, "مرورگر")
        }
        // 2. Exact label match
        appIndex.firstOrNull { ak -> ak.keys.first() == key }?.let { return it.app.toEntity(phrase, 1f) }
        // 3. Known Persian name → Latin keywords
        Lexicon.APP_NAMES[key]?.let { latin ->
            val hit = appIndex.firstOrNull { ak -> latin.any { kw -> ak.keys[1].contains(kw) } }
                ?: appIndex.firstOrNull { ak -> latin.any { kw -> ak.keys[2].contains(kw) } }
            if (hit != null) return hit.app.toEntity(phrase, 0.95f)
        }
        // 4. Fuzzy over Persian labels (handles STT spelling variants)
        if (key.length >= 3) {
            Fuzzy.best(key, appIndex, 0.82f) { listOf(it.keys[0]) }.firstOrNull()?.let {
                return it.item.app.toEntity(phrase, it.score)
            }
        }
        return null
    }

    private fun AppEntry.toEntity(raw: String, c: Float) = Entity(EntityType.APP, raw, packageName, c, label)

    /* ----------------------------- Contacts ----------------------------- */

    fun findContact(tokens: List<String>, ctx: DialogueContext, exclude: Set<String> = emptySet()): ContactResolution {
        var best: ContactResolution = ContactResolution.None
        var bestScore = 0f
        for ((_, span) in spans(tokens)) {
            if (span in exclude || resolveApp(span) != null) continue
            val r = resolveContact(span)
            val score = when (r) {
                is ContactResolution.Resolved -> r.entity.confidence + span.length / 100f
                is ContactResolution.Ambiguous -> r.options.first().confidence + span.length / 100f
                is ContactResolution.Uncertain -> r.candidate.confidence
                ContactResolution.None -> 0f
            }
            if (score > bestScore) { best = r; bestScore = score }
        }
        val last = ctx.lastContact
        if (best == ContactResolution.None && Morphology.refersToThirdPerson(tokens) && last != null) {
            return ContactResolution.Resolved(Entity(EntityType.CONTACT, "ضمیر", last, 0.9f, ctx.lastContactLabel ?: last))
        }
        return best
    }

    fun resolveContact(phrase: String): ContactResolution {
        val key = Text.key(phrase)
        if (key.length < 2 || key in Text.STOPWORDS || Numbers.isNumberWord(key)) return ContactResolution.None
        kb.aliases.firstOrNull { it.key == key && it.type == LearnedTargetType.CONTACT }?.let {
            return ContactResolution.Resolved(Entity(EntityType.CONTACT, phrase, it.value, 1f, it.label))
        }
        val full = kb.contacts.filter { Text.key(it.name) == key }
        if (full.size == 1) return ContactResolution.Resolved(full[0].toEntity(phrase, 1f))
        val partial = if (full.isNotEmpty()) full else kb.contacts.filter { c -> Text.tokens(Text.key(c.name)).contains(key) }
        if (partial.size == 1) return ContactResolution.Resolved(partial[0].toEntity(phrase, 0.92f))
        if (partial.size > 1) {
            // Learning from correction: «نه، علی احمدی» recorded earlier for «علی».
            val learned = kb.corrections.filter { it.heardKey == key && it.type == EntityType.CONTACT }
                .sortedByDescending { it.count }
                .firstNotNullOfOrNull { corr -> partial.firstOrNull { it.id == corr.correctValue } }
            if (learned != null) return ContactResolution.Resolved(learned.toEntity(phrase, 0.9f))
            return ContactResolution.Ambiguous(phrase, partial.take(4).map { it.toEntity(phrase, 0.9f) })
        }
        // Same sound, different spelling or script: «الهام» ↔ «Elham», «الحام» ↔ «الهام».
        val sounds = kb.contacts.filter { c ->
            val words = c.name.split(Regex("\\s+")).filter { it.isNotBlank() }
            Translit.sameName(key.replace(" ", ""), c.name.replace(" ", "")) ||
                (!key.contains(' ') && words.any { Translit.sameName(key, it) })
        }
        if (sounds.size == 1) return ContactResolution.Resolved(sounds[0].toEntity(phrase, 0.9f))
        if (sounds.size in 2..4) return ContactResolution.Ambiguous(phrase, sounds.map { it.toEntity(phrase, 0.85f) })
        if (key.length >= 3) {
            val fuzzy = Fuzzy.best(key, kb.contacts, 0.75f) { c -> listOf(Text.key(c.name)) + Text.tokens(Text.key(c.name)) }
            val top = fuzzy.firstOrNull() ?: return ContactResolution.None
            return if (top.score >= 0.9f) ContactResolution.Resolved(top.item.toEntity(phrase, top.score))
            else ContactResolution.Uncertain(phrase, top.item.toEntity(phrase, top.score))
        }
        return ContactResolution.None
    }

    private fun ContactEntry.toEntity(raw: String, c: Float) = Entity(EntityType.CONTACT, raw, id, c, name)

    /* ----------------------------- Sites / settings / places ----------------------------- */

    fun findSite(key: String): Entity? {
        Regex("([a-z0-9-]+\\.)+[a-z]{2,}(/\\S*)?").find(key)?.let { m ->
            val url = if (m.value.startsWith("http")) m.value else "https://${m.value}"
            return Entity(EntityType.URL, m.value, url, 1f)
        }
        for ((name, url) in Lexicon.SITES.entries.sortedByDescending { it.key.length }) {
            if (Regex("(^| )(سایت |وبسایت )?$name( |$)").containsMatchIn(key)) return Entity(EntityType.URL, name, url, 0.95f, name)
        }
        return null
    }

    fun findSettingsPage(key: String): Entity? =
        Lexicon.SETTINGS_PAGES.entries.sortedByDescending { it.key.length }
            .firstOrNull { Regex("(^| )${it.key}( |$)").containsMatchIn(key) }
            ?.let { Entity(EntityType.SETTING, it.key, it.value, 0.95f, it.key) }

    fun findPlace(tokens: List<String>): Entity? {
        for ((_, span) in spans(tokens, 2)) {
            kb.aliases.firstOrNull { it.key == Text.key(span) && it.type == LearnedTargetType.PLACE }?.let {
                return Entity(EntityType.PLACE, span, it.value, 1f, it.label)
            }
        }
        return null
    }
}
