package ir.alita.app.service

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import ir.alita.assistant.UiPhrase
import ir.alita.engines.models.BootstrapState
import ir.alita.engines.models.ModelBootstrap
import ir.alita.engines.EngineRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Says what is happening while Alita sets itself up, once per milestone. */
@Singleton
class SetupAnnouncer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val bootstrap: ModelBootstrap,
    private val engines: EngineRegistry,
    private val voice: AlitaVoice,
) {
    private val prefs by lazy { context.getSharedPreferences("alita_setup", Context.MODE_PRIVATE) }
    private var announcedDownload = false
    private var announcedOffline = false

    fun start(scope: CoroutineScope) {
        scope.launch {
            combine(bootstrap.state, engines.live) { b, e -> b to e }.collect { (b, e) ->
                when (b) {
                    is BootstrapState.Downloading -> if (!announcedDownload) { announcedDownload = true; voice.say(UiPhrase.SETUP_STARTED) }
                    BootstrapState.WaitingForNetwork ->
                        if (!announcedOffline && !prefs.getBoolean(KEY_MODELS_DONE, false)) { announcedOffline = true; voice.say(UiPhrase.NEED_INTERNET) }
                    is BootstrapState.Failed -> Unit
                    BootstrapState.Ready -> {
                        if (!prefs.getBoolean(KEY_MODELS_DONE, false) && e.stt != null) {
                            prefs.edit().putBoolean(KEY_MODELS_DONE, true).apply()
                            voice.say(UiPhrase.MODELS_READY)
                        }
                    }
                    else -> Unit
                }
                // Guide the user through the remaining personal steps, once each.
                val hasModels = e.stt != null && e.speaker != null
                val hasProfile = e.speaker?.hasProfile == true
                val hasWake = e.wakeWord?.isReady == true
                if (hasModels && !hasProfile && once(KEY_ENROLL)) voice.say(UiPhrase.NEXT_ENROLL)
                else if (hasModels && hasProfile && !hasWake && once(KEY_WAKE)) voice.say(UiPhrase.NEXT_WAKE)
                else if (hasModels && hasProfile && hasWake && once(KEY_ALL)) voice.say(UiPhrase.ALL_READY)
            }
        }
    }

    private fun once(key: String): Boolean {
        if (prefs.getBoolean(key, false)) return false
        prefs.edit().putBoolean(key, true).apply()
        return true
    }

    private companion object {
        const val KEY_MODELS_DONE = "models_ready_announced"
        const val KEY_ENROLL = "announced_enroll"
        const val KEY_WAKE = "announced_wake"
        const val KEY_ALL = "announced_all"
    }
}
