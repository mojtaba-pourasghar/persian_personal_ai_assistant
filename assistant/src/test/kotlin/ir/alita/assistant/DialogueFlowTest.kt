package ir.alita.assistant

import ir.alita.assistant.brain.BrainAction
import ir.alita.assistant.brain.BrainAnswer
import ir.alita.assistant.brain.BrainRequest
import ir.alita.assistant.brain.BrainResult
import ir.alita.assistant.brain.CloudBrain
import ir.alita.assistant.brain.InMemoryBrainMemory
import ir.alita.core.common.TimeProvider
import ir.alita.core.domain.action.ActionType
import ir.alita.core.domain.action.PlannedStep
import ir.alita.core.domain.action.RiskPolicy
import ir.alita.core.domain.action.Skill
import ir.alita.core.domain.action.SkillRegistry
import ir.alita.core.domain.action.SkillState
import ir.alita.core.domain.action.StepResult
import ir.alita.core.domain.nlp.AppEntry
import ir.alita.core.domain.nlp.ContactEntry
import ir.alita.core.domain.nlp.EntityType
import ir.alita.core.domain.nlp.Intent
import ir.alita.core.domain.nlp.KnowledgeSnapshot
import ir.alita.core.domain.nlp.TeachRequest
import ir.alita.core.domain.nlp.TriggerEntry
import ir.alita.core.domain.nlp.Utterance
import ir.alita.nlp.PersianNlpEngine
import ir.alita.nlp.Text
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DialogueFlowTest {
    private val executed = mutableListOf<PlannedStep>()
    private var deviceAuthAnswer = true
    private var deviceAuthAsked = 0
    private val corrections = mutableListOf<Triple<String, String, String>>()
    private val saved = mutableListOf<TeachRequest>()
    private val records = mutableListOf<Pair<Plan, List<StepOutcome>>>()
    private var kb = KnowledgeSnapshot(
        apps = listOf(AppEntry("org.telegram.messenger", "Telegram"), AppEntry("com.android.chrome", "Chrome"), AppEntry("com.google.android.calendar", "Calendar")),
        contacts = listOf(ContactEntry("1", "علی احمدی"), ContactEntry("2", "علی رضایی"), ContactEntry("5", "سارا")),
    )

    private val skill = object : Skill {
        override val id = "fake"
        override val displayName = "fake"
        override val packageNames = emptySet<String>()
        override val supportedActions = ActionType.entries.toSet()
        override suspend fun currentState() = SkillState(null, "")
        override suspend fun execute(step: PlannedStep): StepResult {
            executed += step
            return when (step.action) {
                ActionType.OPEN_APP -> StepResult.Success("${step.targetLabel} باز شد.")
                ActionType.READ_REMINDERS -> StepResult.Success("امروز یادآوری نداری.")
                else -> StepResult.Success(null)
            }
        }
    }

    private val gateway = object : ConfirmationGateway {
        override suspend fun askSpoken(question: String) = true
        override suspend fun deviceAuth(title: String, description: String): Boolean { deviceAuthAsked++; return deviceAuthAnswer }
    }
    private val recorder = object : ExecutionRecorder {
        override suspend fun record(plan: Plan, outcomes: List<StepOutcome>, startedAt: Long, finishedAt: Long, error: String?) { records += plan to outcomes }
        override suspend fun conversation(role: String, text: String, intent: Intent?) {}
    }
    private val learning = object : LearningStore {
        override suspend fun save(request: TeachRequest) { saved += request }
        override suspend fun recordCorrection(heardKey: String, type: EntityType, wrongValue: String, correctValue: String) { corrections += Triple(heardKey, wrongValue, correctValue) }
        override suspend fun recordExample(text: String, intent: Intent) {}
    }
    private val brainCalls = mutableListOf<BrainRequest>()
    private var brainResult: BrainResult = BrainResult.Unavailable
    private val brainMemory = InMemoryBrainMemory()
    private val time = object : TimeProvider { override fun nowMillis() = 1_000_000L }
    private val commands = object : CommandStore {
        override suspend fun workflow(commandId: Long) = if (commandId == 7L) StoredWorkflow(7, "شروع کار", listOf(PlanStep(PlannedStep(ActionType.OPEN_CALENDAR)), PlanStep(PlannedStep(ActionType.READ_REMINDERS)))) else null
        override suspend fun incrementUsage(commandId: Long) {}
    }

    private val dm = DialogueManager(
        PersianNlpEngine(),
        object : KnowledgeProvider { override suspend fun snapshot() = kb },
        TaskPlanner(commands),
        ExecutionManager(
            object : SkillRegistry { override fun all() = listOf(skill); override fun find(action: ActionType, targetPackage: String?) = skill },
            RiskPolicy(), gateway,
            object : PermissionChecker { override suspend fun isAllowed(packageName: String?, action: ActionType) = true },
            recorder, time,
        ),
        learning, recorder, time,
        brain = object : CloudBrain {
            override suspend fun ask(request: BrainRequest): BrainResult { brainCalls += request; return brainResult }
        },
        memory = brainMemory,
    )

    private suspend fun say(text: String, verified: Boolean = true) = dm.handle(Utterance(text), verified, shortReplies = false, mediumNeedsSpokenConfirm = false)

    @Test fun openAppReportsSkillMessage() = runTest {
        val t = say("تلگرام رو باز کن")
        assertEquals("Telegram باز شد.", t.reply)
        assertEquals("org.telegram.messenger", dm.context.activeApp)
    }

    @Test fun ambiguousContactAskThenLearnCorrectionThenNeedsDeviceAuth() = runTest {
        val q = say("به علی پیام بده که دیر میام")
        assertTrue(q.expectsReply)
        assertTrue(q.reply, q.reply.contains("علی احمدی") && q.reply.contains("علی رضایی"))
        val done = say("علی احمدی")
        assertEquals(1, deviceAuthAsked) // SEND_MESSAGE is HIGH risk
        assertEquals(ActionType.SEND_MESSAGE, executed.single().action)
        assertEquals("1", executed.single().target)
        assertEquals("دیر میام", executed.single().value)
        assertEquals(Triple(Text.key("علی"), "1", "1"), corrections.single().copy(second = "1"))
        assertTrue(done.report!!.succeeded)
    }

    @Test fun sensitiveActionRefusedWithoutDeviceAuth() = runTest {
        deviceAuthAnswer = false
        val t = say("به سارا بگو رسیدم")
        assertTrue(executed.isEmpty())
        assertTrue(t.reply, t.reply.contains("تأیید"))
        assertFalse(t.report!!.succeeded)
    }

    @Test fun unverifiedSpeakerCannotExecute() = runTest {
        say("تلگرام رو باز کن", verified = false)
        assertTrue(executed.isEmpty())
    }

    @Test fun teachingRequiresConfirmation() = runTest {
        val q = say("وقتی گفتم تلگ یعنی تلگرام")
        assertTrue(q.expectsReply)
        assertTrue(saved.isEmpty())
        assertEquals("یاد گرفتم.", say("آره").reply)
        assertEquals("تلگ", (saved.single() as TeachRequest.Alias).spoken)
    }

    @Test fun teachingRefused() = runTest {
        say("وقتی گفتم تلگ یعنی تلگرام")
        say("نه")
        assertTrue(saved.isEmpty())
    }

    @Test fun learnedWorkflowExpandsAndRecordsHistory() = runTest {
        kb = kb.copy(triggers = listOf(TriggerEntry(7, "شروع کار", Text.key("شروع کار"))))
        val t = say("شروع کار")
        assertEquals(records.toString(), listOf(ActionType.OPEN_CALENDAR, ActionType.READ_REMINDERS), executed.map { it.action })
        assertEquals("شروع کار", records.single().first.title)
        assertTrue(t.reply.contains("یادآوری"))
    }

    @Test fun plannerFoldsBrowserSearch() = runTest {
        say("مرورگر رو باز کن، سایت گوگل رو بیار و عبارت آموزش کاتلین رو جستجو کن")
        val s = executed.single()
        assertEquals(ActionType.WEB_SEARCH, s.action)
        assertEquals("آموزش کاتلین", s.value)
        assertEquals("https://www.google.com/search?q=", s.params[PlannedStep.P_ENGINE])
    }

    @Test fun wakeNameStripping() {
        assertEquals("تلگرام رو باز کن", AssistantRuntime.stripWakeName("سلام آلیتا تلگرام رو باز کن"))
        assertEquals("", AssistantRuntime.stripWakeName("سلام آلیتا"))
        assertTrue(AssistantRuntime.containsWakeName("سلام الیتا"))
        // Out-of-vocabulary name split by the recognizer
        assertTrue(AssistantRuntime.containsWakeName("سلام الی تا"))
        assertTrue(AssistantRuntime.containsWakeName("سلام عالی تا"))
        assertEquals("تلگرام رو باز کن", AssistantRuntime.stripWakeName("سلام الی تا تلگرام رو باز کن"))
        assertFalse(AssistantRuntime.containsWakeName("سلام عالیه امروز"))
        assertFalse(AssistantRuntime.containsWakeName("سلام علی"))
    }

    /* ---------------- hybrid brain ---------------- */

    @Test fun unknownRequestGoesToServerThenRunsOfflineFromMemory() = runTest {
        brainResult = BrainResult.Answer(
            BrainAnswer("باشه، تلگرام رو برات باز می‌کنم.", listOf(BrainAction(ActionType.OPEN_APP, target = "تلگرام"))),
        )
        val first = say("یه سر به تلگرام بزنیم ببینیم چه خبره")
        assertEquals(1, brainCalls.size)
        assertEquals("org.telegram.messenger", executed.single().target)
        assertEquals("Telegram باز شد.", first.reply)

        brainResult = BrainResult.Offline
        executed.clear()
        say("یه سر به تلگرام بزنیم ببینیم چه خبره")
        assertEquals("remembered answers need no server", 1, brainCalls.size)
        assertEquals("org.telegram.messenger", executed.single().target)
    }

    @Test fun chatAnswerIsSpokenAndHistoryIsSent() = runTest {
        brainResult = BrainResult.Answer(BrainAnswer("پایتخت ژاپن توکیوئه.", ask = false))
        assertEquals("پایتخت ژاپن توکیوئه.", say("پایتخت ژاپن کجاست").reply)
        brainResult = BrainResult.Answer(BrainAnswer("حدود چهارده میلیون نفر."))
        say("جمعیتش چقدره")
        assertEquals("پایتخت ژاپن کجاست", brainCalls.last().history.single().user)
        assertTrue(executed.isEmpty())
    }

    @Test fun serverMessageGoesThroughLocalContactsAndConfirmation() = runTest {
        brainResult = BrainResult.Answer(
            BrainAnswer("", listOf(BrainAction(ActionType.SEND_MESSAGE, target = "سارا", text = "تولدت مبارک"))),
        )
        say("یادت باشه تولد سارا رو تبریک بگی")
        assertEquals(1, deviceAuthAsked)
        assertEquals("5", executed.single().target)
        assertEquals("تولدت مبارک", executed.single().value)
    }

    @Test fun ambiguousServerContactAsksLocally() = runTest {
        brainResult = BrainResult.Answer(BrainAnswer("", listOf(BrainAction(ActionType.DIAL_CONTACT, target = "علی"))))
        val q = say("یه زنگ به علی بزن ببین کجاست")
        assertTrue(q.expectsReply)
        assertTrue(q.reply, q.reply.contains("علی احمدی"))
        say("علی رضایی")
        assertEquals("2", executed.single().target)
    }

    @Test fun offlineSaysSo() = runTest {
        brainResult = BrainResult.Offline
        assertEquals(ResponseComposer.OFFLINE, say("یه شعر از حافظ برام بخون").reply)
    }
}
