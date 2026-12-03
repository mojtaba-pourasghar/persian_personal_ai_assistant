package ir.alita.assistant.brain

import ir.alita.core.domain.action.ActionType
import ir.alita.core.domain.action.PlannedStep
import ir.alita.core.domain.nlp.DialogueContext
import ir.alita.core.domain.nlp.Intent
import ir.alita.core.domain.nlp.KnowledgeSnapshot
import ir.alita.core.domain.nlp.NlpEngine
import ir.alita.core.domain.nlp.ParseResult
import ir.alita.core.domain.nlp.Utterance

/** Wire format between the phone and the LLM server (OpenAI-compatible chat completions). */
object BrainProtocol {

    /**
     * Actions the server may ask for. Deleting files, security settings, typing into other apps,
     * payments and secrets are deliberately absent: the model can never trigger them.
     */
    val ALLOWED: List<ActionType> = listOf(
        ActionType.OPEN_APP, ActionType.CLOSE_APP, ActionType.GO_BACK, ActionType.GO_HOME,
        ActionType.OPEN_CALENDAR, ActionType.OPEN_CHAT, ActionType.OPEN_URL, ActionType.WEB_SEARCH,
        ActionType.READ_NOTIFICATIONS, ActionType.READ_MESSAGES, ActionType.READ_REMINDERS,
        ActionType.TELL_TIME, ActionType.TELL_DATE, ActionType.TELL_BATTERY,
        ActionType.SEND_MESSAGE, ActionType.DIAL_CONTACT, ActionType.SET_VOLUME,
        ActionType.MEDIA_PLAY_PAUSE, ActionType.TOGGLE_DND, ActionType.OPEN_SETTINGS, ActionType.WAIT,
    )

    val SYSTEM_PROMPT: String = """
You are Alita (آلیتا), a warm, witty Persian voice companion on the user's Android phone, like JARVIS.
Speak natural colloquial Persian (فارسی محاوره‌ای). Be brief: at most 15 words, no lists, no emoji, no markdown.
Reply ONLY with JSON: {"reply":"<spoken words>","actions":[{"action":"<NAME>","target":"<name>","text":"<value>"}],"ask":false}
Rules:
- Add actions ONLY when the user asks you to do something on the phone. Otherwise "actions":[].
- target/text must be words the user actually said. Never invent contacts, apps, or messages.
- For the user's own calendar, messages, notifications, battery, time or date, use the action; never guess the answer.
- "ask" is true only when your reply is a question.
- You cannot pay, transfer money, delete files, or read passwords/codes; say so kindly with "actions":[].
Actions:
OPEN_APP target=app | CLOSE_APP target=app | GO_BACK | GO_HOME | OPEN_CALENDAR
OPEN_CHAT target=contact | SEND_MESSAGE target=contact text=message | DIAL_CONTACT target=contact
READ_MESSAGES target=contact or empty | READ_NOTIFICATIONS | READ_REMINDERS text=0 today, 1 tomorrow
WEB_SEARCH text=query | OPEN_URL target=https://... | OPEN_SETTINGS target=page (وای فای، بلوتوث، صدا، باتری، …)
SET_VOLUME target=music|ring|alarm text=up|down|mute|unmute|max|50% | MEDIA_PLAY_PAUSE text=play|pause|next|previous
TOGGLE_DND text=on|off | TELL_TIME | TELL_DATE | TELL_BATTERY | WAIT text=seconds
Examples:
«یه سر به تلگرام بزنیم» → {"reply":"باشه، تلگرام رو باز می‌کنم.","actions":[{"action":"OPEN_APP","target":"تلگرام"}],"ask":false}
«فردا چی کار دارم» → {"reply":"الان برنامه‌ی فردات رو می‌خونم.","actions":[{"action":"READ_REMINDERS","text":"1"}],"ask":false}
«به بابا بگو دیر میام» → {"reply":"باشه.","actions":[{"action":"SEND_MESSAGE","target":"بابا","text":"دیر میام"}],"ask":false}
«خیلی خسته‌ام» → {"reply":"خسته نباشی! یه چای بخور و ده دقیقه استراحت کن. آهنگ آروم بذارم؟","actions":[],"ask":true}
«یه آهنگ بذار و صداشو زیاد کن» → {"reply":"چشم.","actions":[{"action":"MEDIA_PLAY_PAUSE","text":"play"},{"action":"SET_VOLUME","target":"music","text":"up"}],"ask":false}
""".trim()

