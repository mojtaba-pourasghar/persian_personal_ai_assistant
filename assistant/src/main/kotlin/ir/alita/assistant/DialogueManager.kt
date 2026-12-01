package ir.alita.assistant

import ir.alita.core.common.TimeProvider
import ir.alita.core.domain.action.ActionType
import ir.alita.core.domain.action.PlannedStep
import ir.alita.core.domain.nlp.DialogueContext
import ir.alita.core.domain.nlp.Entity
import ir.alita.core.domain.nlp.EntityType
import ir.alita.core.domain.nlp.Intent
import ir.alita.core.domain.nlp.MissingSlot
import ir.alita.core.domain.nlp.NlpEngine
import ir.alita.core.domain.nlp.ParseResult
import ir.alita.core.domain.nlp.StructuredCommand
import ir.alita.core.domain.nlp.TeachRequest
import ir.alita.core.domain.nlp.Utterance
import ir.alita.nlp.SlotResolver
import ir.alita.nlp.Text
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/** Result of one conversational turn. */
data class Turn(
    val reply: String,
    /** The assistant asked a question: listen again without requiring the wake word. */
    val expectsReply: Boolean = false,
    val report: ExecutionReport? = null,
    val intent: Intent? = null,
)

/** Events the runtime surfaces to the state machine/UI while a plan runs. */
fun interface ExecutionObserver {
    fun onStep(index: Int, count: Int, step: PlannedStep)
}

/**
 * Multi-turn dialogue: pending clarifications and learning proposals, slot filling, context
 * tracking for pronouns, learning from corrections, and plan execution.
 */
