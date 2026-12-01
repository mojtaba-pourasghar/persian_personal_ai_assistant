package ir.alita.core.data.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import ir.alita.core.data.db.AlitaDatabase
import ir.alita.core.security.DatabasePassphraseProvider
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataModule {

    @Provides
    @Singleton
    fun database(
        @ApplicationContext context: Context,
        passphrase: DatabasePassphraseProvider,
    ): AlitaDatabase {
        System.loadLibrary("sqlcipher")
        return Room.databaseBuilder(context, AlitaDatabase::class.java, AlitaDatabase.NAME)
            .openHelperFactory(SupportOpenHelperFactory(passphrase.passphrase()))
            .build()
    }

    @Provides fun userProfileDao(db: AlitaDatabase) = db.userProfileDao()
    @Provides fun voiceProfileDao(db: AlitaDatabase) = db.voiceProfileDao()
    @Provides fun commandDao(db: AlitaDatabase) = db.commandDao()
    @Provides fun learningDao(db: AlitaDatabase) = db.learningDao()
    @Provides fun conversationDao(db: AlitaDatabase) = db.conversationDao()
    @Provides fun executionDao(db: AlitaDatabase) = db.executionDao()
    @Provides fun skillPermissionDao(db: AlitaDatabase) = db.skillPermissionDao()
    @Provides fun securitySettingDao(db: AlitaDatabase) = db.securitySettingDao()
    @Provides fun engineDao(db: AlitaDatabase) = db.engineDao()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class DataBindings {
    @dagger.Binds
    abstract fun settings(impl: ir.alita.core.data.settings.DataStoreSettingsRepository): ir.alita.core.domain.settings.SettingsRepository

    @dagger.Binds
    abstract fun time(impl: ir.alita.core.common.SystemTimeProvider): ir.alita.core.common.TimeProvider
}
