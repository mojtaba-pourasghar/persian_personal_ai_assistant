package ir.alita.core.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import ir.alita.core.data.entity.*
import kotlinx.coroutines.flow.Flow

@Dao
interface UserProfileDao {
    @Query("SELECT * FROM user_profile WHERE id = 1")
    fun observe(): Flow<UserProfileEntity?>

    @Upsert
    suspend fun upsert(profile: UserProfileEntity)
}

@Dao
interface VoiceProfileDao {
    @Query("SELECT * FROM voice_profile ORDER BY updatedAt DESC LIMIT 1")
    fun observeOwner(): Flow<VoiceProfileEntity?>

    @Query("SELECT * FROM voice_profile ORDER BY updatedAt DESC LIMIT 1")
    suspend fun owner(): VoiceProfileEntity?

    @Insert
    suspend fun insert(profile: VoiceProfileEntity): Long

    @Query("DELETE FROM voice_profile")
    suspend fun deleteAll()
}

data class CommandWithDetails(
    @Embedded val command: CommandEntity,
    @Relation(parentColumn = "id", entityColumn = "commandId")
    val triggers: List<CommandTriggerEntity>,
    @Relation(parentColumn = "id", entityColumn = "commandId")
    val steps: List<WorkflowStepEntity>,
)

@Dao
interface CommandDao {
    @Transaction
    @Query("SELECT * FROM commands ORDER BY usageCount DESC, updatedAt DESC")
    fun observeAll(): Flow<List<CommandWithDetails>>

    @Transaction
    @Query("SELECT * FROM commands WHERE id = :id")
    fun observe(id: Long): Flow<CommandWithDetails?>

    @Transaction
    @Query("SELECT * FROM commands WHERE id = :id")
    suspend fun get(id: Long): CommandWithDetails?

    @Insert
    suspend fun insert(command: CommandEntity): Long

    @Update
    suspend fun update(command: CommandEntity)

    @Query("UPDATE commands SET enabled = :enabled, updatedAt = :now WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean, now: Long)

    @Query("DELETE FROM commands WHERE id = :id")
    suspend fun delete(id: Long)

    @Insert
    suspend fun insertTriggers(triggers: List<CommandTriggerEntity>)

    @Query("DELETE FROM command_triggers WHERE commandId = :commandId")
    suspend fun deleteTriggers(commandId: Long)

    @Query("SELECT * FROM command_triggers")
    suspend fun allTriggers(): List<CommandTriggerEntity>

    @Query("UPDATE commands SET usageCount = usageCount + 1 WHERE id = :id")
    suspend fun incrementUsage(id: Long)

    @Query("SELECT * FROM command_triggers WHERE matchKey = :matchKey LIMIT 1")
    suspend fun findTrigger(matchKey: String): CommandTriggerEntity?

    @Insert
    suspend fun insertSteps(steps: List<WorkflowStepEntity>)

    @Query("DELETE FROM workflow_steps WHERE commandId = :commandId")
    suspend fun deleteSteps(commandId: Long)

    /** Replaces a command, its triggers and steps atomically. Returns the command id. */
    @Transaction
    suspend fun save(
        command: CommandEntity,
        triggers: List<CommandTriggerEntity>,
        steps: List<WorkflowStepEntity>,
    ): Long {
        val id = if (command.id == 0L) insert(command) else command.id.also { update(command) }
        deleteTriggers(id)
        deleteSteps(id)
        insertTriggers(triggers.map { it.copy(id = 0, commandId = id) })
        insertSteps(steps.mapIndexed { i, s -> s.copy(id = 0, commandId = id, position = i) })
        return id
    }
}

@Dao
interface LearningDao {
    // Learned words
    @Query("SELECT * FROM learned_words ORDER BY createdAt DESC")
    fun observeWords(): Flow<List<LearnedWordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWord(word: LearnedWordEntity): Long

    @Query("DELETE FROM learned_words WHERE id = :id")
    suspend fun deleteWord(id: Long)

    // Aliases
    @Query("SELECT * FROM intent_aliases ORDER BY createdAt DESC")
    fun observeAliases(): Flow<List<IntentAliasEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAlias(alias: IntentAliasEntity): Long

    @Query("DELETE FROM intent_aliases WHERE id = :id")
    suspend fun deleteAlias(id: Long)

    // Preferences
    @Query("SELECT * FROM user_preferences ORDER BY updatedAt DESC")
    fun observePreferences(): Flow<List<UserPreferenceEntity>>

    @Upsert
    suspend fun upsertPreference(pref: UserPreferenceEntity)

    @Query("DELETE FROM user_preferences WHERE `key` = :key")
    suspend fun deletePreference(key: String)

    // Corrections
    @Query("SELECT * FROM corrections ORDER BY updatedAt DESC")
    fun observeCorrections(): Flow<List<CorrectionEntity>>

    @Upsert
    suspend fun upsertCorrection(c: CorrectionEntity)

    @Query("DELETE FROM corrections WHERE id = :id")
    suspend fun deleteCorrection(id: Long)

    // Pronunciations
    @Query("SELECT * FROM pronunciations ORDER BY word")
    fun observePronunciations(): Flow<List<PronunciationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPronunciation(p: PronunciationEntity)

    @Query("DELETE FROM pronunciations WHERE id = :id")
    suspend fun deletePronunciation(id: Long)

    // Suggestions
    @Query("SELECT * FROM learning_suggestions WHERE status = 'PENDING' ORDER BY createdAt DESC")
    fun observePendingSuggestions(): Flow<List<LearningSuggestionEntity>>

