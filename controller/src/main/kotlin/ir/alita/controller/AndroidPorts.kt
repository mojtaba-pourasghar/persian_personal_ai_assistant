package ir.alita.controller

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import ir.alita.assistant.BehaviorMiner
import ir.alita.assistant.CommandStore
import ir.alita.assistant.ExecutionRecorder
import ir.alita.assistant.KnowledgeProvider
import ir.alita.assistant.LearningStore
import ir.alita.assistant.PermissionChecker
import ir.alita.assistant.Plan
import ir.alita.assistant.PlanStep
import ir.alita.assistant.StepCodec
import ir.alita.assistant.StepOutcome
import ir.alita.assistant.StepStatus
import ir.alita.assistant.StoredWorkflow
import ir.alita.core.common.PersianTextNormalizer
import ir.alita.core.common.TimeProvider
import ir.alita.core.data.dao.CommandDao
import ir.alita.core.data.dao.ConversationDao
import ir.alita.core.data.dao.ExecutionDao
import ir.alita.core.data.dao.LearningDao
import ir.alita.core.data.dao.SkillPermissionDao
import ir.alita.core.data.entity.ConversationTurnEntity
import ir.alita.core.data.entity.CorrectionEntity
import ir.alita.core.data.entity.ExecutionHistoryEntity
import ir.alita.core.data.entity.ExecutionStatus
import ir.alita.core.data.entity.ExecutionStepEntity
import ir.alita.core.data.entity.IntentAliasEntity
import ir.alita.core.data.entity.LearningSuggestionEntity
import ir.alita.core.data.repository.CommandRepository
import ir.alita.core.data.repository.LearningRepository
import ir.alita.core.domain.action.ActionType
import ir.alita.core.domain.action.RiskLevel
import ir.alita.core.domain.command.VoiceCommand
import ir.alita.core.domain.command.WorkflowStep
import ir.alita.core.domain.learning.LearnedTargetType
import ir.alita.core.domain.learning.LearningSource
import ir.alita.core.domain.learning.SuggestionStatus
import ir.alita.core.domain.nlp.AliasEntry
import ir.alita.core.domain.nlp.AppEntry
import ir.alita.core.domain.nlp.ContactEntry
import ir.alita.core.domain.nlp.CorrectionEntry
import ir.alita.core.domain.nlp.EntityType
import ir.alita.core.domain.nlp.Intent as NlpIntent
import ir.alita.core.domain.nlp.KnowledgeSnapshot
import ir.alita.core.domain.nlp.TeachRequest
import ir.alita.core.domain.nlp.TriggerEntry
import ir.alita.core.domain.settings.SettingsRepository
import ir.alita.core.platform.KnownSkills
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Everything the NLP needs to know about this phone and this user (cached, refreshed lazily). */
@Singleton
class AndroidKnowledgeProvider @Inject constructor(
    @ApplicationContext private val context: Context,
    private val learning: LearningDao,
    private val commands: CommandDao,
    private val time: TimeProvider,
) : KnowledgeProvider {
    private var apps: List<AppEntry> = emptyList()
    private var contacts: List<ContactEntry> = emptyList()
    private var loadedAt = 0L

    fun invalidate() { loadedAt = 0 }

    override suspend fun snapshot(): KnowledgeSnapshot = withContext(Dispatchers.IO) {
        val now = time.nowMillis()
        // Reload every few minutes, and at once while the list is still empty (e.g. the contacts
        // permission was granted after the first load).
        if (now - loadedAt > 5 * 60_000 || contacts.isEmpty() || apps.isEmpty()) {
            apps = loadApps(); contacts = loadContacts(); loadedAt = now
        }
        val enabledIds = commands.observeAllOnce()
        KnowledgeSnapshot(
            apps = apps,
            contacts = contacts,
            contactsReadable = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED,
            aliases = learning.words().mapNotNull { w ->
                LearnedTargetType.entries.firstOrNull { it.name == w.targetType }?.let { AliasEntry(w.matchKey, it, w.targetValue, w.targetLabel) }
            },
            corrections = learning.corrections().mapNotNull { c ->
                EntityType.entries.firstOrNull { it.name == c.entityType }?.let { CorrectionEntry(c.heard, it, c.correctValue, c.count) }
            },
            triggers = commands.allTriggers().filter { it.commandId in enabledIds }.map { t ->
                TriggerEntry(t.commandId, enabledIds.getValue(t.commandId), t.matchKey)
            },
            preferences = learning.preferences().associate { it.key to it.value },
            nowMillis = now,
        )
    }

    private suspend fun CommandDao.observeAllOnce(): Map<Long, String> =
        observeAll().first().filter { it.command.enabled }.associate { it.command.id to it.command.name }

    private fun loadApps(): List<AppEntry> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0).map { ri ->
            AppEntry(ri.activityInfo.packageName, ri.loadLabel(pm).toString())
        }.distinctBy { it.packageName }
    }

    private fun loadContacts(): List<ContactEntry> {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return emptyList()
        val out = mutableListOf<ContactEntry>()
        context.contentResolver.query(
            ContactsContract.Contacts.CONTENT_URI,
            arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY, ContactsContract.Contacts.HAS_PHONE_NUMBER),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                val name = c.getString(1) ?: continue
                out += ContactEntry(c.getLong(0).toString(), name)
            }
        }
        return out
    }
}

