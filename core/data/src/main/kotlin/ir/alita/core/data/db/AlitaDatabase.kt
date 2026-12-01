package ir.alita.core.data.db

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase
import ir.alita.core.data.dao.*
import ir.alita.core.data.entity.*

@Database(
    entities = [
        UserProfileEntity::class,
        VoiceProfileEntity::class,
        CommandEntity::class,
        CommandTriggerEntity::class,
        WorkflowStepEntity::class,
        IntentAliasEntity::class,
        LearnedWordEntity::class,
        UserPreferenceEntity::class,
        CorrectionEntity::class,
        PronunciationEntity::class,
        LearningSuggestionEntity::class,
        ConversationTurnEntity::class,
        DialogueContextEntity::class,
        SkillPermissionEntity::class,
        ExecutionHistoryEntity::class,
        ExecutionStepEntity::class,
        SecuritySettingEntity::class,
        WakeModelEntity::class,
        InstalledModelEntity::class,
        EvaluationEntity::class,
    ],
    version = 2,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class AlitaDatabase : RoomDatabase() {
    abstract fun userProfileDao(): UserProfileDao
    abstract fun voiceProfileDao(): VoiceProfileDao
    abstract fun commandDao(): CommandDao
    abstract fun learningDao(): LearningDao
    abstract fun conversationDao(): ConversationDao
    abstract fun executionDao(): ExecutionDao
    abstract fun skillPermissionDao(): SkillPermissionDao
    abstract fun securitySettingDao(): SecuritySettingDao
    abstract fun engineDao(): EngineDao

    companion object {
        const val NAME = "alita.db"
    }
}
