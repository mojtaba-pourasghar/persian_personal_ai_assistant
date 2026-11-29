package ir.aria.app.feature.learning

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import ir.aria.core.data.entity.CorrectionEntity
import ir.aria.core.data.entity.LearnedWordEntity
import ir.aria.core.data.entity.LearningSuggestionEntity
import ir.aria.core.data.entity.PronunciationEntity
import ir.aria.core.data.entity.UserPreferenceEntity
import ir.aria.core.data.repository.CommandRepository
import ir.aria.core.data.repository.LearningRepository
import ir.aria.core.domain.learning.LearnedTargetType
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LearningUi(
    val words: List<LearnedWordEntity> = emptyList(),
    val preferences: List<UserPreferenceEntity> = emptyList(),
    val corrections: List<CorrectionEntity> = emptyList(),
    val pronunciations: List<PronunciationEntity> = emptyList(),
    val suggestions: List<LearningSuggestionEntity> = emptyList(),
    val commandCount: Int = 0,
)

@HiltViewModel
class LearningViewModel @Inject constructor(
    private val repo: LearningRepository,
    private val commands: CommandRepository,
    private val learningDao: ir.aria.core.data.dao.LearningDao,
    private val engines: ir.aria.engines.EngineRegistry,
    private val knowledge: ir.aria.controller.AndroidKnowledgeProvider,
) : ViewModel() {
    val canSpeak: Boolean get() = engines.engines().tts != null

    /** Speaks a name the way the TTS will pronounce it (after the user's dictionary). */
    fun play(text: String) = viewModelScope.launch { engines.engines().tts?.speak(text) }

    /** «بساز»: turn a behaviour suggestion into a real voice command (user names it later). */
    fun acceptSuggestion(id: Long) = viewModelScope.launch {
        val s = learningDao.suggestion(id) ?: return@launch
        val steps = ir.aria.assistant.StepCodec.decode(s.payload)
        if (steps.isNotEmpty()) {
            val name = "میانبر ${steps.first().action.label}"
            commands.save(
                ir.aria.core.domain.command.VoiceCommand(
                    name = name, description = "پیشنهادشده از روی تکرار", triggers = listOf(name),
                    steps = steps.map { ir.aria.core.domain.command.WorkflowStep(it) },
                ),
            )
            knowledge.invalidate()
        }
        repo.resolveSuggestion(id, true)
    }

    val ui: StateFlow<LearningUi> = combine(
        repo.words, repo.preferences, repo.corrections, repo.pronunciations,
        combine(repo.suggestions, commands.observeAll()) { s, c -> s to c.size },
    ) { w, p, c, pr, (s, cc) ->
        LearningUi(w, p, c, pr, s, cc)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LearningUi())

    fun teachWord(spoken: String, type: LearnedTargetType, target: String, id: Long = 0) = launch {
        repo.teachWord(spoken, type, targetValue = target, targetLabel = target, existingId = id)
    }
    fun deleteWord(id: Long) = launch { repo.deleteWord(id) }
    fun setPreference(label: String, value: String, key: String? = null) = launch {
        repo.setPreference(key ?: label, label, value)
    }
    fun deletePreference(key: String) = launch { repo.deletePreference(key) }
    fun deleteCorrection(id: Long) = launch { repo.deleteCorrection(id) }
    fun setPronunciation(word: String, pron: String, id: Long = 0) = launch { repo.setPronunciation(word, pron, id) }
    fun deletePronunciation(id: Long) = launch { repo.deletePronunciation(id) }
    fun resolveSuggestion(id: Long, accept: Boolean) = launch { repo.resolveSuggestion(id, accept) }
    fun clearAll() = launch { repo.clearAll() }

    private fun launch(block: suspend () -> Unit) { viewModelScope.launch { block() } }
}
