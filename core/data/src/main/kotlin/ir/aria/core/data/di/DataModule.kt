package ir.aria.core.data.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import ir.aria.core.data.db.AriaDatabase
import ir.aria.core.security.DatabasePassphraseProvider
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
    ): AriaDatabase {
        System.loadLibrary("sqlcipher")
        return Room.databaseBuilder(context, AriaDatabase::class.java, AriaDatabase.NAME)
            .openHelperFactory(SupportOpenHelperFactory(passphrase.passphrase()))
            .build()
    }

    @Provides fun userProfileDao(db: AriaDatabase) = db.userProfileDao()
    @Provides fun voiceProfileDao(db: AriaDatabase) = db.voiceProfileDao()
    @Provides fun commandDao(db: AriaDatabase) = db.commandDao()
    @Provides fun learningDao(db: AriaDatabase) = db.learningDao()
    @Provides fun conversationDao(db: AriaDatabase) = db.conversationDao()
    @Provides fun executionDao(db: AriaDatabase) = db.executionDao()
    @Provides fun skillPermissionDao(db: AriaDatabase) = db.skillPermissionDao()
    @Provides fun securitySettingDao(db: AriaDatabase) = db.securitySettingDao()
    @Provides fun engineDao(db: AriaDatabase) = db.engineDao()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class DataBindings {
    @dagger.Binds
    abstract fun settings(impl: ir.aria.core.data.settings.DataStoreSettingsRepository): ir.aria.core.domain.settings.SettingsRepository

    @dagger.Binds
    abstract fun time(impl: ir.aria.core.common.SystemTimeProvider): ir.aria.core.common.TimeProvider
}