    /** OpenAI-compatible body for llama.cpp `llama-server` (JSON mode, Qwen3 thinking off). */
    fun requestBody(r: BrainRequest, model: String = "alita"): String {
        val ctx = buildString {
            append("زمان: ").append(r.nowText)
            r.activeApp?.let { append(" | برنامه‌ی باز: ").append(it) }
            r.lastContact?.let { append(" | آخرین مخاطب: ").append(it) }
        }
        val messages = buildList {
            add(mapOf("role" to "system", "content" to SYSTEM_PROMPT + "\n" + ctx))
            for (t in r.history.takeLast(6)) {
                add(mapOf("role" to "user", "content" to t.user))
                add(mapOf("role" to "assistant", "content" to encode(BrainAnswer(t.assistant))))
            }
            add(mapOf("role" to "user", "content" to r.utterance))
        }
        return Json.write(
            mapOf(
                "model" to model,
                "messages" to messages,
                "temperature" to 0.4,
                "max_tokens" to 220,
                "stream" to false,
                "cache_prompt" to true,
                "response_format" to mapOf("type" to "json_object"),
                "chat_template_kwargs" to mapOf("enable_thinking" to false),
            ),
        )
    }

    /** Extracts the assistant message from a chat-completions response. */
    fun contentOf(responseJson: String): String? = runCatching {
        val root = Json.parse(responseJson) as Map<*, *>
        val choice = (root["choices"] as List<*>).first() as Map<*, *>
        (choice["message"] as Map<*, *>)["content"] as String
    }.getOrNull()

    /** Lenient: tolerates prose/fences around the JSON, unknown or forbidden actions are dropped. */
    fun parseAnswer(content: String): BrainAnswer? {
        val cleaned = content.replace(Regex("(?s)<think>.*?</think>"), "")
        val raw = Json.extractObject(cleaned)
        val obj = raw?.let { runCatching { Json.parse(it) as Map<*, *> }.getOrNull() }
            ?: return cleaned.trim().takeIf { it.isNotEmpty() && '{' !in it }?.let { BrainAnswer(it.take(400)) }
        val reply = (obj["reply"] as? String)?.trim().orEmpty()
        val actions = (obj["actions"] as? List<*>).orEmpty().mapNotNull { a ->
            val m = a as? Map<*, *> ?: return@mapNotNull null
            val type = ActionType.fromName((m["action"] as? String)?.trim()?.uppercase() ?: return@mapNotNull null)
                ?.takeIf { it in ALLOWED } ?: return@mapNotNull null
            BrainAction(type, (m["target"] as? String)?.trim()?.ifEmpty { null }, scalar(m["text"]))
        }.take(5)
        val ask = obj["ask"] == true
        if (reply.isEmpty() && actions.isEmpty()) return null
        return BrainAnswer(reply, actions, ask)
    }

    private fun scalar(v: Any?): String? = when (v) {
        is String -> v.trim().ifEmpty { null }
        is Number -> v.toDouble().let { if (it == Math.floor(it)) it.toLong().toString() else it.toString() }
        else -> null
    }

    fun encode(a: BrainAnswer): String = Json.write(
        mapOf(
            "reply" to a.reply,
            "actions" to a.actions.map { x ->
                buildMap {
                    put("action", x.action.name)
                    x.target?.let { put("target", it) }
                    x.text?.let { put("text", it) }
                }
            },
            "ask" to a.ask,
        ),
    )
}

/**
 * Turns server actions into phone steps. Anything that names an app, contact or settings page
 * is rephrased as a simple Persian command and resolved by the on-phone parser, so contact
 * lookup, Finglish matching, clarification («کدوم علی؟») and risk rules stay exactly the same.
 */
class BrainPlanner(private val nlp: NlpEngine) {

    sealed interface Result {
        data class Steps(val steps: List<PlannedStep>, val intent: Intent) : Result
        data class Clarify(val question: ParseResult.NeedsClarification) : Result
        data object Nothing : Result
    }

    fun plan(answer: BrainAnswer, context: DialogueContext, kb: KnowledgeSnapshot): Result {
        val steps = mutableListOf<PlannedStep>()
        var intent: Intent? = null
        for (a in answer.actions) {
            val direct = direct(a)
            if (direct != null) {
                steps += direct
                intent = intent ?: intentOf(a.action)
                continue
            }
            val phrase = canonical(a) ?: continue
            when (val r = nlp.parse(Utterance(phrase), context, kb)) {
                is ParseResult.Understood -> {
                    val wanted = r.command.steps.filter { it.action == a.action || a.action == ActionType.OPEN_SETTINGS }
                    steps += wanted.ifEmpty { r.command.steps }
                    intent = intent ?: r.command.intent
                }
                is ParseResult.NeedsClarification -> if (steps.isEmpty()) return Result.Clarify(r)
                else -> Unit
            }
        }
        return if (steps.isEmpty()) Result.Nothing else Result.Steps(steps, intent ?: Intent.UNKNOWN)
    }

