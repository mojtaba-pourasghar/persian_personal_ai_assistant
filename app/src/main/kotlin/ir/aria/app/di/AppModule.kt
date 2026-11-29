package ir.aria.app.di

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import ir.aria.app.service.ConsentCoordinator
import ir.aria.assistant.CommandStore
import ir.aria.assistant.ConfirmationGateway
import ir.aria.assistant.EngineProvider
import ir.aria.assistant.ExecutionRecorder
import ir.aria.assistant.KnowledgeProvider
import ir.aria.assistant.LearningStore
import ir.aria.assistant.PermissionChecker
import ir.aria.assistant.RuntimeConfirmationGateway
import ir.aria.controller.AndroidKnowledgeProvider
import ir.aria.controller.AndroidSkillRegistry
import ir.aria.controller.RoomCommandStore
import ir.aria.controller.RoomExecutionRecorder
import ir.aria.controller.RoomLearningStore
import ir.aria.controller.RoomPermissionChecker
import ir.aria.controller.skills.SystemConsent
import ir.aria.core.domain.action.RiskPolicy
import ir.aria.core.domain.action.SkillRegistry
import ir.aria.core.domain.nlp.NlpEngine
import ir.aria.engines.EngineRegistry
import ir.aria.nlp.PersianNlpEngine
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

    companion object {
        @Provides @Singleton @AppScope
        fun appScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        @Provides fun riskPolicy(): RiskPolicy = RiskPolicy()
    }
}
