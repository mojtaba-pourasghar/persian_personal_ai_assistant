package ir.alita.engines.brain

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import ir.alita.assistant.brain.BrainMemory
import ir.alita.assistant.brain.Json
import ir.alita.core.security.KeystoreCipher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What the phone learned from the server: sentence → answer that worked. Stored in one file
 * encrypted with a Keystore key, capped at [MAX] entries (least recently used are dropped).
 */
@Singleton
class EncryptedBrainMemory @Inject constructor(
    @ApplicationContext context: Context,
    private val cipher: KeystoreCipher,
) : BrainMemory {

    private val file = File(context.noBackupFilesDir, "brain_memory.bin")
    private val mutex = Mutex()
    private var cache: LinkedHashMap<String, String>? = null

    override suspend fun recall(key: String): String? = mutex.withLock { load()[key] }

    override suspend fun remember(key: String, answerJson: String) = mutex.withLock {
        val map = load()
        map.remove(key)
        map[key] = answerJson
        while (map.size > MAX) map.remove(map.keys.first())
        withContext(Dispatchers.IO) {
            val tmp = File(file.path + ".tmp")
            tmp.writeBytes(cipher.encrypt(ALIAS, Json.write(map).toByteArray(Charsets.UTF_8)))
            tmp.renameTo(file)
        }
        Unit
    }

    private suspend fun load(): LinkedHashMap<String, String> {
        cache?.let { return it }
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                val text = cipher.decrypt(ALIAS, file.readBytes()).toString(Charsets.UTF_8)
                (Json.parse(text) as Map<*, *>).entries.associateTo(LinkedHashMap()) { it.key as String to it.value as String }
            }.getOrNull()
        } ?: LinkedHashMap()
        cache = LinkedHashMap<String, String>(64, 0.75f, true).also { it.putAll(loaded) }
        return cache!!
    }

    private companion object {
        const val ALIAS = "alita_brain_memory"
        const val MAX = 2000
    }
}
