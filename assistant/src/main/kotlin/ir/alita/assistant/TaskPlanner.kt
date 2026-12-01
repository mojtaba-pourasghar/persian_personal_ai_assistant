package ir.alita.assistant

import ir.alita.core.domain.action.ActionType
import ir.alita.core.domain.action.PlannedStep
import ir.alita.core.domain.action.PlannedStep.Companion.P_APP
import ir.alita.core.domain.action.PlannedStep.Companion.P_ENGINE
import ir.alita.core.domain.nlp.StructuredCommand
import ir.alita.nlp.Lexicon
import javax.inject.Inject

/**
 * Turns understood commands into an executable plan:
 *  • expands learned workflows («شروع کار» → its stored steps),
 *  • prefers robust intents over UI automation by folding sequences such as
 *    [OPEN_APP(browser), OPEN_URL(google), WEB_SEARCH(q)] into one search intent in that browser,
 *  • drops redundant steps (opening an app right before opening a chat in it).
 */
class TaskPlanner @Inject constructor(private val commands: CommandStore) {

    sealed interface Result {
        data class Ready(val plan: Plan) : Result
        data class Missing(val message: String) : Result
    }

    suspend fun plan(command: StructuredCommand, utterance: String): Result {
        val expanded = mutableListOf<PlanStep>()
        var commandId: Long? = null
        var title = utterance
        for (s in command.steps) {
            val wfId = s.params["workflowId"]?.toLongOrNull()
            if (wfId != null) {
                val wf = commands.workflow(wfId) ?: return Result.Missing("فرمان «${s.value}» پیدا نشد یا غیرفعال است.")
                expanded += wf.steps
                commandId = wf.id
                title = wf.name
            } else {
                expanded += PlanStep(s)
            }
        }
        if (commandId == null) title = titleFor(expanded)
        return Result.Ready(Plan(title, utterance, optimize(expanded), commandId))
    }

    fun optimize(steps: List<PlanStep>): List<PlanStep> {
        val out = mutableListOf<PlanStep>()
        var i = 0
        while (i < steps.size) {
            val cur = steps[i].step
            val next = steps.getOrNull(i + 1)?.step
            val third = steps.getOrNull(i + 2)?.step
            // [OPEN_APP(browser)] [OPEN_URL(engine home)] [WEB_SEARCH] → WEB_SEARCH(in browser, engine)
            if (cur.action == ActionType.OPEN_APP && isBrowser(cur) && next?.action == ActionType.OPEN_URL && third?.action == ActionType.WEB_SEARCH) {
                out += PlanStep(third.copy(params = third.params + engineFor(next) + (P_APP to cur.target!!)), steps[i + 2].continueOnFailure)
                i += 3; continue
            }
            if (cur.action == ActionType.OPEN_URL && next?.action == ActionType.WEB_SEARCH) {
                out += PlanStep(next.copy(params = next.params + engineFor(cur) + browserOf(out)), steps[i + 1].continueOnFailure)
                i += 2; continue
            }
            if (cur.action == ActionType.OPEN_APP && isBrowser(cur) && (next?.action == ActionType.OPEN_URL || next?.action == ActionType.WEB_SEARCH)) {
                out += PlanStep(next.copy(params = next.params + (P_APP to cur.target!!)), steps[i + 1].continueOnFailure)
                i += 2; continue
            }
            if (cur.action == ActionType.OPEN_APP && next?.action == ActionType.OPEN_CHAT && next.params[P_APP] == cur.target) {
                out += steps[i + 1]
                i += 2; continue
            }
            out += steps[i]
            i++
        }
        return out
    }

    private fun isBrowser(s: PlannedStep): Boolean {
        val t = s.target ?: return false
        return t == Lexicon.BROWSER || listOf("chrome", "firefox", "browser", "opera", "brave", "edge", "samsung.android.app.sbrowser").any { t.contains(it) }
    }

    private fun engineFor(urlStep: PlannedStep): Map<String, String> {
        val url = urlStep.target ?: return emptyMap()
        val name = Lexicon.SITES.entries.firstOrNull { it.value == url }?.key ?: return emptyMap()
        return Lexicon.SEARCH_ENGINES[name]?.let { mapOf(P_ENGINE to it) } ?: emptyMap()
    }

    private fun browserOf(previous: List<PlanStep>): Map<String, String> =
        previous.lastOrNull { it.step.action == ActionType.OPEN_APP && isBrowser(it.step) }?.step?.target?.let { mapOf(P_APP to it) } ?: emptyMap()

    private fun titleFor(steps: List<PlanStep>): String =
        steps.joinToString(" + ") { s -> s.step.action.label + (s.step.targetLabel?.let { " $it" } ?: "") }.take(80)
}
