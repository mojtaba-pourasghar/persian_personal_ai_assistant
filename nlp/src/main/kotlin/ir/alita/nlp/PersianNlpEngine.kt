package ir.alita.nlp

import ir.alita.core.domain.action.ActionType
import ir.alita.core.domain.action.PlannedStep
import ir.alita.core.domain.action.PlannedStep.Companion.P_APP
import ir.alita.core.domain.action.PlannedStep.Companion.P_APP_LABEL
import ir.alita.core.domain.action.PlannedStep.Companion.P_COUNT
import ir.alita.core.domain.action.PlannedStep.Companion.P_ENGINE
import ir.alita.core.domain.action.PlannedStep.Companion.P_KIND
import ir.alita.core.domain.action.PlannedStep.Companion.P_TARGET_LABEL
import ir.alita.core.domain.action.PlannedStep.Companion.P_WHEN
import ir.alita.core.domain.nlp.DialogueContext
import ir.alita.core.domain.nlp.Entity
import ir.alita.core.domain.nlp.EntityType
import ir.alita.core.domain.nlp.Intent
import ir.alita.core.domain.nlp.KnowledgeSnapshot
import ir.alita.core.domain.nlp.MissingSlot
import ir.alita.core.domain.nlp.NlpEngine
import ir.alita.core.domain.nlp.ParseResult
import ir.alita.core.domain.nlp.StructuredCommand
import ir.alita.core.domain.nlp.Utterance
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Rule-based Persian understanding (no LLM):
 * normalizer → tokenizer → clause splitter → intent rules (+ Naive Bayes fallback) →
 * entity extraction / slot filling → context resolution → structured multi-step command.
 */
@Singleton
class PersianNlpEngine @Inject constructor() : NlpEngine {

    private val classifier = NaiveBayesIntentClassifier.seeded()
    private val teaching = TeachingParser(this)

    /** Online learning from confirmed utterances. */
    fun learnExample(text: String, intent: Intent) = classifier.train(Text.key(text), intent)

    override fun parse(utterance: Utterance, context: DialogueContext, knowledge: KnowledgeSnapshot): ParseResult {
        val primary = parseText(utterance.text, context, knowledge)
        if (primary !is ParseResult.NotUnderstood) return primary
        // Try the recognizer's N-best alternatives before giving up.
        for (alt in utterance.alternatives) {
            val r = parseText(alt, context, knowledge)
            if (r !is ParseResult.NotUnderstood) return r
        }
        return primary
    }

    fun parseText(text: String, context: DialogueContext, kb: KnowledgeSnapshot): ParseResult {
        val tokens = Tokenizer.tokenize(text)
        val key = tokens.mapNotNull { it.key.ifEmpty { null } }.joinToString(" ")
        if (key.isEmpty()) return ParseResult.NotUnderstood("")

        replyIntent(key)?.let { return it }

        // Learned voice commands (workflows) have priority over generic rules.
        kb.triggers.firstOrNull { it.key == key }?.let {
            return understood(Intent.RUN_WORKFLOW, listOf(PlannedStep(ActionType.SPEAK_TEXT, value = it.commandName, params = mapOf("workflowId" to it.commandId.toString()))), emptyList(), key, 1f)
        }
        Fuzzy.best(key, kb.triggers, 0.88f) { listOf(it.key) }.firstOrNull()?.let {
            return understood(Intent.RUN_WORKFLOW, listOf(PlannedStep(ActionType.SPEAK_TEXT, value = it.item.commandName, params = mapOf("workflowId" to it.item.commandId.toString()))), emptyList(), key, it.score)
        }

        teaching.parse(tokens, key, context, kb)?.let { return it }

        val ex = EntityExtractor(kb)
        var ctx = context
        val steps = mutableListOf<PlannedStep>()
        val entities = mutableListOf<Entity>()
        var firstIntent: Intent? = null
        for (clause in ClauseSplitter.split(tokens)) {
            when (val r = parseClause(clause, ctx, kb, ex)) {
                is ClauseResult.Steps -> {
                    steps += r.steps; entities += r.entities
                    if (firstIntent == null) firstIntent = r.intent
                    ctx = r.contextAfter
                }
                is ClauseResult.Clarify -> {
                    val partial = StructuredCommand(r.intent, entities + r.entities, 0.6f, steps + r.partialSteps, key)
                    return ParseResult.NeedsClarification(r.question, partial, r.slot, r.options)
                }
                ClauseResult.NoMatch -> {
                    if (steps.isEmpty()) {
                        val guess = classifier.predict(clause.key)
                        return ParseResult.NotUnderstood(if (guess != null && guess.probability > 0.6) "$key|${guess.intent}" else key)
                    }
                    // A trailing un-understood clause must not be silently dropped.
                    return ParseResult.NeedsClarification(
                        "بخش «${clause.raw}» را متوجه نشدم. بقیه را انجام بدهم؟",
                        StructuredCommand(firstIntent ?: Intent.UNKNOWN, entities, 0.5f, steps, key),
                        MissingSlot.TARGET,
                    )
                }
            }
        }
        return understood(firstIntent ?: Intent.UNKNOWN, steps, entities, key, 0.9f)
    }

