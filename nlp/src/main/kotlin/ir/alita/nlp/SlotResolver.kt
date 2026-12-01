package ir.alita.nlp

import ir.alita.core.domain.action.PlannedStep
import ir.alita.core.domain.nlp.Entity
import ir.alita.core.domain.nlp.KnowledgeSnapshot
import ir.alita.core.domain.nlp.MissingSlot

/** Fills a pending clarification with the user's follow-up answer. */
object SlotResolver {
    sealed interface Result {
        data class Filled(val steps: List<PlannedStep>, val entity: Entity?) : Result
        data class StillMissing(val question: String) : Result
    }

    fun fill(slot: MissingSlot, answer: String, steps: List<PlannedStep>, options: List<Entity>, kb: KnowledgeSnapshot): Result {
        val key = Text.key(answer).removePrefix("نه ").removePrefix("منظورم ").trim()
        val ex = EntityExtractor(kb)
        return when (slot) {
            MissingSlot.CONTACT -> {
                val chosen: Entity? = options.firstOrNull { Text.key(it.label) == key }
                    ?: options.firstOrNull { o -> Text.tokens(key).any { it.length > 2 && Text.key(o.label).contains(it) } }
                    ?: (if (key in setOf("بله", "آره", "اره", "درسته", "همون") && options.size == 1) options[0] else null)
                    ?: (ex.resolveContact(key) as? EntityExtractor.ContactResolution.Resolved)?.entity
                    ?: (ex.findContact(Text.tokens(key), ir.alita.core.domain.nlp.DialogueContext()) as? EntityExtractor.ContactResolution.Resolved)?.entity
                if (chosen == null) Result.StillMissing("این مخاطب را پیدا نکردم. نام کامل را بگویید.")
                else Result.Filled(fillFirst(steps) { it.copy(target = chosen.value, params = it.params + (PlannedStep.P_TARGET_LABEL to chosen.label)) }, chosen)
            }
            MissingSlot.MESSAGE_TEXT ->
                if (answer.isBlank()) Result.StillMissing(slot.question)
                else Result.Filled(fillFirst(steps) { it.copy(value = answer.trim()) }, null)
            MissingSlot.QUERY ->
                if (answer.isBlank()) Result.StillMissing(slot.question)
                else Result.Filled(fillFirst(steps) { it.copy(value = answer.trim()) }, null)
            MissingSlot.APP -> {
                val app = ex.resolveApp(key) ?: ex.findApp(Text.tokens(key))
                if (app == null) Result.StillMissing("این برنامه روی گوشی پیدا نشد.")
                else Result.Filled(fillFirst(steps) { it.copy(target = app.value, params = it.params + (PlannedStep.P_TARGET_LABEL to app.label)) }, app)
            }
            MissingSlot.TARGET -> Result.Filled(steps, null)
        }
    }

    /** Fills the last step that is missing its target/value (the clarified one). */
    private fun fillFirst(steps: List<PlannedStep>, f: (PlannedStep) -> PlannedStep): List<PlannedStep> {
        if (steps.isEmpty()) return steps
        val idx = steps.indexOfLast { it.target == null || it.value == null }.let { if (it < 0) steps.lastIndex else it }
        return steps.mapIndexed { i, s -> if (i == idx) f(s) else s }
    }
}
