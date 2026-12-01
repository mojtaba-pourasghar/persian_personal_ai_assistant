package ir.alita.app.feature.models

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import ir.alita.app.di.AppScope
import ir.alita.core.domain.settings.SettingsRepository
import ir.alita.engines.EngineRegistry
import ir.alita.engines.models.ModelKind
import ir.alita.engines.models.ModelManager
import ir.alita.engines.models.ModelsState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ModelsViewModel @Inject constructor(
    private val manager: ModelManager,
    private val engines: EngineRegistry,
    private val settings: SettingsRepository,
    @AppScope private val appScope: CoroutineScope,
) : ViewModel() {
    val state: StateFlow<ModelsState> = manager.state
    val loadErrors: StateFlow<Map<ModelKind, String>> = engines.loadErrors
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    val requireSignature get() = manager.requireSignature

    init {
        viewModelScope.launch {
            manager.loadInstalled()
            if (manager.state.value.manifest == null && manager.serverUrl().isNotBlank()) manager.refreshManifest()
        }
    }

    suspend fun currentServer(): String = manager.serverUrl()

    fun setServer(url: String) = viewModelScope.launch {
        settings.update { it.copy(modelServerUrl = url.trim()) }
        manager.refreshManifest()
    }

    fun refresh() = viewModelScope.launch { manager.refreshManifest() }

    /** Runs in the application scope so leaving the screen does not cancel the download. */
    fun installRequired() = appScope.launch {
        manager.install()
        engines.reload()
    }

    fun install(id: String) = appScope.launch {
        manager.install(listOf(id))
        engines.reload()
    }

    fun delete(id: String) = viewModelScope.launch {
        manager.delete(id)
        engines.reload()
    }

    fun import(uri: Uri) = appScope.launch {
        manager.importPackage(uri)
            .onSuccess { _message.value = "$it مدل نصب شد." }
            .onFailure { _message.value = it.message }
        engines.reload()
    }

    fun consumeMessage() { _message.value = null }
}