    private fun understood(intent: Intent, steps: List<PlannedStep>, entities: List<Entity>, key: String, c: Float) =
        ParseResult.Understood(StructuredCommand(intent, entities, c, steps, key))

    /* ------------------------------ short replies ------------------------------ */

    private val confirmRx = Regex("^(بله|آره|اره|آری|باشه|حتما|اوکی|ok|okay|درسته|درست|انجام بده|تایید|تأیید|بفرست|آره بفرست|بله بفرست|همینه|خودشه)( .*)?$")
    private val denyRx = Regex("^(نه|نخیر|نمیخوام|اشتباهه|اشتباه|غلطه)( .*)?$")
    private val cancelRx = Regex("^(لغو|لغوش کن|کنسل|بیخیال|بی خیال|ولش کن|بسه|کافیه|ساکت|ساکت شو|وایسا|صبر کن|stop|استاپ)( .*)?$")
    private val listenRx = Regex("^(?:سلام |هی )?(?:گوش کن|آلیتا|الیتا|علیتا|الی تا|عالی تا|سلام)$")

    private fun replyIntent(key: String): ParseResult.Reply? {
        val n = Text.tokens(key).size
        return when {
            listenRx.matches(key) -> ParseResult.Reply(Intent.LISTEN)
            cancelRx.matches(key) && n <= 3 -> ParseResult.Reply(Intent.CANCEL)
            denyRx.matches(key) && n <= 6 -> ParseResult.Reply(Intent.DENY)
            confirmRx.matches(key) && n <= 3 -> ParseResult.Reply(Intent.CONFIRM)
            else -> null
        }
    }

    /* ------------------------------ clauses ------------------------------ */

    sealed interface ClauseResult {
        data class Steps(val intent: Intent, val steps: List<PlannedStep>, val entities: List<Entity>, val contextAfter: DialogueContext) : ClauseResult
        data class Clarify(val intent: Intent, val question: String, val slot: MissingSlot, val partialSteps: List<PlannedStep>, val entities: List<Entity> = emptyList(), val options: List<Entity> = emptyList()) : ClauseResult
        data object NoMatch : ClauseResult
    }

    private fun has(key: String, rx: String) = Regex(rx).containsMatchIn(key)

