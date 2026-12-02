package ir.alita.app.feature.dashboard

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import ir.alita.app.service.AssistantService
import ir.alita.app.service.BootReceiver
import ir.alita.assistant.AssistantManager
import ir.alita.assistant.AssistantRuntime
import ir.alita.core.data.entity.ConversationTurnEntity
import ir.alita.core.data.repository.ConversationRepository
import ir.alita.core.domain.assistant.AssistantState
import ir.alita.core.domain.settings.SettingsRepository
import ir.alita.core.platform.AlitaPermission
import ir.alita.core.platform.GrantState
import ir.alita.core.platform.PermissionStatusProvider
import ir.alita.engines.EngineRegistry
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DashboardUi(
    val state: AssistantState,
    val lastUser: ConversationTurnEntity? = null,
    val lastAssistant: ConversationTurnEntity? = null,
    val missingEngines: List<String> = emptyList(),
    val serviceRunning: Boolean = false,
    val canTalk: Boolean = false,
    val setup: List<SetupStep> = emptyList(),
)

enum class SetupAction { VOICE_SETUP, VOICE_TRAINING, RETRY }

/** One line of the «getting ready» checklist, always derived from the real engine state. */
data class SetupStep(
    val title: String,
    val detail: String,
    val done: Boolean,
    val progress: Float? = null,
    val action: SetupAction? = null,
    val actionLabel: String = "",
)

@HiltViewModel
class DashboardViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val manager: AssistantManager,
    private val runtime: AssistantRuntime,
    private val engines: EngineRegistry,
    private val settings: SettingsRepository,
    private val permissions: PermissionStatusProvider,
    private val bootstrap: ir.alita.engines.models.ModelBootstrap,
    private val voice: ir.alita.app.service.AlitaVoice,
    @ir.alita.app.di.AppScope private val appScope: kotlinx.coroutines.CoroutineScope,
    conversation: ConversationRepository,
) : ViewModel() {
    /** What the recognizer understood last (shown while «نمایش متن تشخیص‌داده‌شده» is on). */
    val transcript: StateFlow<ir.alita.assistant.Transcript?> = manager.transcript
    val showTranscript: StateFlow<Boolean> = settings.settings.map { it.showTranscript }.stateIn(viewModelScope, SharingStarted.Eagerly, true)


    val audioLevel: StateFlow<Float> = manager.audioLevel

    val ui: StateFlow<DashboardUi> = combine(
        combine(manager.state, conversation.recent(10), AssistantService.isRunning, engines.live) { a, b, c, d -> arrayOf<Any>(a, b, c, d) },
        bootstrap.state,
    ) { arr, boot ->
        @Suppress("UNCHECKED_CAST")
        val state = arr[0] as AssistantState
        @Suppress("UNCHECKED_CAST")
        val turns = arr[1] as List<ConversationTurnEntity>
        val running = arr[2] as Boolean
        val e = arr[3] as ir.alita.assistant.EngineSet
        DashboardUi(
            state = state,
            lastUser = turns.firstOrNull { it.role == "USER" },
            lastAssistant = turns.firstOrNull { it.role == "ASSISTANT" },
            missingEngines = e.missing(),
            serviceRunning = running,
            canTalk = e.stt != null && e.capture != null,
            setup = setupSteps(boot, e),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DashboardUi(manager.state.value))

    private fun setupSteps(boot: ir.alita.engines.models.BootstrapState, e: ir.alita.assistant.EngineSet): List<SetupStep> {
        val modelsDone = e.stt != null && e.speaker != null
        val modelsStep = when {
            modelsDone -> SetupStep("دریافت اطلاعات اولیه", "انجام شد", true)
            boot is ir.alita.engines.models.BootstrapState.Downloading ->
                SetupStep("دریافت اطلاعات اولیه", "در حال دریافت خودکار…", false, progress = boot.fraction)
            boot is ir.alita.engines.models.BootstrapState.WaitingForNetwork ->
                SetupStep("دریافت اطلاعات اولیه", "منتظر اینترنت هستم؛ وصل که شد خودم ادامه می‌دهم.", false)
            boot is ir.alita.engines.models.BootstrapState.Failed ->
                SetupStep("دریافت اطلاعات اولیه", "${boot.message} (خودکار دوباره تلاش می‌کنم)", false, action = SetupAction.RETRY, actionLabel = "تلاش دوباره")
            else -> SetupStep("دریافت اطلاعات اولیه", "در حال بررسی سرور…", false)
        }
        val profile = e.speaker?.hasProfile == true
        val wake = e.wakeWord?.isReady == true
        return listOf(
            modelsStep,
            SetupStep("ثبت صدای شما", if (profile) "انجام شد" else if (modelsDone) "چند جمله بخوانید تا فقط صدای شما را بشناسم." else "پس از دریافت اطلاعات اولیه",
                profile, action = if (!profile && modelsDone) SetupAction.VOICE_SETUP else null, actionLabel = "ثبت صدا"),
            SetupStep("عبارت «سلام آلیتا»", if (wake) "انجام شد" else if (profile) "عبارت را چند بار بگویید." else "پس از ثبت صدا",
                wake, action = if (!wake && profile) SetupAction.VOICE_TRAINING else null, actionLabel = "ضبط عبارت"),
        )
    }

    fun retrySetup() = bootstrap.kick(appScope)

    fun sayNotReady() = voice.say(ir.alita.assistant.UiPhrase.NOT_READY)

    fun refresh() {
        viewModelScope.launch {
            val micGranted = permissions.state(AlitaPermission.MICROPHONE) == GrantState.GRANTED
            val s = settings.settings.first()
            manager.refresh(s, micGranted, AssistantService.isRunning.value)
            // Resume hands-free listening when the user enabled it and the app is visible.
            if (s.listeningEnabled && micGranted && !AssistantService.isRunning.value && engines.engines().canListen) {
                AssistantService.start(context)
            }
        }
    }

    /** Mic button: a deliberate tap counts as the owner's presence (push-to-talk). */
    fun talk(): Boolean {
        if (!ui.value.canTalk) return false
        if (permissions.state(AlitaPermission.MICROPHONE) != GrantState.GRANTED) return false
        if (AssistantService.isRunning.value && runtime.isRunning) runtime.pushToTalk() else AssistantService.start(context, talk = true)
        return true
    }

    fun setListening(enabled: Boolean) = viewModelScope.launch {
        settings.update { it.copy(listeningEnabled = enabled) }
        BootReceiver.remember(context, enabled)
        if (enabled) AssistantService.start(context) else AssistantService.stop(context)
    }
}