    @Query("UPDATE learning_suggestions SET status = :status WHERE id = :id")
    suspend fun setSuggestionStatus(id: Long, status: String)

    @Query("SELECT * FROM corrections WHERE entityType = :type AND heard = :heard AND correctValue = :correct LIMIT 1")
    suspend fun findCorrection(type: String, heard: String, correct: String): CorrectionEntity?

    @Query("SELECT * FROM corrections")
    suspend fun corrections(): List<CorrectionEntity>

    @Query("SELECT * FROM learned_words")
    suspend fun words(): List<LearnedWordEntity>

    @Query("SELECT * FROM user_preferences")
    suspend fun preferences(): List<UserPreferenceEntity>

    @Query("SELECT * FROM intent_aliases")
    suspend fun aliases(): List<IntentAliasEntity>

    @Query("SELECT * FROM pronunciations")
    suspend fun pronunciationList(): List<PronunciationEntity>

    @Insert
    suspend fun insertSuggestion(s: LearningSuggestionEntity): Long

    @Query("SELECT payload FROM learning_suggestions")
    suspend fun suggestionPayloads(): List<String>

    @Query("SELECT * FROM learning_suggestions WHERE id = :id")
    suspend fun suggestion(id: Long): LearningSuggestionEntity?

    @Query("DELETE FROM learned_words")
    suspend fun clearWords()

    @Query("DELETE FROM intent_aliases")
    suspend fun clearAliases()

    @Query("DELETE FROM user_preferences")
    suspend fun clearPreferences()

    @Query("DELETE FROM corrections")
    suspend fun clearCorrections()

    @Query("DELETE FROM pronunciations")
    suspend fun clearPronunciations()

    @Query("DELETE FROM learning_suggestions")
    suspend fun clearSuggestions()

    @Transaction
    suspend fun clearAll() {
        clearWords(); clearAliases(); clearPreferences(); clearCorrections(); clearPronunciations(); clearSuggestions()
    }
}

@Dao
interface ConversationDao {
    @Query("SELECT * FROM conversation_turns ORDER BY createdAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<ConversationTurnEntity>>

    @Insert
    suspend fun insert(turn: ConversationTurnEntity)

    @Query("DELETE FROM conversation_turns")
    suspend fun clear()

    @Query("SELECT * FROM dialogue_context WHERE expiresAt > :now")
    suspend fun activeContext(now: Long): List<DialogueContextEntity>

    @Upsert
    suspend fun putContext(entry: DialogueContextEntity)

    @Query("DELETE FROM dialogue_context")
    suspend fun clearContext()
}

data class ExecutionWithSteps(
    @Embedded val execution: ExecutionHistoryEntity,
    @Relation(parentColumn = "id", entityColumn = "executionId")
    val steps: List<ExecutionStepEntity>,
)

@Dao
interface ExecutionDao {
    @Transaction
    @Query("SELECT * FROM execution_history ORDER BY startedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<ExecutionWithSteps>>

    @Transaction
    @Query("SELECT * FROM execution_history WHERE startedAt >= :since ORDER BY startedAt")
    suspend fun since(since: Long): List<ExecutionWithSteps>

    @Insert
    suspend fun insertStepsList(steps: List<ExecutionStepEntity>)

    @Query("SELECT * FROM execution_history WHERE startedAt >= :since ORDER BY startedAt")
    fun observeSince(since: Long): Flow<List<ExecutionHistoryEntity>>

    @Insert
    suspend fun insert(e: ExecutionHistoryEntity): Long

    @Insert
    suspend fun insertSteps(steps: List<ExecutionStepEntity>)

    @Query("DELETE FROM execution_history")
    suspend fun clear()
}

@Dao
interface SkillPermissionDao {
    @Query("SELECT * FROM skill_permissions")
    fun observeAll(): Flow<List<SkillPermissionEntity>>

    @Query("SELECT * FROM skill_permissions WHERE skillId = :skillId AND action = :action")
    suspend fun get(skillId: String, action: String): SkillPermissionEntity?

    @Upsert
    suspend fun upsert(p: SkillPermissionEntity)
}

@Dao
interface SecuritySettingDao {
    @Query("SELECT * FROM security_settings")
    fun observeAll(): Flow<List<SecuritySettingEntity>>

    @Upsert
    suspend fun upsert(s: SecuritySettingEntity)

    @Delete
    suspend fun delete(s: SecuritySettingEntity)
}

@Dao
interface EngineDao {
    @Query("SELECT * FROM wake_models WHERE id = 1")
    fun observeWakeModel(): Flow<WakeModelEntity?>

    @Query("SELECT * FROM wake_models WHERE id = 1")
    suspend fun wakeModel(): WakeModelEntity?

    @Upsert
    suspend fun saveWakeModel(m: WakeModelEntity)

    @Query("DELETE FROM wake_models")
    suspend fun deleteWakeModel()

    @Query("SELECT * FROM installed_models")
    fun observeInstalled(): Flow<List<InstalledModelEntity>>

    @Query("SELECT * FROM installed_models")
    suspend fun installed(): List<InstalledModelEntity>

    @Upsert
    suspend fun saveInstalled(m: InstalledModelEntity)

    @Query("DELETE FROM installed_models WHERE id = :id")
    suspend fun deleteInstalled(id: String)

    @Insert
    suspend fun insertEvaluation(e: EvaluationEntity): Long

    @Query("SELECT * FROM evaluations WHERE kind = :kind ORDER BY createdAt DESC LIMIT 1")
    fun observeLatestEvaluation(kind: String): Flow<EvaluationEntity?>
}