    fun parseClause(clause: Clause, ctx: DialogueContext, kb: KnowledgeSnapshot, ex: EntityExtractor): ClauseResult {
        val key = clause.key
        val toks = clause.keys
        val now = kb.nowMillis

        fun steps(intent: Intent, vararg s: PlannedStep, entities: List<Entity> = emptyList(), c: DialogueContext = ctx) =
            ClauseResult.Steps(intent, s.toList(), entities, c.copy(lastIntent = intent, updatedAtMillis = now))

        // ---- information ----
        if (has(key, "ساعت (چنده|چند است|چنده الان)|چه ساعتیه|ساعت رو بگو|ساعت چند")) return steps(Intent.INFO, PlannedStep(ActionType.TELL_TIME))
        if (has(key, "امروز (چندمه|چندم|چه روزیه|چه روزی است)|تاریخ (امروز|رو بگو|چنده)|چندم (ماهه|است)")) return steps(Intent.INFO, PlannedStep(ActionType.TELL_DATE))
        if (has(key, "(شارژ|باتری).*(چقدر|چند|چنده|چقدره|مونده|داره)")) return steps(Intent.INFO, PlannedStep(ActionType.TELL_BATTERY))

        // ---- navigation ----
        if (has(key, "(^| )(برگرد|برگردیم|عقب برو|برو عقب|بازگشت|صفحه قبل|صفحه قبلی)( |$)")) return steps(Intent.BACK, PlannedStep(ActionType.GO_BACK))
        if (has(key, "صفحه اصلی|هوم اسکرین|برو خونه$|^خونه$|برو به خانه")) return steps(Intent.HOME, PlannedStep(ActionType.GO_HOME))

        // ---- volume / media / dnd ----
        if (has(key, "(صدا|صدای|ولوم|volume)") && has(key, "(کم|زیاد|بیشتر|کمتر|بلند|آروم|اروم|قطع|بیصدا|بی صدا|حداکثر|آخر|ماکزیمم|نصف|روی \\d+|درصد|وصل)")) {
            val level = when {
                has(key, "(قطع|بیصدا|بی صدا)") -> "mute"
                has(key, "(حداکثر|آخر|ماکزیمم|تا ته)") -> "max"
                has(key, "نصف") -> "50%"
                has(key, "درصد") -> "${Numbers.firstIn(toks) ?: 50}%"
                has(key, "روی") && Numbers.firstIn(toks) != null -> "${Numbers.firstIn(toks)}"
                has(key, "(زیاد|بیشتر|بلند)") -> "up"
                has(key, "وصل") -> "unmute"
                else -> "down"
            }
            val stream = when {
                has(key, "زنگ") -> "ring"
                has(key, "(آهنگ|موزیک|موسیقی|مدیا|فیلم|ویدیو)") -> "music"
                has(key, "(آلارم|زنگ ساعت|هشدار)") -> "alarm"
                else -> "auto"
            }
            return steps(Intent.SET, PlannedStep(ActionType.SET_VOLUME, target = stream, value = level))
        }
        if (has(key, "(بیصدا|بی صدا|سایلنت|ویبره) کن") && !has(key, "(آهنگ|موزیک)")) {
            return steps(Intent.SET, PlannedStep(ActionType.SET_VOLUME, target = "ring", value = if (has(key, "ویبره")) "vibrate" else "mute"))
        }
        if (has(key, "(آهنگ|موزیک|موسیقی|پخش|پلی|ترک)") && has(key, "(قطع|متوقف|استپ|نگه دار|وایسا|بذار|پخش کن|ادامه|بعدی|قبلی|پلی کن|play|pause)")) {
            val v = when {
                has(key, "بعدی") -> "next"
                has(key, "قبلی") -> "previous"
                has(key, "(قطع|متوقف|استپ|نگه دار|وایسا|pause)") -> "pause"
                else -> "play"
            }
            return steps(Intent.MEDIA, PlannedStep(ActionType.MEDIA_PLAY_PAUSE, value = v))
        }
        if (has(key, "(مزاحم نشو|مزاحم نشوید|حالت سکوت|حالت تمرکز|dnd)")) {
            val on = !has(key, "(خاموش|غیرفعال|غیر فعال|بردار|لغو)")
            return steps(Intent.SET, PlannedStep(ActionType.TOGGLE_DND, value = if (on) "on" else "off"))
        }

        // ---- calendar / reminders ----
        if (has(key, "(یادآوری|یاداوری|قرار|جلسه|برنامه امروز|برنامه فردا|برنامههام|برنامه ام|کارهای امروز|تقویم)") &&
            has(key, "(بخون|بگو|چیه|چیا|دارم|چی دارم|هست|نشون بده|چیه امروز)")
        ) {
            val day = TimeParser.dayOffset(key) ?: 0
            return steps(Intent.READ, PlannedStep(ActionType.READ_REMINDERS, value = day.toString()))
        }
        if (has(key, "تقویم") && has(key, "(باز|بیار|برو|نشون)")) return steps(Intent.OPEN, PlannedStep(ActionType.OPEN_CALENDAR))

        // ---- read messages / notifications ----
        val readVerb = has(key, "(بخون|بخوان|بخونش|بخونی|چی بود|چی گفت|چی نوشت|چی فرستاد|چیه|چیا|چی داری|بگو|دارم|اومده|آمده)")
        if (has(key, "(پیام|مسیج|اعلان|نوتیف|ایمیل|پیامک)") && readVerb || has(key, "(چی گفت|چی نوشت|چی فرستاد)")) {
            val app = ex.findApp(toks)
            val contact = ex.findContact(toks, ctx, exclude = setOfNotNull(app?.raw))
            val count = when {
                has(key, "آخرین") -> "1"
                else -> Numbers.firstIn(toks)?.toString() ?: "all"
            }
            val unread = has(key, "(جدید|نخونده|خونده نشده)")
            val appParams = buildMap {
                (app?.value ?: ctx.activeApp?.takeIf { isMessenger(it) })?.let { put(P_APP, it) }
                (app?.label ?: ctx.activeAppLabel?.takeIf { ctx.activeApp?.let(::isMessenger) == true })?.let { put(P_APP_LABEL, it) }
                put(P_COUNT, count)
                if (unread) put("unread", "true")
            }
            return when (contact) {
                is EntityExtractor.ContactResolution.Resolved -> steps(
                    Intent.READ,
                    PlannedStep(ActionType.READ_MESSAGES, target = contact.entity.value, params = appParams + (P_TARGET_LABEL to contact.entity.label)),
                    entities = listOfNotNull(contact.entity, app),
                    c = ctx.copy(lastContact = contact.entity.value, lastContactLabel = contact.entity.label),
                )
                is EntityExtractor.ContactResolution.Ambiguous -> clarifyContact(Intent.READ, contact.options, PlannedStep(ActionType.READ_MESSAGES, params = appParams))
                is EntityExtractor.ContactResolution.Uncertain -> ClauseResult.Clarify(
                    Intent.READ, "منظورت ${contact.candidate.label} هست؟", MissingSlot.CONTACT,
                    listOf(PlannedStep(ActionType.READ_MESSAGES, params = appParams)), options = listOf(contact.candidate),
                )
                EntityExtractor.ContactResolution.None ->
                    if (has(key, "(اعلان|نوتیف)") || app == null && !has(key, "پیام")) {
                        steps(Intent.READ, PlannedStep(ActionType.READ_NOTIFICATIONS, params = appParams))
                    } else {
                        steps(Intent.READ, PlannedStep(ActionType.READ_MESSAGES, params = appParams), entities = listOfNotNull(app))
                    }
            }
        }

        // ---- send message ----
        if (has(key, "(بگو|بنویس|بفرست|بفرس|ارسال کن|پیام بده|پیام بدی|مسیج بده|پیغام بده|پیام بذار)")) {
            val markerIdx = clause.tokens.indexOfFirst { it.key in setOf("بگو", "بنویس", "بفرست", "بفرس", "بده", "کن", "بدی", "بذار") }
            val keIdx = clause.tokens.indexOfFirst { it.key == "که" }
            var text: String? = when {
                keIdx >= 0 -> clause.rawBetween(keIdx + 1, clause.tokens.size)
                markerIdx >= 0 && markerIdx < clause.tokens.size - 1 -> clause.rawBetween(markerIdx + 1, clause.tokens.size)
                else -> null
            }?.takeIf { it.isNotBlank() }
            // Words before the verb can hold the message: «به علی سلام برسون» is not handled; keep it explicit.
            val headTokens = clause.keys.take(maxOf(0, (if (keIdx >= 0) keIdx else markerIdx).coerceAtLeast(0)))
            val app = ex.findApp(headTokens)
            val contact = ex.findContact(headTokens, ctx, exclude = setOfNotNull(app?.raw))
            val baseParams = buildMap {
                (app?.value ?: ctx.activeApp?.takeIf { isMessenger(it) })?.let { put(P_APP, it) }
                (app?.label ?: ctx.activeAppLabel?.takeIf { ctx.activeApp?.let(::isMessenger) == true })?.let { put(P_APP_LABEL, it) }
            }
            if (text != null && text.startsWith("که ")) text = text.removePrefix("که ").trim()
            val step = PlannedStep(ActionType.SEND_MESSAGE, value = text, params = baseParams)
            return when (contact) {
                is EntityExtractor.ContactResolution.Resolved -> {
                    val s = step.copy(target = contact.entity.value, params = baseParams + (P_TARGET_LABEL to contact.entity.label))
                    val c2 = ctx.copy(lastContact = contact.entity.value, lastContactLabel = contact.entity.label)
                    if (text == null) ClauseResult.Clarify(Intent.SEND, MissingSlot.MESSAGE_TEXT.question, MissingSlot.MESSAGE_TEXT, listOf(s), listOf(contact.entity))
                    else steps(Intent.SEND, s, entities = listOfNotNull(contact.entity, app), c = c2)
                }
                is EntityExtractor.ContactResolution.Ambiguous -> clarifyContact(Intent.SEND, contact.options, step)
                is EntityExtractor.ContactResolution.Uncertain -> ClauseResult.Clarify(
                    Intent.SEND, "منظورت ${contact.candidate.label} هست؟", MissingSlot.CONTACT, listOf(step), options = listOf(contact.candidate),
                )
                EntityExtractor.ContactResolution.None -> ClauseResult.Clarify(Intent.SEND, if (kb.contactsReadable) "به چه کسی بفرستم؟" else NO_CONTACTS, MissingSlot.CONTACT, listOf(step))
            }
        }

        // ---- call ----
        if (has(key, "(زنگ بزن|زنگ بزنی|تماس بگیر|تماس بگیری|شماره بگیر|شمارهشو بگیر|کال کن)")) {
            val step = PlannedStep(ActionType.DIAL_CONTACT)
            return when (val contact = ex.findContact(toks, ctx)) {
                is EntityExtractor.ContactResolution.Resolved -> steps(
                    Intent.CALL, step.copy(target = contact.entity.value, params = mapOf(P_TARGET_LABEL to contact.entity.label)),
                    entities = listOf(contact.entity), c = ctx.copy(lastContact = contact.entity.value, lastContactLabel = contact.entity.label),
                )
                is EntityExtractor.ContactResolution.Ambiguous -> clarifyContact(Intent.CALL, contact.options, step)
                is EntityExtractor.ContactResolution.Uncertain -> ClauseResult.Clarify(Intent.CALL, "منظورت ${contact.candidate.label} هست؟", MissingSlot.CONTACT, listOf(step), options = listOf(contact.candidate))
                EntityExtractor.ContactResolution.None -> ClauseResult.Clarify(Intent.CALL, if (kb.contactsReadable) "به چه کسی زنگ بزنم؟" else NO_CONTACTS, MissingSlot.CONTACT, listOf(step))
            }
        }

        // ---- files ----
        val fileKind = Lexicon.FILE_KINDS.entries.sortedByDescending { it.key.length }.firstOrNull { has(key, "(^| )${it.key}(ها|های|هایی|ای|ی)?( |$)") }
        if (fileKind != null && has(key, "(پیدا کن|پیداش کن|بگرد|نشون بده|نشان بده|بیار|کجاست|کجان|لیست کن|حذف کن|پاک کن|پاکش کن)")) {
            val day = TimeParser.dayOffset(key)
            val whenParam = when {
                day != null -> day.toString()
                has(key, "(این هفته|هفته)") -> "week"
                has(key, "(اخیر|جدید|آخرین)") -> "recent"
                else -> "any"
            }
            val nameQuery = Regex("(به اسم|به نام|با اسم|اسمش) (.+?)( رو| را|$)").find(key)?.groupValues?.get(2)
            val action = if (has(key, "(حذف کن|پاک کن|پاکش کن)")) ActionType.DELETE_FILE else ActionType.FIND_FILES
            return steps(
                if (action == ActionType.DELETE_FILE) Intent.DELETE else Intent.SEARCH,
                PlannedStep(action, value = nameQuery, params = mapOf(P_KIND to fileKind.value, P_WHEN to whenParam)),
            )
        }

        // ---- web search ----
        if (has(key, "(جستجو|جست و جو|سرچ|گوگل کن|بگرد|دنبال)")) {
            val engineName = Lexicon.SEARCH_ENGINES.keys.firstOrNull { has(key, "(توی|تو|در|داخل|با) $it") || has(key, "^$it ") }
            val query = extractQuery(clause, engineName)
                ?: return ClauseResult.Clarify(Intent.SEARCH, MissingSlot.QUERY.question, MissingSlot.QUERY, listOf(PlannedStep(ActionType.WEB_SEARCH)))
            val params = buildMap { engineName?.let { put(P_ENGINE, Lexicon.SEARCH_ENGINES.getValue(it)) } }
            return steps(Intent.SEARCH, PlannedStep(ActionType.WEB_SEARCH, value = query, params = params))
        }

        // ---- open chat («برو توی چت علی») ----
        if (has(key, "(چت|گفتگو|گفت و گو|پیوی|پی وی|صفحه چت)") && has(key, "(برو|باز کن|بیار|بیا|وارد)")) {
            val app = ex.findApp(toks)
            val appPkg = app?.value ?: ctx.activeApp
            val appLabel = app?.label ?: ctx.activeAppLabel
            val step = PlannedStep(ActionType.OPEN_CHAT, params = buildMap { appPkg?.let { put(P_APP, it) }; appLabel?.let { put(P_APP_LABEL, it) } })
            return when (val contact = ex.findContact(toks, ctx, exclude = setOfNotNull(app?.raw))) {
                is EntityExtractor.ContactResolution.Resolved -> steps(
                    Intent.NAVIGATE,
                    step.copy(target = contact.entity.value, params = step.params + (P_TARGET_LABEL to contact.entity.label)),
                    entities = listOfNotNull(contact.entity, app),
                    c = ctx.copy(lastContact = contact.entity.value, lastContactLabel = contact.entity.label, activeApp = appPkg ?: ctx.activeApp, activeAppLabel = appLabel ?: ctx.activeAppLabel),
                )
                is EntityExtractor.ContactResolution.Ambiguous -> clarifyContact(Intent.NAVIGATE, contact.options, step)
                is EntityExtractor.ContactResolution.Uncertain -> ClauseResult.Clarify(Intent.NAVIGATE, "منظورت ${contact.candidate.label} هست؟", MissingSlot.CONTACT, listOf(step), options = listOf(contact.candidate))
                EntityExtractor.ContactResolution.None -> ClauseResult.Clarify(Intent.NAVIGATE, if (kb.contactsReadable) "چت چه کسی را باز کنم؟" else NO_CONTACTS, MissingSlot.CONTACT, listOf(step))
            }
        }

        val openVerb = has(key, "(باز کن|بازکن|باز کنی|بازش کن|اجرا کن|اجراش کن|بالا بیار|بیار بالا|راه بنداز|بیار|برو|بریم|وارد شو|نشون بده|open)")

        // ---- settings page ----
        if (has(key, "(تنظیمات|ستینگ)") && openVerb || ex.findSettingsPage(key)?.let { has(key, "تنظیمات") } == true) {
            val page = ex.findSettingsPage(key.replace("تنظیمات", " ").trim())
            return steps(Intent.NAVIGATE, PlannedStep(ActionType.OPEN_SETTINGS, target = page?.value, params = buildMap { page?.label?.let { put(P_TARGET_LABEL, it) } }), entities = listOfNotNull(page))
        }

        // ---- site / URL ----
        if (openVerb || has(key, "(سایت|وبسایت)")) {
            ex.findSite(key)?.takeIf { has(key, "(سایت|وبسایت|آدرس|\\.)") || ex.findApp(toks) == null }?.let { site ->
                return steps(Intent.OPEN, PlannedStep(ActionType.OPEN_URL, target = site.value, params = mapOf(P_TARGET_LABEL to site.label)), entities = listOf(site))
            }
        }

        // ---- close ----
        if (has(key, "(ببند|ببندش|بسته کن|بستن|خارج شو|بیا بیرون|بیرون بیا|کیل کن)")) {
            val app = ex.findApp(toks)
            val target = app?.value ?: ctx.activeApp
            val label = app?.label ?: ctx.activeAppLabel
            if (target == null) return ClauseResult.Clarify(Intent.CLOSE, "کدام برنامه را ببندم؟", MissingSlot.APP, listOf(PlannedStep(ActionType.CLOSE_APP)))
            return steps(
                Intent.CLOSE, PlannedStep(ActionType.CLOSE_APP, target = target, params = mapOfNotNull(P_TARGET_LABEL to label)),
                entities = listOfNotNull(app), c = ctx.copy(activeApp = null, activeAppLabel = null),
            )
        }

        // ---- open app ----
        if (openVerb) {
            val app = ex.findApp(toks)
            if (app != null) {
                return steps(
                    Intent.OPEN, PlannedStep(ActionType.OPEN_APP, target = app.value, params = mapOf(P_TARGET_LABEL to app.label)),
                    entities = listOf(app), c = ctx.copy(activeApp = app.value, activeAppLabel = app.label),
                )
            }
            ex.findPlace(toks)?.let { place ->
                return steps(Intent.NAVIGATE, PlannedStep(ActionType.OPEN_URL, target = "geo:0,0?q=" + java.net.URLEncoder.encode(place.value, "UTF-8"), params = mapOf(P_TARGET_LABEL to place.label)), entities = listOf(place))
            }
            val candidate = ex.spans(toks, 2).firstOrNull { (_, s) -> !Text.hasVerb(s) && s !in Text.STOPWORDS }?.second
            if (candidate != null) {
                return ClauseResult.Clarify(Intent.OPEN, "برنامه «$candidate» را پیدا نکردم. اسم دیگری دارد؟", MissingSlot.APP, listOf(PlannedStep(ActionType.OPEN_APP)))
            }
        }

        // «تلگرام» alone after the wake word → open it
        if (toks.size <= 2) ex.findApp(toks)?.let { app ->
            return steps(Intent.OPEN, PlannedStep(ActionType.OPEN_APP, target = app.value, params = mapOf(P_TARGET_LABEL to app.label)), entities = listOf(app), c = ctx.copy(activeApp = app.value, activeAppLabel = app.label))
        }
        return ClauseResult.NoMatch
    }

