package ir.alita.engines.models

import org.json.JSONObject

enum class ModelKind(val label: String) {
    STT("تشخیص گفتار فارسی"),
    WHISPER("تشخیص گفتار در محیط شلوغ (Whisper)"),
    SPEAKER("تشخیص هویت گوینده"),
    VAD("تشخیص گفتار (VAD)"),
    TTS("صدای فارسی"),
    LEXICON("واژه‌نامه تلفظ"),
}

/** One entry of the server's `manifest.json`. */
data class ModelSpec(
    val id: String,
    val kind: ModelKind,
    val name: String,
    val version: String,
    val file: String,
    val sha256: String,
    val size: Long,
    /** "zip" (extracted to a folder), "gz" (single gzip file) or "file". */
    val format: String,
    val required: Boolean,
    val license: String,
    val options: Map<String, String>,
)

data class ModelManifest(val schema: Int, val models: List<ModelSpec>) {
    companion object {
        fun parse(json: String): ModelManifest {
            val root = JSONObject(json)
            val schema = root.optInt("schema", 1)
            require(schema == 1) { "نسخه فهرست مدل‌ها پشتیبانی نمی‌شود ($schema)." }
            val arr = root.getJSONArray("models")
            val models = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val opts = o.optJSONObject("options")
                ModelSpec(
                    id = o.getString("id").also { require(Regex("[a-z0-9._-]{1,64}").matches(it)) { "شناسه مدل نامعتبر: $it" } },
                    kind = ModelKind.valueOf(o.getString("kind").uppercase()),
                    name = o.optString("name", o.getString("id")),
                    version = o.getString("version"),
                    file = o.getString("file").also { require(!it.contains("..")) { "مسیر فایل نامعتبر" } },
                    sha256 = o.getString("sha256").lowercase().also { require(Regex("[0-9a-f]{64}").matches(it)) { "sha256 نامعتبر برای ${o.getString("id")}" } },
                    size = o.getLong("size"),
                    format = o.optString("format", "file"),
                    required = o.optBoolean("required", false),
                    license = o.optString("license", ""),
                    options = opts?.keys()?.asSequence()?.associateWith { opts.getString(it) } ?: emptyMap(),
                )
            }
            return ModelManifest(schema, models)
        }
    }
}
