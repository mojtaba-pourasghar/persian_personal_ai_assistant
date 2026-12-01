package ir.alita.controller.skills

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.IntentSender
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import ir.alita.core.common.PersianNumbers
import ir.alita.core.domain.action.ActionType
import ir.alita.core.domain.action.PlannedStep
import ir.alita.core.domain.action.StepResult
import java.time.LocalDate
import java.time.ZoneId

/** Shows system consent UIs (delete confirmation, etc.) from a foreground activity. */
interface SystemConsent {
    suspend fun launch(sender: IntentSender): Boolean
}

/**
 * Finding media/download files with MediaStore and deleting them through the system's own
 * delete-confirmation dialog (Android 11+), so a file is never removed without the user seeing it.
 */
class FilesSkill(context: Context, private val consent: SystemConsent) : BaseSkill(context) {
    override val id = "files"
    override val displayName = "فایل‌ها"
    override val supportedActions = setOf(ActionType.FIND_FILES, ActionType.DELETE_FILE)

    data class Found(val uri: Uri, val name: String, val mime: String?)

    private fun hasPermission(kind: String): Boolean {
        val perms = if (Build.VERSION.SDK_INT >= 33) when (kind) {
            "image" -> listOf(Manifest.permission.READ_MEDIA_IMAGES)
            "video" -> listOf(Manifest.permission.READ_MEDIA_VIDEO)
            "audio" -> listOf(Manifest.permission.READ_MEDIA_AUDIO)
            else -> listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_AUDIO)
        } else listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        return perms.any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
    }

    fun query(kind: String, whenParam: String, name: String?): List<Found> {
        val zone = ZoneId.systemDefault()
        val since = when (whenParam) {
            "week" -> LocalDate.now(zone).minusDays(7)
            "recent" -> LocalDate.now(zone).minusDays(3)
            "any" -> null
            else -> LocalDate.now(zone).plusDays(whenParam.toLongOrNull() ?: 0)
        }?.atStartOfDay(zone)?.toEpochSecond()
        val until = whenParam.toLongOrNull()?.let { LocalDate.now(zone).plusDays(it + 1).atStartOfDay(zone).toEpochSecond() }
        val collection = when {
            kind == "image" -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            kind == "video" -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            kind == "audio" -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            kind == "download" && Build.VERSION.SDK_INT >= 29 -> MediaStore.Downloads.EXTERNAL_CONTENT_URI
            else -> MediaStore.Files.getContentUri("external")
        }
        val sel = mutableListOf<String>(); val args = mutableListOf<String>()
        since?.let { sel += "${MediaStore.MediaColumns.DATE_ADDED} >= ?"; args += it.toString() }
        until?.let { sel += "${MediaStore.MediaColumns.DATE_ADDED} < ?"; args += it.toString() }
        name?.let { sel += "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?"; args += "%$it%" }
        if (kind == "document") { sel += "${MediaStore.MediaColumns.MIME_TYPE} LIKE ?"; args += "application/%" }
        val out = mutableListOf<Found>()
        context.contentResolver.query(
            collection, arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.MIME_TYPE),
            sel.joinToString(" AND ").ifEmpty { null }, args.toTypedArray().ifEmpty { null }, "${MediaStore.MediaColumns.DATE_ADDED} DESC",
        )?.use { c ->
            while (c.moveToNext() && out.size < 200) out += Found(ContentUris.withAppendedId(collection, c.getLong(0)), c.getString(1) ?: "", c.getString(2))
        }
        return out
    }

    override suspend fun execute(step: PlannedStep): StepResult {
        val kind = step.params[PlannedStep.P_KIND] ?: "any"
        if (!hasPermission(kind)) return StepResult.Failed("برای جستجوی فایل‌ها، اجازه دسترسی به عکس‌ها و فایل‌ها را در صفحه مجوزهای آلیتا بدهید.")
        val files = query(kind, step.params[PlannedStep.P_WHEN] ?: "any", step.value)
        return when (step.action) {
            ActionType.FIND_FILES -> {
                if (files.isEmpty()) return StepResult.Success("فایلی پیدا نکردم.")
                val byType = files.groupBy { f ->
                    when {
                        f.mime?.startsWith("image") == true -> "عکس"
                        f.mime?.startsWith("video") == true -> "ویدیو"
                        f.mime?.startsWith("audio") == true -> "فایل صوتی"
                        else -> "فایل دیگر"
                    }
                }.map { (t, l) -> "${PersianNumbers.toWords(l.size.toLong())} $t" }
                val names = files.take(3).joinToString("، ") { it.name }
                StepResult.Success("${PersianNumbers.toWords(files.size.toLong())} فایل پیدا شد: ${byType.joinToString(" و ")}. جدیدترین‌ها: $names.")
            }
            ActionType.DELETE_FILE -> {
                if (files.isEmpty()) return StepResult.Success("فایلی برای حذف پیدا نکردم.")
                if (Build.VERSION.SDK_INT < 30) return StepResult.Failed("حذف فایل با تأیید سیستم فقط در اندروید ۱۱ و بالاتر پشتیبانی می‌شود.")
                val req = MediaStore.createDeleteRequest(context.contentResolver, files.take(50).map { it.uri })
                val ok = consent.launch(req.intentSender)
                if (!ok) return StepResult.Failed("حذف تأیید نشد.")
                val stillThere = files.take(50).count { f -> context.contentResolver.query(f.uri, arrayOf(MediaStore.MediaColumns._ID), null, null, null)?.use { it.count > 0 } == true }
                if (stillThere == 0) StepResult.Success("${PersianNumbers.toWords(minOf(files.size, 50).toLong())} فایل حذف شد.") else StepResult.Uncertain("$stillThere فایل هنوز وجود دارد.")
            }
            else -> unsupported(step.action)
        }
    }
}
