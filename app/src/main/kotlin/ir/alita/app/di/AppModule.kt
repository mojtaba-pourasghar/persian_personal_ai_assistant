package ir.alita.app.di

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import ir.alita.app.service.ConsentCoordinator
import ir.alita.assistant.CommandStore
import ir.alita.assistant.ConfirmationGateway
import ir.alita.assistant.EngineProvider
import ir.alita.assistant.ExecutionRecorder
import ir.alita.assistant.KnowledgeProvider
import ir.alita.assistant.LearningStore
import ir.alita.assistant.PermissionChecker
import ir.alita.assistant.RuntimeConfirmationGateway
import ir.alita.assistant.brain.BrainMemory
import ir.alita.assistant.brain.CloudBrain
import ir.alita.controller.AndroidKnowledgeProvider
import ir.alita.controller.AndroidSkillRegistry
import ir.alita.controller.RoomCommandStore
import ir.alita.controller.RoomExecutionRecorder
import ir.alita.controller.RoomLearningStore
import ir.alita.controller.RoomPermissionChecker
import ir.alita.controller.skills.SystemConsent
import ir.alita.core.domain.action.RiskPolicy
import ir.alita.core.domain.action.SkillRegistry
import ir.alita.core.domain.nlp.NlpEngine
import ir.alita.engines.EngineRegistry
import ir.alita.engines.brain.EncryptedBrainMemory
import ir.alita.engines.brain.LlamaCloudBrain
import ir.alita.nlp.PersianNlpEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class AppScope

@Module
@InstallIn(SingletonComponent::class)
abstract class AppModule {
    @Binds abstract fun engineProvider(impl: EngineRegistry): EngineProvider
    @Binds abstract fun skills(impl: AndroidSkillRegistry): SkillRegistry
    @Binds abstract fun knowledge(impl: AndroidKnowledgeProvider): KnowledgeProvider
    @Binds abstract fun commandStore(impl: RoomCommandStore): CommandStore
    @Binds abstract fun learningStore(impl: RoomLearningStore): LearningStore
    @Binds abstract fun recorder(impl: RoomExecutionRecorder): ExecutionRecorder
    @Binds abstract fun permissions(impl: RoomPermissionChecker): PermissionChecker
    @Binds abstract fun gateway(impl: RuntimeConfirmationGateway): ConfirmationGateway
    @Binds abstract fun nlp(impl: PersianNlpEngine): NlpEngine
    @Binds abstract fun consent(impl: ConsentCoordinator): SystemConsent
    @Binds abstract fun cloudBrain(impl: LlamaCloudBrain): CloudBrain
    @Binds abstract fun brainMemory(impl: EncryptedBrainMemory): BrainMemory

    companion object {
        @Provides @Singleton @AppScope
        fun appScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        @Provides fun riskPolicy(): RiskPolicy = RiskPolicy()
    }
}
