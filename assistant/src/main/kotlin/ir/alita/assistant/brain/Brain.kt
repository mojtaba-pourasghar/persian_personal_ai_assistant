package ir.alita.assistant.brain

import ir.alita.core.domain.action.ActionType

/*
 * Hybrid brain: the on-phone parser handles everything it can (instant, offline). Only what it
 * does not understand goes to the owner's own LLM server (Qwen via llama.cpp). Every server
 * answer that worked is remembered on the phone, so the same request runs offline next time and
 * the phone needs the server less and less.
 */

/** One action the server asks for. Names are resolved on the phone (contacts never leave it). */
data class BrainAction(
    val action: ActionType,
    /** App, contact, settings page, URL or volume stream, as the user said it. */
    val target: String? = null,
    /** Message text, search query, level, seconds… */
    val text: String? = null,
)

data class BrainAnswer(
    val reply: String,
    val actions: List<BrainAction> = emptyList(),
    /** The server asked the user something: keep listening for the answer. */
    val ask: Boolean = false,
)

data class BrainTurn(val user: String, val assistant: String)

data class BrainRequest(
    val utterance: String,
    val history: List<BrainTurn>,
    val nowText: String,
    val activeApp: String?,
    val lastContact: String?,
)

sealed interface BrainResult {
    data class Answer(val answer: BrainAnswer) : BrainResult
    /** No internet / server unreachable. */
    data object Offline : BrainResult
    /** Disabled in settings, not configured, or the server returned garbage. */
    data object Unavailable : BrainResult
}

/** The owner's LLM server. */
interface CloudBrain {
    suspend fun ask(request: BrainRequest): BrainResult
}

/** Encrypted on-phone memory of server answers that worked (utterance key → answer JSON). */
interface BrainMemory {
    suspend fun recall(key: String): String?
    suspend fun remember(key: String, answerJson: String)
}

object NoCloudBrain : CloudBrain {
    override suspend fun ask(request: BrainRequest): BrainResult = BrainResult.Unavailable
}

class InMemoryBrainMemory : BrainMemory {
    private val map = LinkedHashMap<String, String>()
    override suspend fun recall(key: String): String? = synchronized(map) { map[key] }
    override suspend fun remember(key: String, answerJson: String) { synchronized(map) { map[key] = answerJson } }
}
