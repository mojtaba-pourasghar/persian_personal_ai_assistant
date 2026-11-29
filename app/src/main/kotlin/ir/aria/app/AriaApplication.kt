package ir.aria.app

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import ir.aria.app.di.AppScope
import ir.aria.app.service.ConsentCoordinator
import ir.aria.app.service.Notifications
import ir.aria.assistant.RuntimeConfirmationGateway
import ir.aria.controller.RoomLearningStore
import ir.aria.core.data.dao.ExecutionDao
import ir.aria.core.data.dao.LearningDao
import ir.aria.engines.EngineRegistry
import ir.aria.nlp.PersianNlpEngine
import ir.aria.core.domain.nlp.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class AriaApplication : Application() {
    @Inject lateinit var engines: EngineRegistry
    @Inject lateinit var gateway: RuntimeConfirmationGateway
    @Inject lateinit var consent: ConsentCoordinator
    @Inject lateinit var learning: RoomLearningStore
    @Inject lateinit var learningDao: LearningDao
    @Inject lateinit var executionDao: ExecutionDao
    @Inject lateinit var nlp: PersianNlpEngine
    @Inject @AppScope lateinit var scope: CoroutineScope

    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)
        // Sensitive actions: biometric/device credential via a consent activity.
        gateway.device = { title, description -> consent.deviceAuth(title, description) }
        scope.launch {
            runCatching { engines.reload() }
            // Re-train the intent classifier with examples confirmed by this user.
            runCatching {
                learningDao.aliases().forEach { a -> Intent.entries.firstOrNull { it.name == a.intent }?.let { nlp.learnExample(a.phrase, it) } }
            }
            runCatching { learning.mineSuggestions(executionDao) }
        }
    }
}
