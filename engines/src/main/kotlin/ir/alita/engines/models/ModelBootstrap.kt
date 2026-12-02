package ir.alita.engines.models

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import ir.alita.engines.EngineRegistry
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

sealed interface BootstrapState {
    /** No server address was compiled in or entered. */
    data object NoServer : BootstrapState
    data object WaitingForNetwork : BootstrapState
    data object Checking : BootstrapState
    data class Downloading(val fraction: Float, val label: String) : BootstrapState
    /** Every required model is installed and loaded. */
    data object Ready : BootstrapState
    data class Failed(val message: String) : BootstrapState
}

/**
 * Makes the user's life simple: on every launch Alita checks the model server by itself and
 * downloads whatever is required (or newer) in the background. Nothing is asked of the user.
 *
 *  • waits for a working network and resumes the moment one appears
 *  • resumable downloads (the manager keeps partial files), retry with growing back-off
 *  • re-checks for model updates every few hours while the process lives
 *  • reloads the engines as soon as a model finishes, so the assistant becomes usable immediately
 */
@Singleton
class ModelBootstrap @Inject constructor(
    @ApplicationContext private val context: Context,
    private val models: ModelManager,
    private val engines: EngineRegistry,
) {
    private val _state = MutableStateFlow<BootstrapState>(BootstrapState.Checking)
    val state: StateFlow<BootstrapState> = _state.asStateFlow()
    private var job: Job? = null

    fun start(scope: CoroutineScope) {
        if (job?.isActive == true) return
        job = scope.launch { loop() }
    }

    /** Called when the user changes the server address or taps «تلاش دوباره». */
    fun kick(scope: CoroutineScope) {
        job?.cancel()
        job = scope.launch { loop() }
    }

    private suspend fun loop() {
        var backoff = FIRST_RETRY_MS
        while (true) {
            if (models.serverUrl().isBlank()) {
                _state.value = BootstrapState.NoServer
                delay(60_000); continue
            }
            if (!online()) {
                _state.value = BootstrapState.WaitingForNetwork
                awaitNetwork(); continue
            }
            _state.value = BootstrapState.Checking
            if (!models.refreshManifest()) {
                _state.value = BootstrapState.Failed(models.state.value.manifestError ?: "سرور پاسخ نداد.")
                delay(backoff); backoff = minOf(backoff * 2, MAX_RETRY_MS); continue
            }
            val manifest = models.state.value.manifest ?: continue
            var pending = pendingModels(manifest)
            if (pending.isNotEmpty()) {
                val total = pending.sumOf { it.size }.coerceAtLeast(1)
                val watcher = CoroutineScopeHolder.launchWatcher(models, pending, total) { fraction, label ->
                    _state.value = BootstrapState.Downloading(fraction, label)
                }
                try {
                    models.install(pending.map { it.id })
                } finally {
                    watcher.cancel()
                }
                engines.reload()
                pending = pendingModels(manifest)
            } else {
                engines.reload()
            }
            if (pending.isEmpty()) {
                _state.value = BootstrapState.Ready
                backoff = FIRST_RETRY_MS
                delay(RECHECK_MS)             // look for updates again later
            } else {
                val failure = pending.firstNotNullOfOrNull { (models.state.value.statuses[it.id] as? ModelStatus.Failed)?.message }
                _state.value = BootstrapState.Failed(failure ?: "دریافت مدل‌ها کامل نشد.")
                delay(backoff); backoff = minOf(backoff * 2, MAX_RETRY_MS)
            }
        }
    }

    /** Required models that are not installed at the server's version yet. */
    private fun pendingModels(manifest: ModelManifest): List<ModelSpec> {
        val installed = models.state.value.installed
        return manifest.models.filter { it.required && installed[it.id]?.version != it.version }
    }

    private fun online(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /** Suspends until a network shows up (or a minute passed, then the caller re-checks). */
    private suspend fun awaitNetwork() {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val ready = CompletableDeferred<Unit>()
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { ready.complete(Unit) }
        }
        runCatching { cm.registerDefaultNetworkCallback(callback) }
        try {
            withTimeoutOrNull(60_000) { ready.await() }
        } finally {
            runCatching { cm.unregisterNetworkCallback(callback) }
        }
    }

    private companion object {
        const val FIRST_RETRY_MS = 15_000L
        const val MAX_RETRY_MS = 10 * 60_000L
        const val RECHECK_MS = 6 * 60 * 60_000L
    }
}

/** Aggregates per-model download progress into one fraction for the UI. */
internal object CoroutineScopeHolder {
    fun launchWatcher(
        models: ModelManager,
        pending: List<ModelSpec>,
        total: Long,
        onProgress: (Float, String) -> Unit,
    ): Job {
        val scope = CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default)
        return scope.launch {
            models.state.collect { s ->
                var done = 0L
                var current = pending.first().name
                for (spec in pending) {
                    when (val st = s.statuses[spec.id]) {
                        is ModelStatus.Downloading -> { done += st.bytes; current = spec.name }
                        is ModelStatus.Verifying, is ModelStatus.Installing, is ModelStatus.Installed -> done += spec.size
                        else -> Unit
                    }
                }
                onProgress((done.toFloat() / total).coerceIn(0f, 1f), current)
            }
        }
    }
}
