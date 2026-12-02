package ir.alita.engines.models

import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import ir.alita.core.common.TimeProvider
import ir.alita.core.data.dao.EngineDao
import ir.alita.core.data.entity.InstalledModelEntity
import ir.alita.core.domain.settings.SettingsRepository
import ir.alita.engines.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton

sealed interface ModelStatus {
    data object NotInstalled : ModelStatus
    data class Downloading(val bytes: Long, val total: Long) : ModelStatus {
        val fraction: Float get() = if (total > 0) (bytes.toFloat() / total).coerceIn(0f, 1f) else 0f
    }
    data object Verifying : ModelStatus
    data object Installing : ModelStatus
    data class Installed(val version: String, val updateAvailable: Boolean) : ModelStatus
    data class Failed(val message: String) : ModelStatus
}

data class ModelsState(
    val serverUrl: String = "",
    val manifest: ModelManifest? = null,
    val manifestError: String? = null,
    val signatureVerified: Boolean = false,
    val statuses: Map<String, ModelStatus> = emptyMap(),
    val installed: Map<String, InstalledModelEntity> = emptyMap(),
    val busy: Boolean = false,
)

/**
 * Downloads models ONCE from the configured server, verifies them and installs them into
 * app-private storage. Afterwards every engine runs fully offline.
 *
 *  • HTTPS only, resumable downloads (HTTP Range), size limits from the manifest
 *  • ECDSA-signed manifest (public key compiled into the app) + SHA-256 per file
 *  • zip-slip safe extraction, atomic install (temp dir → rename), old versions removed
 *  • offline alternative: import a model package file via the Storage Access Framework
 */
