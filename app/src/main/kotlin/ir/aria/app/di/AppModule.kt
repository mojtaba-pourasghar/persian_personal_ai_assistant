package ir.aria.app.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import ir.aria.assistant.EngineProvider
import ir.aria.assistant.EngineSet
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Phase 1: no audio engine is installed yet. Each later phase replaces a null with a real
 * implementation; nothing here pretends to listen.
 */
@Singleton
class InstalledEngineProvider @Inject constructor() : EngineProvider {
    override fun engines(): EngineSet = EngineSet()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class AppModule {
    @Binds
    abstract fun engineProvider(impl: InstalledEngineProvider): EngineProvider
}
