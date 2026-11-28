package ir.aria.core.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import ir.aria.core.data.dao.*
import ir.aria.core.data.entity.*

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
    ],
    version = 1,
    exportSchema = true,
)
abstract class AriaDatabase : RoomDatabase() {
    abstract fun userProfileDao(): UserProfileDao
    abstract fun voiceProfileDao(): VoiceProfileDao
    abstract fun commandDao(): CommandDao
    abstract fun learningDao(): LearningDao
    abstract fun conversationDao(): ConversationDao
    abstract fun executionDao(): ExecutionDao
    abstract fun skillPermissionDao(): SkillPermissionDao
    abstract fun securitySettingDao(): SecuritySettingDao

    companion object {
        const val NAME = "aria.db"
    }
}