@Singleton
class ModelManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: EngineDao,
    private val settings: SettingsRepository,
    private val time: TimeProvider,
) {
    private val root = File(context.filesDir, "models").apply { mkdirs() }
    private val downloads = File(context.cacheDir, "model-downloads").apply { mkdirs() }
    private val verifier = ManifestVerifier(BuildConfig.MODEL_PUBLIC_KEY)
    private val mutex = Mutex()

    private val _state = MutableStateFlow(ModelsState())
    val state: StateFlow<ModelsState> = _state.asStateFlow()

    /** Release builds refuse unsigned manifests; debug builds allow them for testing. */
    val requireSignature: Boolean get() = verifier.isConfigured || !BuildConfig.DEBUG

    /** The model server is fixed in the app at build time; the user is never asked for it. */
    fun serverUrl(): String = BuildConfig.MODEL_SERVER_URL.trimEnd('/')

    suspend fun loadInstalled() {
        val installed = dao.installed().filter { File(it.path).exists() }.associateBy { it.id }
        _state.update { s ->
            s.copy(installed = installed, statuses = s.statuses + installed.mapValues { (id, m) -> ModelStatus.Installed(m.version, s.manifest?.models?.firstOrNull { it.id == id }?.let { it.version != m.version } == true) })
        }
    }

    fun installedPath(kind: ModelKind): File? =
        _state.value.installed.values.firstOrNull { it.kind == kind.name }?.let { File(it.path) }?.takeIf { it.exists() }

    fun installedOptions(kind: ModelKind): Map<String, String> =
        _state.value.installed.values.firstOrNull { it.kind == kind.name }?.options?.let { json ->
            runCatching { JSONObject(json).let { o -> o.keys().asSequence().associateWith { o.getString(it) } } }.getOrNull()
        } ?: emptyMap()

    suspend fun refreshManifest(): Boolean = withContext(Dispatchers.IO) {
        val base = serverUrl()
        _state.update { it.copy(serverUrl = base, manifestError = null) }
        if (base.isBlank()) {
            _state.update { it.copy(manifestError = "آدرس سرور مدل‌ها تنظیم نشده است.") }
            return@withContext false
        }
        if (!base.startsWith("https://") && !BuildConfig.DEBUG) {
            _state.update { it.copy(manifestError = "فقط آدرس HTTPS مجاز است.") }
            return@withContext false
        }
        try {
            val bytes = fetchBytes("$base/manifest.json", MAX_MANIFEST)
            var signed = false
            if (verifier.isConfigured) {
                val sig = String(fetchBytes("$base/manifest.json.sig", 4096))
                if (!verifier.verify(bytes, sig)) error("امضای فهرست مدل‌ها نامعتبر است.")
                signed = true
            } else if (requireSignature) {
                error("کلید عمومی تأیید مدل‌ها در برنامه تنظیم نشده است.")
            }
            val manifest = ModelManifest.parse(String(bytes))
            _state.update { it.copy(manifest = manifest, signatureVerified = signed) }
            loadInstalled()
            true
        } catch (e: Exception) {
            _state.update { it.copy(manifestError = e.message ?: e.javaClass.simpleName) }
            false
        }
    }

    /** Downloads and installs the given models (default: all required + not yet installed). */
    suspend fun install(ids: Collection<String>? = null) = mutex.withLock {
        val manifest = _state.value.manifest ?: return@withLock
        val targets = manifest.models.filter { spec ->
            if (ids != null) spec.id in ids
            else spec.required && _state.value.installed[spec.id]?.version != spec.version
        }
        _state.update { it.copy(busy = true) }
        try {
            for (spec in targets) {
                try {
                    installOne(spec)
                } catch (e: Exception) {
                    currentCoroutineContext().ensureActive()
                    setStatus(spec.id, ModelStatus.Failed(e.message ?: e.javaClass.simpleName))
                }
            }
        } finally {
            _state.update { it.copy(busy = false) }
            loadInstalled()
        }
    }

    private suspend fun installOne(spec: ModelSpec) = withContext(Dispatchers.IO) {
        val base = serverUrl()
        val part = File(downloads, "${spec.id}-${spec.version}.part")
        download("$base/${spec.file}", part, spec)
        setStatus(spec.id, ModelStatus.Verifying)
        val hash = sha256(part)
        if (hash != spec.sha256) {
            part.delete()
            error("فایل دریافتی سالم نیست (sha256 مطابقت ندارد).")
        }
        setStatus(spec.id, ModelStatus.Installing)
        val path = installFile(spec, part.inputStream())
        part.delete()
        record(spec, path)
    }

    private suspend fun installFile(spec: ModelSpec, input: InputStream): File {
        val finalDir = File(root, "${spec.id}/${spec.version}")
        val tmp = File(root, "${spec.id}/.tmp-${time.nowMillis()}").apply { deleteRecursively(); mkdirs() }
        input.use { stream ->
            when (spec.format) {
                "zip" -> unzip(stream, tmp, spec.size * 6)
                "gz" -> GZIPInputStream(stream).use { gz -> File(tmp, spec.file.removeSuffix(".gz").substringAfterLast('/')).outputStream().use { gz.copyTo(it) } }
                else -> File(tmp, spec.file.substringAfterLast('/')).outputStream().use { stream.copyTo(it) }
            }
        }
        finalDir.deleteRecursively()
        if (!tmp.renameTo(finalDir)) throw IOException("نصب مدل ناموفق بود.")
        // Remove older versions of the same model.
        File(root, spec.id).listFiles()?.filter { it.name != spec.version }?.forEach { it.deleteRecursively() }
        // For a single-file model the path is the file; for zips, the (single top-level) folder.
        val children = finalDir.listFiles().orEmpty()
        return when {
            spec.format != "zip" -> children.single()
            children.size == 1 && children[0].isDirectory -> children[0]
            else -> finalDir
        }
    }

    private suspend fun record(spec: ModelSpec, path: File) {
        dao.saveInstalled(
            InstalledModelEntity(
                id = spec.id, kind = spec.kind.name, version = spec.version, path = path.absolutePath,
                sha256 = spec.sha256, sizeBytes = spec.size, options = JSONObject(spec.options).toString(), installedAt = time.nowMillis(),
            ),
        )
        setStatus(spec.id, ModelStatus.Installed(spec.version, false))
    }

    suspend fun delete(id: String) = mutex.withLock {
        File(root, id).deleteRecursively()
        dao.deleteInstalled(id)
        setStatus(id, ModelStatus.NotInstalled)
        loadInstalled()
    }

    /**
     * Offline install from a package file chosen by the user (zip containing manifest.json,
     * optional manifest.json.sig and the model files). Same verification rules apply.
     */
    suspend fun importPackage(uri: Uri): Result<Int> = mutex.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                val staging = File(downloads, "import-${time.nowMillis()}").apply { mkdirs() }
                try {
                    context.contentResolver.openInputStream(uri)!!.use { unzip(it, staging, MAX_IMPORT) }
                    val manifestFile = staging.walkTopDown().first { it.name == "manifest.json" }
                    val dir = manifestFile.parentFile!!
                    val bytes = manifestFile.readBytes()
                    if (verifier.isConfigured) {
                        val sig = File(dir, "manifest.json.sig").takeIf { it.exists() }?.readText() ?: error("بسته امضا ندارد.")
                        if (!verifier.verify(bytes, sig)) error("امضای بسته نامعتبر است.")
                    } else if (requireSignature) error("کلید عمومی تأیید مدل‌ها در برنامه تنظیم نشده است.")
                    val manifest = ModelManifest.parse(String(bytes))
                    var count = 0
                    for (spec in manifest.models) {
                        val f = File(dir, spec.file)
                        if (!f.exists()) continue
                        if (sha256(f) != spec.sha256) error("فایل ${spec.file} سالم نیست.")
                        record(spec, installFile(spec, f.inputStream()))
                        count++
                    }
                    count
                } finally {
                    staging.deleteRecursively()
                    loadInstalled()
                }
            }
        }
    }

    // ---------------------------------------------------------------- networking

    private fun open(url: String, from: Long = 0): HttpURLConnection {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", "AlitaAssistant/1 (model-manager)")
        if (from > 0) conn.setRequestProperty("Range", "bytes=$from-")
        return conn
    }

    private fun fetchBytes(url: String, limit: Long): ByteArray {
        val conn = open(url)
        try {
            if (conn.responseCode !in 200..299) throw IOException("خطای سرور ${conn.responseCode} برای ${url.substringAfterLast('/')}")
            return conn.inputStream.use { readLimited(it, limit) }
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun download(url: String, part: File, spec: ModelSpec) {
        var existing = if (part.exists()) part.length() else 0L
        if (existing > spec.size) { part.delete(); existing = 0 }
        if (existing == spec.size) return
        val conn = open(url, existing)
        try {
            val code = conn.responseCode
            val append = code == 206
            if (code !in 200..299) throw IOException("خطای سرور $code")
            if (!append) existing = 0
            var done = existing
            setStatus(spec.id, ModelStatus.Downloading(done, spec.size))
            conn.inputStream.use { input ->
                FileOutputStream(part, append).use { out ->
                    val buf = ByteArray(64 * 1024)
                    var lastReport = 0L
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        done += n
                        if (done > spec.size) throw IOException("حجم فایل بیشتر از مقدار اعلام‌شده است.")
                        out.write(buf, 0, n)
                        if (done - lastReport > 256 * 1024) {
                            lastReport = done
                            setStatus(spec.id, ModelStatus.Downloading(done, spec.size))
                        }
                    }
                }
            }
            if (done != spec.size) throw IOException("دانلود ناقص ماند؛ دوباره تلاش کنید (ادامه از همین نقطه).")
        } finally {
            conn.disconnect()
        }
    }

    private fun setStatus(id: String, status: ModelStatus) = _state.update { it.copy(statuses = it.statuses + (id to status)) }

    // ---------------------------------------------------------------- files

    private fun readLimited(input: InputStream, limit: Long): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > limit) throw IOException("پاسخ سرور بیش از حد بزرگ است.")
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private fun unzip(input: InputStream, dest: File, maxBytes: Long) {
        val canonical = dest.canonicalPath + File.separator
        var total = 0L
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val out = File(dest, entry.name)
                // zip-slip protection
                if (!out.canonicalPath.startsWith(canonical)) throw IOException("مسیر نامعتبر در بسته: ${entry.name}")
                if (entry.isDirectory) { out.mkdirs(); continue }
                out.parentFile?.mkdirs()
                FileOutputStream(out).use { fos ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = zip.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > maxBytes) throw IOException("بسته بیش از حد بزرگ است.")
                        fos.write(buf, 0, n)
                    }
                }
            }
        }
    }

    private fun sha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(1 shl 16)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private companion object {
        const val MAX_MANIFEST = 256L * 1024
        const val MAX_IMPORT = 3L * 1024 * 1024 * 1024
    }
}