@Singleton
class RoomCommandStore @Inject constructor(private val dao: CommandDao) : CommandStore {
    override suspend fun workflow(commandId: Long): StoredWorkflow? {
        val c = dao.get(commandId)?.takeIf { it.command.enabled } ?: return null
        dao.incrementUsage(commandId)
        return StoredWorkflow(c.command.id, c.command.name, c.steps.sortedBy { it.position }.mapNotNull { s ->
            ActionType.fromName(s.action)?.let { PlanStep(ir.alita.core.domain.action.PlannedStep(it, s.target, s.value), s.continueOnFailure) }
        })
    }

    override suspend fun incrementUsage(commandId: Long) = dao.incrementUsage(commandId)
}

@Singleton
class RoomLearningStore @Inject constructor(
    private val learning: LearningRepository,
    private val dao: LearningDao,
    private val commands: CommandRepository,
    private val settings: SettingsRepository,
    private val knowledge: AndroidKnowledgeProvider,
    private val time: TimeProvider,
) : LearningStore {
    override suspend fun save(request: TeachRequest) {
        when (request) {
            is TeachRequest.Alias -> learning.teachWord(request.spoken, request.type, request.value, request.label)
            is TeachRequest.Preference -> {
                if (request.key == "short_replies") settings.update { it.copy(shortReplies = request.value == "بله") }
                if (request.key.startsWith("place:")) {
                    learning.teachWord(request.key.removePrefix("place:"), LearnedTargetType.PLACE, request.value, request.value)
                }
                learning.setPreference(request.key, request.label, request.value)
            }
            is TeachRequest.Workflow -> commands.save(
                VoiceCommand(
                    name = request.name, description = "ساخته‌شده با فرمان صوتی", triggers = request.triggers,
                    steps = request.steps.map { WorkflowStep(it) },
                ),
            )
        }
        knowledge.invalidate()
    }

    override suspend fun recordCorrection(heardKey: String, type: EntityType, wrongValue: String, correctValue: String) {
        val now = time.nowMillis()
        val existing = dao.findCorrection(type.name, heardKey, correctValue)
        dao.upsertCorrection(
            existing?.copy(count = existing.count + 1, updatedAt = now)
                ?: CorrectionEntity(entityType = type.name, heard = heardKey, wrongValue = wrongValue, correctValue = correctValue, count = 1, createdAt = now, updatedAt = now),
        )
    }

    override suspend fun recordExample(text: String, intent: NlpIntent) {
        val key = PersianTextNormalizer.matchKey(text)
        if (key.length < 3) return
        dao.upsertAlias(IntentAliasEntity(phrase = text, matchKey = key, intent = intent.name, source = LearningSource.BEHAVIOR.name, createdAt = time.nowMillis()))
    }

    /** Behaviour mining → pending suggestions shown in the Learning Center. */
    suspend fun mineSuggestions(execDao: ExecutionDao) {
        val now = time.nowMillis()
        val runs = execDao.since(now - 14L * 24 * 3600 * 1000).map { e ->
            BehaviorMiner.Run(
                e.execution.utterance,
                e.steps.sortedBy { it.position }.mapNotNull { s -> ActionType.fromName(s.action)?.let { ir.alita.core.domain.action.PlannedStep(it, s.target, s.value) } },
                e.execution.startedAt, e.execution.status == ExecutionStatus.SUCCESS.name, e.execution.commandId != null,
            )
        }
        val existing = dao.suggestionPayloads().toSet()
        BehaviorMiner.mine(runs, emptySet(), now).forEach { s ->
            val payload = StepCodec.encode(s.steps)
            if (payload !in existing && s.steps.none { it.action.defaultRisk == RiskLevel.FORBIDDEN }) {
                dao.insertSuggestion(LearningSuggestionEntity(kind = "shortcut", title = s.title, payload = payload, status = SuggestionStatus.PENDING.name, createdAt = now))
            }
        }
    }
}