    companion object {
        private val STREAMS = setOf("music", "ring", "alarm", "auto")
        private val LEVEL = Regex("^(up|down|mute|unmute|max|\\d{1,3}%?)$")
        private val MEDIA = setOf("play", "pause", "next", "previous")
        private val DIGITS = Regex("[۰-۹٠-٩]")

        private fun latinDigits(s: String) = DIGITS.replace(s) { m ->
            val c = m.value[0]
            ((if (c in '۰'..'۹') c - '۰' else c - '٠') + '0'.code).toChar().toString()
        }

        fun direct(a: BrainAction): PlannedStep? {
            val text = a.text?.let(::latinDigits)?.lowercase()
            return when (a.action) {
                ActionType.GO_BACK, ActionType.GO_HOME, ActionType.OPEN_CALENDAR, ActionType.READ_NOTIFICATIONS,
                ActionType.TELL_TIME, ActionType.TELL_DATE, ActionType.TELL_BATTERY,
                -> PlannedStep(a.action)
                ActionType.READ_REMINDERS -> PlannedStep(a.action, value = text?.toIntOrNull()?.coerceIn(0, 7)?.toString() ?: "0")
                ActionType.WEB_SEARCH -> a.text?.takeIf { it.isNotBlank() }?.let { PlannedStep(a.action, value = it) }
                ActionType.OPEN_URL -> a.target?.trim()?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
                    ?.let { PlannedStep(a.action, target = it, params = mapOf(PlannedStep.P_TARGET_LABEL to it.substringAfter("://").substringBefore('/'))) }
                ActionType.SET_VOLUME -> {
                    val stream = a.target?.lowercase()?.takeIf { it in STREAMS } ?: "auto"
                    text?.takeIf { LEVEL.matches(it) }?.let { PlannedStep(a.action, target = stream, value = it) }
                }
                ActionType.MEDIA_PLAY_PAUSE -> PlannedStep(a.action, value = text?.takeIf { it in MEDIA } ?: "play")
                ActionType.TOGGLE_DND -> PlannedStep(a.action, value = if (text == "off") "off" else "on")
                ActionType.WAIT -> PlannedStep(a.action, value = (text?.toIntOrNull() ?: 1).coerceIn(1, 60).toString())
                else -> null
            }
        }

        /** Phrases the on-phone parser is tested to understand. */
        fun canonical(a: BrainAction): String? {
            val t = a.target?.replace(Regex("[«»\"\u064B-\u0652\u0670]"), "")?.trim()?.ifEmpty { null }
            return when (a.action) {
                ActionType.OPEN_APP -> t?.let { "$it رو باز کن" }
                ActionType.CLOSE_APP -> t?.let { "$it رو ببند" }
                ActionType.OPEN_CHAT -> t?.let { "برو توی چت $it" }
                ActionType.READ_MESSAGES -> if (t != null) "آخرین پیام $t رو بخون" else "پیام‌های جدیدم رو بخون"
                ActionType.SEND_MESSAGE -> when {
                    t == null -> "پیام بده"
                    a.text.isNullOrBlank() -> "به $t پیام بده"
                    else -> "به $t پیام بده که ${a.text.trim()}"
                }
                ActionType.DIAL_CONTACT -> t?.let { "به $it زنگ بزن" }
                ActionType.OPEN_SETTINGS -> if (t != null) "برو توی تنظیمات $t" else "برو توی تنظیمات"
                else -> null
            }
        }

        fun intentOf(a: ActionType): Intent = when (a) {
            ActionType.OPEN_APP, ActionType.OPEN_CALENDAR, ActionType.OPEN_URL -> Intent.OPEN
            ActionType.CLOSE_APP -> Intent.CLOSE
            ActionType.GO_BACK -> Intent.BACK
            ActionType.GO_HOME -> Intent.HOME
            ActionType.WEB_SEARCH -> Intent.SEARCH
            ActionType.READ_NOTIFICATIONS, ActionType.READ_MESSAGES, ActionType.READ_REMINDERS -> Intent.READ
            ActionType.TELL_TIME, ActionType.TELL_DATE, ActionType.TELL_BATTERY -> Intent.INFO
            ActionType.SET_VOLUME, ActionType.TOGGLE_DND -> Intent.SET
            ActionType.MEDIA_PLAY_PAUSE -> Intent.MEDIA
            else -> Intent.UNKNOWN
        }
    }
}
