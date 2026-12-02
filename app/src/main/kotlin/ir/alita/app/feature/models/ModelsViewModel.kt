package ir.alita.app.feature.models

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import ir.alita.app.di.AppScope
import ir.alita.engines.EngineRegistry
import ir.alita.engines.models.BootstrapState
import ir.alita.engines.models.ModelBootstrap
import ir.alita.engines.models.ModelKind
import ir.alita.engines.models.ModelManager
import ir.alita.engines.models.ModelsState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Read-only view of the offline models. The server address is fixed inside the app and the
 * download runs by itself ([ModelBootstrap]); the user only sees progress and can retry.
 */
@HiltViewModel
class ModelsViewModel @Inject constructor(
    private val manager: ModelManager,
    private val bootstrap: ModelBootstrap,
    engines: EngineRegistry,
    @AppScope private val appScope: CoroutineScope,
) : ViewModel() {
    val state: StateFlow<ModelsState> = manager.state
    val boot: StateFlow<BootstrapState> = bootstrap.state
    val loadErrors: StateFlow<Map<ModelKind, String>> = engines.loadErrors

    init {
        viewModelScope.launch { manager.loadInstalled() }
    }

    fun retry() = bootstrap.kick(appScope)
}
