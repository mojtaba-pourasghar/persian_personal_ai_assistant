package ir.aria.core.data.repository

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import ir.aria.core.data.db.AriaDatabase
import ir.aria.core.domain.settings.SettingsRepository
import ir.aria.core.security.DatabasePassphraseProvider
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

/**
 * «حذف کامل همه اطلاعات شخصی»: closes and deletes the encrypted database, destroys its key
 * and clears all settings. The process must be restarted afterwards.
 */
@Singleton
class DataWiper @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: Provider<AriaDatabase>,
    private val passphrase: DatabasePassphraseProvider,
    private val settings: SettingsRepository,
) {
    suspend fun wipeEverything() {
        runCatching { database.get().close() }
        context.deleteDatabase(AriaDatabase.NAME)
        passphrase.destroy()
        settings.clear()
        context.filesDir.resolve("voice").deleteRecursively()
        context.cacheDir.deleteRecursively()
    }
}
