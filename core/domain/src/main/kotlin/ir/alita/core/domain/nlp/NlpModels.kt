package ir.alita.core.domain.nlp

import ir.alita.core.domain.action.PlannedStep
import ir.alita.core.domain.learning.LearnedTargetType

enum class Intent {
    OPEN, CLOSE, NAVIGATE, BACK, HOME, READ, SEARCH, SEND, DELETE, CALL, SET, MEDIA,
    INFO, RUN_WORKFLOW, TEACH, CONFIRM, DENY, CANCEL, LISTEN, UNKNOWN,
}

enum class EntityType { APP, CONTACT, TIME, DATE, MESSAGE_TEXT, FILE_NAME, URL, QUERY, NUMBER, PLACE, SETTING, LEVEL }

data class Entity(
    val type: EntityType,
    val raw: String,
    val value: String,
    val confidence: Float,
    val label: String = value,
)

data class Utterance(val text: String, val alternatives: List<String> = emptyList())

data class StructuredCommand(
    val intent: Intent,
    val entities: List<Entity>,
    val confidence: Float,
    val steps: List<PlannedStep>,
    val normalizedText: String = "",
)

/** A request to learn something; always requires the user's explicit confirmation. */
sealed interface TeachRequest {
    val confirmationQuestion: String

    data class Alias(val spoken: String, val type: LearnedTargetType, val value: String, val label: String) : TeachRequest {
        override val confirmationQuestion get() = "یاد بگیرم که وقتی می‌گی «$spoken» منظورت «$label» است؟"
    }

    data class Workflow(val name: String, val triggers: List<String>, val steps: List<PlannedStep>) : TeachRequest {
        override val confirmationQuestion get() =
            "می‌خواهید این عملیات را با عنوان «$name» ذخیره کنم؟ (${steps.size} مرحله)"
    }

    data class Preference(val key: String, val label: String, val value: String) : TeachRequest {
        override val confirmationQuestion get() = "ذخیره کنم که «$label» برای شما «$value» است؟"
    }
}

enum class MissingSlot(val question: String) {
    CONTACT("به چه کسی؟"),
    MESSAGE_TEXT("چه پیامی بفرستم؟"),
    APP("کدام برنامه؟"),
    QUERY("دنبال چه چیزی بگردم؟"),
    TARGET("منظورت کدام است؟"),
}

sealed interface ParseResult {
    data class Understood(val command: StructuredCommand) : ParseResult

    /** Missing slot or ambiguous entity → ask the user (e.g. «منظورت علی احمدی هست؟»). */
    data class NeedsClarification(
        val question: String,
        val partial: StructuredCommand,
        val slot: MissingSlot,
        val options: List<Entity> = emptyList(),
    ) : ParseResult

    data class Teach(val request: TeachRequest) : ParseResult
    data class Reply(val intent: Intent) : ParseResult
    data class NotUnderstood(val normalizedText: String) : ParseResult
}

/** Short-term dialogue memory used for pronoun/ellipsis resolution («بهش»، «اون برنامه»). */
data class DialogueContext(
    val activeApp: String? = null,
    val activeAppLabel: String? = null,
    val lastContact: String? = null,
    val lastContactLabel: String? = null,
    val lastObject: String? = null,
    val lastIntent: Intent? = null,
    val updatedAtMillis: Long = 0,
) {
    fun isFresh(now: Long, ttlMillis: Long = 5 * 60_000): Boolean = now - updatedAtMillis <= ttlMillis
}

/* ---------------- Knowledge used by the parser (snapshot, no I/O inside NLP) ---------------- */

data class AppEntry(val packageName: String, val label: String)
data class ContactEntry(val id: String, val name: String, val phones: List<String> = emptyList())
data class AliasEntry(val key: String, val type: LearnedTargetType, val value: String, val label: String)
data class CorrectionEntry(val heardKey: String, val type: EntityType, val correctValue: String, val count: Int)
data class TriggerEntry(val commandId: Long, val commandName: String, val key: String)

data class KnowledgeSnapshot(
    val apps: List<AppEntry> = emptyList(),
    val contacts: List<ContactEntry> = emptyList(),
    /** False when the contacts permission is missing (so «not found» would be misleading). */
    val contactsReadable: Boolean = true,
    val aliases: List<AliasEntry> = emptyList(),
    val corrections: List<CorrectionEntry> = emptyList(),
    val triggers: List<TriggerEntry> = emptyList(),
    val preferences: Map<String, String> = emptyMap(),
    val nowMillis: Long = System.currentTimeMillis(),
    val zoneId: String = java.time.ZoneId.systemDefault().id,
)

interface NlpEngine {
    fun parse(utterance: Utterance, context: DialogueContext, knowledge: KnowledgeSnapshot): ParseResult
}
