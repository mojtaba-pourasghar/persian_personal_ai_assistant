package ir.alita.core.data.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/* ----------------------------- Profile & voice ----------------------------- */

@Entity(tableName = "user_profile")
data class UserProfileEntity(
    @PrimaryKey val id: Int = 1,
    val displayName: String?,
    val onboardingCompleted: Boolean,
    val createdAt: Long,
)

/** Speaker embedding of the owner (database itself is SQLCipher-encrypted). */
@Entity(tableName = "voice_profile")
data class VoiceProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val modelId: String,
    val embedding: ByteArray,
    val sampleCount: Int,
    val qualityScore: Float,
    val createdAt: Long,
    val updatedAt: Long,
)

/* ----------------------------- Commands & workflows ----------------------------- */

/** A voice command defined/learned by the user. Its behaviour is the ordered list of steps. */
@Entity(tableName = "commands")
data class CommandEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String,
    val iconKey: String,
    val enabled: Boolean,
    val isBuiltIn: Boolean,
    val usageCount: Int,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "command_triggers",
    foreignKeys = [ForeignKey(CommandEntity::class, ["id"], ["commandId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("commandId"), Index(value = ["matchKey"], unique = true)],
)
data class CommandTriggerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val commandId: Long,
    val phrase: String,
    /** Normalized key (PersianTextNormalizer.matchKey) used for matching and uniqueness. */
    val matchKey: String,
)

@Entity(
    tableName = "workflow_steps",
    foreignKeys = [ForeignKey(CommandEntity::class, ["id"], ["commandId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("commandId")],
)
data class WorkflowStepEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val commandId: Long,
    val position: Int,
    /** ActionType name. */
    val action: String,
    val target: String?,
    val value: String?,
    val continueOnFailure: Boolean,
)

/* ----------------------------- Learning ----------------------------- */

@Entity(tableName = "intent_aliases", indices = [Index(value = ["matchKey"], unique = true)])
data class IntentAliasEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val phrase: String,
    val matchKey: String,
    /** Intent name. */
    val intent: String,
    val source: String,
    val createdAt: Long,
)

@Entity(tableName = "learned_words", indices = [Index(value = ["matchKey"], unique = true)])
data class LearnedWordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val spoken: String,
    val matchKey: String,
    /** LearnedTargetType name. */
    val targetType: String,
    val targetValue: String,
    val targetLabel: String,
    /** LearningSource name. */
    val source: String,
    val hitCount: Int,
    val createdAt: Long,
)

@Entity(tableName = "user_preferences")
data class UserPreferenceEntity(
    @PrimaryKey val key: String,
    val label: String,
    val value: String,
    val source: String,
    val updatedAt: Long,
)

@Entity(tableName = "corrections")
data class CorrectionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val entityType: String,
    val heard: String,
    val wrongValue: String,
    val correctValue: String,
    val count: Int,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(tableName = "pronunciations", indices = [Index(value = ["word"], unique = true)])
data class PronunciationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val word: String,
    /** Diacritized / phonetic spelling used by the TTS front-end, e.g. «عَلی اَحمَدی». */
    val pronunciation: String,
    val createdAt: Long,
)

@Entity(tableName = "learning_suggestions")
data class LearningSuggestionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String,
    val title: String,
    val payload: String,
    /** SuggestionStatus name. */
    val status: String,
    val createdAt: Long,
)

/* ----------------------------- Conversation ----------------------------- */

@Entity(tableName = "conversation_turns", indices = [Index("createdAt")])
data class ConversationTurnEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: String,
    /** "USER" or "ASSISTANT". */
    val role: String,
    val text: String,
    val intent: String?,
    val createdAt: Long,
)

@Entity(tableName = "dialogue_context")
data class DialogueContextEntity(
    @PrimaryKey val key: String,
    val value: String,
    val updatedAt: Long,
    val expiresAt: Long,
)

/* ----------------------------- Skills & execution ----------------------------- */

@Entity(tableName = "skill_permissions", primaryKeys = ["skillId", "action"])
data class SkillPermissionEntity(
    val skillId: String,
    val action: String,
    val allowed: Boolean,
)

@Entity(tableName = "execution_history", indices = [Index("startedAt")])
data class ExecutionHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val commandId: Long?,
    val title: String,
    val utterance: String,
    /** ExecutionStatus name. */
    val status: String,
    val startedAt: Long,
    val finishedAt: Long?,
    val error: String?,
)

@Entity(
    tableName = "execution_steps",
    foreignKeys = [ForeignKey(ExecutionHistoryEntity::class, ["id"], ["executionId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("executionId")],
)
data class ExecutionStepEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val executionId: Long,
    val position: Int,
    val action: String,
    val status: String,
    val message: String?,
    @androidx.room.ColumnInfo(defaultValue = "NULL") val target: String? = null,
    @androidx.room.ColumnInfo(defaultValue = "NULL") val value: String? = null,
)

enum class ExecutionStatus(val label: String) {
    SUCCESS("موفق"),
    FAILED("ناموفق"),
    CANCELLED("متوقف‌شده"),
    REJECTED("رد شده (امنیت)"),
    RUNNING("در حال اجرا"),
}

/** Security-related key/value settings (e.g. speaker threshold, unknown speaker behaviour). */
@Entity(tableName = "security_settings")
data class SecuritySettingEntity(
    @PrimaryKey val key: String,
    val value: String,
)

/* ----------------------------- Phase 2+ (schema v2) ----------------------------- */

/** Personal wake-word model (MFCC templates + calibration), serialized by WakeWordMatcher. */
@Entity(tableName = "wake_models")
data class WakeModelEntity(
    @PrimaryKey val id: Int = 1,
    val phrase: String,
    val data: ByteArray,
    val sampleCount: Int,
    val createdAt: Long,
)

/** A model downloaded from the model server (files live in app-private storage). */
@Entity(tableName = "installed_models")
data class InstalledModelEntity(
    @PrimaryKey val id: String,
    val kind: String,
    val version: String,
    val path: String,
    val sha256: String,
    val sizeBytes: Long,
    val options: String,
    val installedAt: Long,
)

/** Result of a real on-device evaluation run (FAR/FRR, wake word detection). */
@Entity(tableName = "evaluations")
data class EvaluationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** "speaker" or "wake". */
    val kind: String,
    val genuineTrials: Int,
    val impostorTrials: Int,
    val threshold: Float,
    val far: Double,
    val frr: Double,
    val eer: Double,
    val eerThreshold: Float,
    val createdAt: Long,
)
