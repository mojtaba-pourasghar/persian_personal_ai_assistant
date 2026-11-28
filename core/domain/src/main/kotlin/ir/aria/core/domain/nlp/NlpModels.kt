package ir.aria.core.domain.nlp

import ir.aria.core.domain.action.PlannedStep

enum class Intent { OPEN, CLOSE, NAVIGATE, READ, SEARCH, SEND, DELETE, CALL, SET, RUN_WORKFLOW, CONFIRM, DENY, CANCEL, UNKNOWN }

enum class EntityType { APP, CONTACT, TIME, DATE, MESSAGE_TEXT, FILE_NAME, URL, QUERY, NUMBER, PLACE }

data class Entity(val type: EntityType, val raw: String, val value: String, val confidence: Float)

data class Utterance(val text: String, val alternatives: List<String> = emptyList())

data class StructuredCommand(
    val intent: Intent,
    val entities: List<Entity>,
    val confidence: Float,
    val steps: List<PlannedStep>,
)

sealed interface ParseResult {
    data class Understood(val command: StructuredCommand) : ParseResult
    /** Missing slot or ambiguous entity → ask the user (e.g. «منظورت علی احمدی هست؟»). */
    data class NeedsClarification(val question: String, val partial: StructuredCommand) : ParseResult
    data class NotUnderstood(val normalizedText: String) : ParseResult
}

/** Short-term dialogue memory used for pronoun/ellipsis resolution («بهش»، «اون برنامه»). */
data class DialogueContext(
    val activeApp: String? = null,
    val lastContact: String? = null,
    val lastObject: String? = null,
    val lastIntent: Intent? = null,
    val updatedAtMillis: Long = 0,
)

interface NlpEngine {
    fun parse(utterance: Utterance, context: DialogueContext): ParseResult
}
