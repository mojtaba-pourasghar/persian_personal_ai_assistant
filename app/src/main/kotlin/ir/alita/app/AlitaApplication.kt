package ir.alita.app

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import ir.alita.app.di.AppScope
import ir.alita.app.service.ConsentCoordinator
import ir.alita.app.service.Notifications
import ir.alita.assistant.RuntimeConfirmationGateway
import ir.alita.controller.RoomLearningStore
import ir.alita.core.data.dao.ExecutionDao
import ir.alita.core.data.dao.LearningDao
import ir.alita.engines.EngineRegistry
import ir.alita.nlp.PersianNlpEngine
import ir.alita.core.domain.nlp.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class AlitaApplication : Application() {
    @Inject lateinit var engines: EngineRegistry
    @Inject lateinit var gateway: RuntimeConfirmationGateway
    @Inject lateinit var consent: ConsentCoordinator
    @Inject lateinit var learning: RoomLearningStore
    @Inject lateinit var learningDao: LearningDao
    @Inject lateinit var executionDao: ExecutionDao
    @Inject lateinit var nlp: PersianNlpEngine
    @Inject lateinit var bootstrap: ir.alita.engines.models.ModelBootstrap
    @Inject lateinit var announcer: ir.alita.app.service.SetupAnnouncer
    @Inject lateinit var commands: ir.alita.core.data.repository.CommandRepository
    @Inject @AppScope lateinit var scope: CoroutineScope

    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)
        // Sensitive actions: biometric/device credential via a consent activity.
        gateway.device = { title, description -> consent.deviceAuth(title, description) }
        val keyguard = getSystemService(android.app.KeyguardManager::class.java)
        gateway.unlocked = { !keyguard.isDeviceLocked }
        announcer.start(scope)
        scope.launch {
            runCatching { engines.reload() }
            // Ready-made routines, once (deleting one later never brings it back).
            val prefs = getSharedPreferences("alita_setup", MODE_PRIVATE)
            if (!prefs.getBoolean(KEY_DEFAULT_COMMANDS, false)) {
                runCatching { commands.installDefaults() }.onSuccess { prefs.edit().putBoolean(KEY_DEFAULT_COMMANDS, true).apply() }
            }
            // Download the required models by itself (and keep them up to date); nothing is asked of the user.
            bootstrap.start(scope)
            // Re-train the intent classifier with examples confirmed by this user.
            runCatching {
                learningDao.aliases().forEach { a -> Intent.entries.firstOrNull { it.name == a.intent }?.let { nlp.learnExample(a.phrase, it) } }
            }
            runCatching { learning.mineSuggestions(executionDao) }
        }
    }

    private companion object {
        const val KEY_DEFAULT_COMMANDS = "default_commands_v1"
    }
}
