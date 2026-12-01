package ir.alita.core.data.repository

import ir.alita.core.common.PersianTextNormalizer
import ir.alita.core.common.TimeProvider
import ir.alita.core.data.dao.ConversationDao
import ir.alita.core.data.dao.ExecutionDao
import ir.alita.core.data.dao.LearningDao
import ir.alita.core.data.dao.SkillPermissionDao
import ir.alita.core.data.dao.UserProfileDao
import ir.alita.core.data.dao.VoiceProfileDao
import ir.alita.core.data.entity.LearnedWordEntity
import ir.alita.core.data.entity.PronunciationEntity
import ir.alita.core.data.entity.SkillPermissionEntity
import ir.alita.core.data.entity.UserPreferenceEntity
import ir.alita.core.domain.learning.LearnedTargetType
import ir.alita.core.domain.learning.LearningSource
import ir.alita.core.domain.learning.SuggestionStatus
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LearningRepository @Inject constructor(
    private val dao: LearningDao,
    private val time: TimeProvider,
) {
    val words = dao.observeWords()
    val aliases = dao.observeAliases()
    val preferences = dao.observePreferences()
    val corrections = dao.observeCorrections()
    val pronunciations = dao.observePronunciations()
    val suggestions = dao.observePendingSuggestions()

    /** Stores a user-confirmed alias such as «تلگ» → Telegram. */
    suspend fun teachWord(
        spoken: String,
        type: LearnedTargetType,
        targetValue: String,
        targetLabel: String,
        source: LearningSource = LearningSource.USER_TAUGHT,
        existingId: Long = 0,
    ) {
        val clean = spoken.trim()
        require(clean.isNotEmpty() && targetLabel.isNotBlank())
        dao.upsertWord(
            LearnedWordEntity(
                id = existingId,
                spoken = clean,
                matchKey = PersianTextNormalizer.matchKey(clean),
                targetType = type.name,
                targetValue = targetValue.trim(),
                targetLabel = targetLabel.trim(),
                source = source.name,
                hitCount = 0,
                createdAt = time.nowMillis(),
            ),
        )
    }

    suspend fun deleteWord(id: Long) = dao.deleteWord(id)

    suspend fun setPreference(key: String, label: String, value: String, source: LearningSource = LearningSource.USER_TAUGHT) =
        dao.upsertPreference(UserPreferenceEntity(key.trim(), label.trim(), value.trim(), source.name, time.nowMillis()))

    suspend fun deletePreference(key: String) = dao.deletePreference(key)

    suspend fun deleteCorrection(id: Long) = dao.deleteCorrection(id)

    suspend fun setPronunciation(word: String, pronunciation: String, existingId: Long = 0) =
        dao.upsertPronunciation(PronunciationEntity(existingId, word.trim(), pronunciation.trim(), time.nowMillis()))

    suspend fun deletePronunciation(id: Long) = dao.deletePronunciation(id)

    suspend fun resolveSuggestion(id: Long, accepted: Boolean) =
        dao.setSuggestionStatus(id, if (accepted) SuggestionStatus.ACCEPTED.name else SuggestionStatus.DISMISSED.name)

    suspend fun clearAll() = dao.clearAll()
}

@Singleton
class ConversationRepository @Inject constructor(private val dao: ConversationDao) {
    fun recent(limit: Int = 20) = dao.observeRecent(limit)
    suspend fun clear() {
        dao.clear()
        dao.clearContext()
    }
}

@Singleton
class ExecutionRepository @Inject constructor(private val dao: ExecutionDao) {
    fun recent(limit: Int = 100) = dao.observeRecent(limit)
    fun since(millis: Long) = dao.observeSince(millis)
    suspend fun clear() = dao.clear()
}

@Singleton
class SkillPermissionRepository @Inject constructor(private val dao: SkillPermissionDao) {
    val all = dao.observeAll()
    suspend fun set(skillId: String, action: String, allowed: Boolean) =
        dao.upsert(SkillPermissionEntity(skillId, action, allowed))
}

@Singleton
class VoiceProfileRepository @Inject constructor(private val dao: VoiceProfileDao) {
    val owner = dao.observeOwner()
    suspend fun delete() = dao.deleteAll()
}

@Singleton
class UserProfileRepository @Inject constructor(private val dao: UserProfileDao) {
    val profile = dao.observe()
}
