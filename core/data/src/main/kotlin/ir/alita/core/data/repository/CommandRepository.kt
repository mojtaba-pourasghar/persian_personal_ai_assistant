package ir.alita.core.data.repository

import ir.alita.core.common.PersianTextNormalizer
import ir.alita.core.common.TimeProvider
import ir.alita.core.data.dao.CommandDao
import ir.alita.core.data.dao.CommandWithDetails
import ir.alita.core.data.entity.CommandEntity
import ir.alita.core.data.entity.CommandTriggerEntity
import ir.alita.core.data.entity.WorkflowStepEntity
import ir.alita.core.domain.action.ActionType
import ir.alita.core.domain.action.PlannedStep
import ir.alita.core.domain.command.SaveCommandResult
import ir.alita.core.domain.command.VoiceCommand
import ir.alita.core.domain.command.WorkflowStep
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CommandRepository @Inject constructor(
    private val dao: CommandDao,
    private val time: TimeProvider,
) {
    fun observeAll(): Flow<List<VoiceCommand>> = dao.observeAll().map { list -> list.map { it.toDomain() } }

    fun observe(id: Long): Flow<VoiceCommand?> = dao.observe(id).map { it?.toDomain() }

    suspend fun setEnabled(id: Long, enabled: Boolean) = dao.setEnabled(id, enabled, time.nowMillis())

    suspend fun delete(id: Long) = dao.delete(id)

    /** Installs [DefaultCommands]; a routine whose phrase is already taken is skipped. */
    suspend fun installDefaults(): Int =
        DefaultCommands.all.count { save(it) is SaveCommandResult.Saved }

    /**
     * Validates and stores a command. Forbidden actions are rejected here as a second line of
     * defence (the UI never offers them).
     */
    suspend fun save(command: VoiceCommand): SaveCommandResult {
        val name = command.name.trim()
        if (name.isEmpty()) return SaveCommandResult.Invalid("نام فرمان را وارد کنید.")
        val triggers = command.triggers.map { it.trim() }.filter { it.isNotEmpty() }
            .distinctBy { PersianTextNormalizer.matchKey(it) }
        if (triggers.isEmpty()) return SaveCommandResult.Invalid("حداقل یک عبارت فعال‌سازی لازم است.")
        if (command.steps.isEmpty()) return SaveCommandResult.Invalid("حداقل یک مرحله لازم است.")
        if (command.steps.any { it.step.action.isForbidden }) {
            return SaveCommandResult.Invalid("این فرمان شامل عملیات ممنوع است.")
        }
        for (t in triggers) {
            val existing = dao.findTrigger(PersianTextNormalizer.matchKey(t))
            if (existing != null && existing.commandId != command.id) {
                return SaveCommandResult.Invalid("عبارت «$t» قبلاً برای فرمان دیگری ثبت شده است.")
            }
        }
        val now = time.nowMillis()
        val entity = CommandEntity(
            id = command.id,
            name = name,
            description = command.description.trim(),
            iconKey = command.iconKey,
            enabled = command.enabled,
            isBuiltIn = command.isBuiltIn,
            usageCount = command.usageCount,
            createdAt = if (command.id == 0L) now else dao.get(command.id)?.command?.createdAt ?: now,
            updatedAt = now,
        )
        val id = dao.save(
            entity,
            triggers.map { CommandTriggerEntity(commandId = 0, phrase = it, matchKey = PersianTextNormalizer.matchKey(it)) },
            command.steps.map {
                WorkflowStepEntity(
                    commandId = 0,
                    position = 0,
                    action = it.step.action.name,
                    target = it.step.target?.takeIf(String::isNotBlank),
                    value = it.step.value?.takeIf(String::isNotBlank),
                    continueOnFailure = it.continueOnFailure,
                )
            },
        )
        return SaveCommandResult.Saved(id)
    }

    private fun CommandWithDetails.toDomain() = VoiceCommand(
        id = command.id,
        name = command.name,
        description = command.description,
        iconKey = command.iconKey,
        enabled = command.enabled,
        isBuiltIn = command.isBuiltIn,
        usageCount = command.usageCount,
        triggers = triggers.map { it.phrase },
        steps = steps.sortedBy { it.position }.mapNotNull { s ->
            ActionType.fromName(s.action)?.let { WorkflowStep(PlannedStep(it, s.target, s.value), s.continueOnFailure) }
        },
    )
}
