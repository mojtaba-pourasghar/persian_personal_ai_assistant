package ir.alita.core.security

import android.content.Context
import android.util.Base64
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Provides the SQLCipher passphrase. A random 32-byte secret is generated once, wrapped with a
 * Keystore AES-GCM key and stored (wrapped) in no-backup private preferences.
 * The raw passphrase never leaves memory and is never written to disk in clear.
 */
@Singleton
class DatabasePassphraseProvider @Inject constructor(
    @ApplicationContext private val context: Context,
    private val cipher: KeystoreCipher,
) {
    private val prefs by lazy { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }

    @Synchronized
    fun passphrase(): ByteArray {
        val stored = prefs.getString(KEY_WRAPPED, null)
        if (stored != null) {
            return cipher.decrypt(KEY_ALIAS, Base64.decode(stored, Base64.NO_WRAP))
        }
        val secret = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val wrapped = cipher.encrypt(KEY_ALIAS, secret)
        prefs.edit().putString(KEY_WRAPPED, Base64.encodeToString(wrapped, Base64.NO_WRAP)).commit()
        return secret
    }

    /** Destroys the passphrase. The encrypted database becomes permanently unreadable. */
    @Synchronized
    fun destroy() {
        prefs.edit().clear().commit()
        cipher.deleteKey(KEY_ALIAS)
    }

    private companion object {
        const val PREFS = "alita_db_secret"
        const val KEY_WRAPPED = "wrapped_passphrase"
        const val KEY_ALIAS = "alita_db_wrapping_key"
    }
}