@Singleton
class RoomExecutionRecorder @Inject constructor(
    private val exec: ExecutionDao,
    private val conversation: ConversationDao,
    private val time: TimeProvider,
) : ExecutionRecorder {
    private val session = UUID.randomUUID().toString()

    override suspend fun record(plan: Plan, outcomes: List<StepOutcome>, startedAt: Long, finishedAt: Long, error: String?) {
        val status = when {
            outcomes.any { it.status == StepStatus.REJECTED } -> ExecutionStatus.REJECTED
            outcomes.any { it.status == StepStatus.CANCELLED } -> ExecutionStatus.CANCELLED
            outcomes.all { it.status == StepStatus.SUCCESS } -> ExecutionStatus.SUCCESS
            else -> ExecutionStatus.FAILED
        }
        val id = exec.insert(ExecutionHistoryEntity(commandId = plan.commandId, title = plan.title, utterance = plan.utterance, status = status.name, startedAt = startedAt, finishedAt = finishedAt, error = error))
        exec.insertStepsList(outcomes.mapIndexed { i, o ->
            val st = when (o.status) {
                StepStatus.SUCCESS -> ExecutionStatus.SUCCESS
                StepStatus.FAILED, StepStatus.UNCERTAIN -> ExecutionStatus.FAILED
                StepStatus.CANCELLED, StepStatus.SKIPPED -> ExecutionStatus.CANCELLED
                StepStatus.REJECTED -> ExecutionStatus.REJECTED
            }
            // Message bodies are not stored in history (privacy): only the action and outcome.
            ExecutionStepEntity(
                executionId = id, position = i, action = o.step.action.name, status = st.name,
                message = o.message?.take(120)?.takeIf { o.status != StepStatus.SUCCESS },
                target = o.step.target,
                // Message bodies are never stored in history.
                value = o.step.value?.takeIf { o.step.action != ActionType.SEND_MESSAGE },
            )
        })
    }

    override suspend fun conversation(role: String, text: String, intent: NlpIntent?) {
        conversation.insert(ConversationTurnEntity(sessionId = session, role = role, text = text.take(500), intent = intent?.name, createdAt = time.nowMillis()))
    }
}

/** Per-app switches; defaults: LOW and MEDIUM allowed, HIGH needs explicit opt-in. */
@Singleton
class RoomPermissionChecker @Inject constructor(private val dao: SkillPermissionDao) : PermissionChecker {
    override suspend fun isAllowed(packageName: String?, action: ActionType): Boolean {
        val skill = KnownSkills.all.firstOrNull { packageName != null && packageName in it.packages } ?: return true
        if (action !in skill.actions) return true
        return dao.get(skill.id, action.name)?.allowed ?: defaultAllowed(action)
    }

    companion object {
        fun defaultAllowed(action: ActionType) = action.defaultRisk <= RiskLevel.MEDIUM
    }
}