    private fun clarifyContact(intent: Intent, options: List<Entity>, step: PlannedStep): ClauseResult.Clarify {
        val names = options.map { it.label }
        val q = if (names.size == 2) "منظورت ${names[0]} هست یا ${names[1]}؟" else "کدام؟ " + names.joinToString("، ")
        return ClauseResult.Clarify(intent, q, MissingSlot.CONTACT, listOf(step), options = options)
    }

    private fun extractQuery(clause: Clause, engine: String?): String? {
        val toks = clause.tokens
        val keys = toks.map { it.key }
        // «عبارت X رو جستجو کن»، «دنبال X بگرد»، «درباره X سرچ کن»
        val startMarkers = setOf("عبارت", "کلمه", "دنبال", "درباره", "دربارهی", "راجع", "راجبه", "برای")
        val endMarkers = setOf("رو", "را", "جستجو", "سرچ", "بگرد", "گوگل", "پیدا", "توی", "تو", "در")
        var start = keys.indexOfFirst { it in startMarkers }.let { if (it >= 0) it + 1 else 0 }
        if (start < keys.size && keys[start] == "به") start++
        // skip «توی گوگل»
        while (start < keys.size && (keys[start] in setOf("توی", "تو", "در", "داخل", "با") || keys[start] == engine || keys[start] in Lexicon.BROWSER_WORDS)) start++
        var end = keys.size
        for (i in keys.indices.reversed()) {
            if (i < start) break
            if (keys[i] in endMarkers || keys[i] == "کن" || keys[i] == "بزن") end = i else break
        }
        if (end <= start) return null
        val q = clause.rawBetween(start, end).trim().removeSuffix("رو").trim()
        return q.ifBlank { null }
    }

    private fun isMessenger(pkg: String) = pkg.contains("telegram") || pkg.contains("whatsapp") || pkg.contains("messag") ||
        pkg.contains("sms") || pkg.contains("bale") || pkg.contains("eitaa") || pkg.contains("rubika") || pkg.contains("soroush")

    private fun mapOfNotNull(vararg pairs: Pair<String, String?>): Map<String, String> =
        pairs.mapNotNull { (k, v) -> v?.let { k to it } }.toMap()

    companion object {
        private const val NO_CONTACTS = "به مخاطبین دسترسی ندارم. از تنظیمات اجازه‌ی مخاطبین را بده، بعد اسمش را بگو."
        val ZONE: ZoneId = ZoneId.systemDefault()
    }
}
