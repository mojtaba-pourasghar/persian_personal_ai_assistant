package ir.alita.core.data.repository

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import ir.alita.core.data.db.AlitaDatabase
import ir.alita.core.domain.settings.SettingsRepository
import ir.alita.core.security.DatabasePassphraseProvider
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
    private val database: Provider<AlitaDatabase>,
    private val passphrase: DatabasePassphraseProvider,
    private val settings: SettingsRepository,
) {
    suspend fun wipeEverything() {
        runCatching { database.get().close() }
        context.deleteDatabase(AlitaDatabase.NAME)
        passphrase.destroy()
        settings.clear()
        context.filesDir.resolve("voice").deleteRecursively()
        context.cacheDir.deleteRecursively()
    }
}