@Singleton
class DialogueManager @Inject constructor(
    private val nlp: NlpEngine,
    private val knowledge: KnowledgeProvider,
    private val planner: TaskPlanner,
    private val executor: ExecutionManager,
    private val learning: LearningStore,
    private val recorder: ExecutionRecorder,
    private val time: TimeProvider,
) {
    private sealed interface Pending {
        data class Clarification(
            val question: String,
            val command: StructuredCommand,
            val slot: MissingSlot,
            val options: List<Entity>,
            val heardKey: String?,
            val utterance: String,
        ) : Pending

        data class TeachConfirm(val request: TeachRequest) : Pending
    }

    private val mutex = Mutex()
    private var pending: Pending? = null
    var context: DialogueContext = DialogueContext()
        private set

    val isAwaitingReply: Boolean get() = pending != null

    fun reset() {
        pending = null
        context = DialogueContext()
    }

    suspend fun handle(
        utterance: Utterance,
        voiceVerified: Boolean,
        shortReplies: Boolean,
        mediumNeedsSpokenConfirm: Boolean,
        observer: ExecutionObserver = ExecutionObserver { _, _, _ -> },
    ): Turn = mutex.withLock {
        val now = time.nowMillis()
        if (!context.isFresh(now)) context = DialogueContext()
        recorder.conversation("USER", utterance.text, null)
        val kb = knowledge.snapshot()
        val parsed = nlp.parse(utterance, context, kb)

        val turn = when (val p = pending) {
            is Pending.Clarification -> onClarification(p, utterance, parsed, voiceVerified, shortReplies, mediumNeedsSpokenConfirm, observer)
            is Pending.TeachConfirm -> onTeachConfirm(p, parsed, utterance, voiceVerified, shortReplies, mediumNeedsSpokenConfirm, observer)
            null -> onNew(parsed, utterance, voiceVerified, shortReplies, mediumNeedsSpokenConfirm, observer)
        }
        recorder.conversation("ASSISTANT", turn.reply, turn.intent)
        turn
    }

    private suspend fun onNew(
        parsed: ParseResult, utterance: Utterance, verified: Boolean, short: Boolean, mediumSpoken: Boolean, observer: ExecutionObserver,
    ): Turn = when (parsed) {
        is ParseResult.Understood -> run(parsed.command, utterance.text, verified, short, mediumSpoken, observer)
        is ParseResult.NeedsClarification -> {
            pending = Pending.Clarification(parsed.question, parsed.partial, parsed.slot, parsed.options, parsed.options.firstOrNull()?.raw?.let(Text::key), utterance.text)
            Turn(parsed.question, expectsReply = true, intent = parsed.partial.intent)
        }
        is ParseResult.Teach -> {
            if (!verified) Turn("فقط صاحب گوشی می‌تواند به من چیزی یاد بدهد.")
            else {
                pending = Pending.TeachConfirm(parsed.request)
                Turn(parsed.request.confirmationQuestion, expectsReply = true, intent = Intent.TEACH)
            }
        }
        is ParseResult.Reply -> when (parsed.intent) {
            Intent.LISTEN -> Turn(ResponseComposer.LISTENING, expectsReply = true, intent = Intent.LISTEN)
            Intent.CANCEL -> Turn(ResponseComposer.OK, intent = Intent.CANCEL)
            else -> Turn(ResponseComposer.NOTHING_TO_CONFIRM, intent = parsed.intent)
        }
        is ParseResult.NotUnderstood -> Turn(ResponseComposer.NOT_UNDERSTOOD, expectsReply = true, intent = Intent.UNKNOWN)
    }

    private suspend fun onClarification(
        p: Pending.Clarification, utterance: Utterance, parsed: ParseResult, verified: Boolean, short: Boolean, mediumSpoken: Boolean, observer: ExecutionObserver,
    ): Turn {
        // A brand-new full command overrides the pending question.
        if (parsed is ParseResult.Understood && parsed.command.steps.isNotEmpty() && p.slot != MissingSlot.MESSAGE_TEXT && p.slot != MissingSlot.QUERY) {
            pending = null
            return run(parsed.command, utterance.text, verified, short, mediumSpoken, observer)
        }
        if (parsed is ParseResult.Reply && parsed.intent == Intent.CANCEL) {
            pending = null
            return Turn(ResponseComposer.OK, intent = Intent.CANCEL)
        }
        if (p.slot == MissingSlot.TARGET) { // «بقیه را انجام بدهم؟»
            pending = null
            return if (parsed is ParseResult.Reply && parsed.intent == Intent.CONFIRM) run(p.command, p.utterance, verified, short, mediumSpoken, observer)
            else Turn(ResponseComposer.OK)
        }
        // «بله» to «منظورت علی احمدی هست؟»
        val answer = if (parsed is ParseResult.Reply && parsed.intent == Intent.CONFIRM && p.options.size == 1) p.options[0].label else utterance.text
        if (parsed is ParseResult.Reply && parsed.intent == Intent.DENY && Text.tokens(Text.key(utterance.text)).size <= 1) {
            return Turn("پس منظورت کیست؟", expectsReply = true)
        }
        val kb = knowledge.snapshot()
        return when (val r = SlotResolver.fill(p.slot, answer, p.command.steps, p.options, kb)) {
            is SlotResolver.Result.StillMissing -> Turn(r.question, expectsReply = true)
            is SlotResolver.Result.Filled -> {
                pending = null
                // Learning from correction: «علی» meant «علی احمدی».
                val chosen = r.entity
                if (chosen != null && chosen.type == EntityType.CONTACT && p.heardKey != null) {
                    val wrong = p.options.firstOrNull()?.value ?: ""
                    learning.recordCorrection(p.heardKey, EntityType.CONTACT, wrong, chosen.value)
                }
                val cmd = p.command.copy(steps = r.steps)
                // The filled command may still miss the message text.
                val needsText = cmd.steps.lastOrNull()?.let { it.action == ActionType.SEND_MESSAGE && it.value.isNullOrBlank() } == true
                if (needsText) {
                    pending = Pending.Clarification(MissingSlot.MESSAGE_TEXT.question, cmd, MissingSlot.MESSAGE_TEXT, emptyList(), null, p.utterance)
                    Turn(MissingSlot.MESSAGE_TEXT.question, expectsReply = true)
                } else {
                    run(cmd, p.utterance, verified, short, mediumSpoken, observer)
                }
            }
        }
    }

    private suspend fun onTeachConfirm(
        p: Pending.TeachConfirm, parsed: ParseResult, utterance: Utterance, verified: Boolean, short: Boolean, mediumSpoken: Boolean, observer: ExecutionObserver,
    ): Turn {
        pending = null
        return when {
            parsed is ParseResult.Reply && parsed.intent == Intent.CONFIRM -> {
                learning.save(p.request)
                Turn(ResponseComposer.LEARNED, intent = Intent.TEACH)
            }
            parsed is ParseResult.Reply && (parsed.intent == Intent.DENY || parsed.intent == Intent.CANCEL) ->
                Turn(ResponseComposer.NOT_SAVED, intent = Intent.TEACH)
            else -> onNew(parsed, utterance, verified, short, mediumSpoken, observer)
        }
    }

    private suspend fun run(
        command: StructuredCommand, utterance: String, verified: Boolean, short: Boolean, mediumSpoken: Boolean, observer: ExecutionObserver,
    ): Turn {
        val plan = when (val r = planner.plan(command, utterance)) {
            is TaskPlanner.Result.Missing -> return Turn(r.message)
            is TaskPlanner.Result.Ready -> r.plan
        }
        val report = executor.execute(plan, verified, mediumSpoken) { i, s -> observer.onStep(i, plan.steps.size, s) }
        updateContext(report)
        if (report.succeeded) {
            learning.recordExample(utterance, command.intent)
        }
        return Turn(ResponseComposer.compose(report, short), report = report, intent = command.intent)
    }

    private fun updateContext(report: ExecutionReport) {
        var c = context
        for (o in report.outcomes.filter { it.status == StepStatus.SUCCESS || it.status == StepStatus.UNCERTAIN }) {
            val s = o.step
            c = when (s.action) {
                ActionType.OPEN_APP -> c.copy(activeApp = s.target, activeAppLabel = s.targetLabel)
                ActionType.CLOSE_APP, ActionType.GO_HOME -> c.copy(activeApp = null, activeAppLabel = null)
                ActionType.OPEN_CHAT -> c.copy(
                    activeApp = s.params[PlannedStep.P_APP] ?: c.activeApp,
                    activeAppLabel = s.params[PlannedStep.P_APP_LABEL] ?: c.activeAppLabel,
                    lastContact = s.target, lastContactLabel = s.targetLabel,
                )
                ActionType.SEND_MESSAGE, ActionType.READ_MESSAGES, ActionType.DIAL_CONTACT ->
                    if (s.target != null) c.copy(lastContact = s.target, lastContactLabel = s.targetLabel) else c
                else -> c
            }
        }
        context = c.copy(updatedAtMillis = time.nowMillis(), lastIntent = null)
    }
}
