package ir.alita.core.platform

import android.app.ActivityManager
import android.content.Context
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import javax.inject.Inject
import kotlin.coroutines.resume

enum class CapabilityStatus(val label: String) {
    SUPPORTED("پشتیبانی می‌شود"),
    NOT_SUPPORTED("پشتیبانی نمی‌شود"),
    /** Not supported natively; Alita's own bundled engine will be used. */
    USING_BUILT_IN("استفاده از موتور داخلی آلیتا"),
    UNKNOWN("نامشخص"),
}

data class Capability(val title: String, val status: CapabilityStatus, val detail: String)

data class DeviceReport(
    val capabilities: List<Capability>,
    val androidVersion: String,
    val sdkInt: Int,
    val abis: List<String>,
    val totalRamMb: Long,
    val manufacturer: String,
    val model: String,
)

/**
 * Real, on-device capability probing (no guessing). Results are informational: Alita ships its
 * own offline engines and never depends on the platform STT/TTS.
 */
class DeviceCapabilityChecker @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    suspend fun check(): DeviceReport = withContext(Dispatchers.Default) {
        val caps = listOf(
            checkOnDeviceRecognition(),
            checkPersianTts(),
            effect("حذف نویز سخت‌افزاری", NoiseSuppressor.isAvailable()),
            effect("حذف اکو سخت‌افزاری", AcousticEchoCanceler.isAvailable()),
            effect("تقویت خودکار صدا (AGC)", AutomaticGainControl.isAvailable()),
            checkAbi(),
        )
        val mem = ActivityManager.MemoryInfo()
        (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(mem)
        DeviceReport(
            capabilities = caps,
            androidVersion = Build.VERSION.RELEASE,
            sdkInt = Build.VERSION.SDK_INT,
            abis = Build.SUPPORTED_ABIS.toList(),
            totalRamMb = mem.totalMem / (1024 * 1024),
            manufacturer = Build.MANUFACTURER,
            model = Build.MODEL,
        )
    }

    private fun effect(title: String, available: Boolean) = Capability(
        title,
        if (available) CapabilityStatus.SUPPORTED else CapabilityStatus.USING_BUILT_IN,
        if (available) "از پردازش سخت‌افزاری دستگاه استفاده می‌شود." else "پردازش نرم‌افزاری آلیتا جایگزین می‌شود.",
    )

    private fun checkOnDeviceRecognition(): Capability {
        val title = "تشخیص گفتار آفلاین دستگاه"
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return Capability(title, CapabilityStatus.USING_BUILT_IN, "اندروید این نسخه API بررسی ندارد؛ موتور آفلاین آلیتا استفاده می‌شود.")
        }
        val available = SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        return Capability(
            title,
            if (available) CapabilityStatus.SUPPORTED else CapabilityStatus.USING_BUILT_IN,
            if (available) {
                "موتور روی دستگاه وجود دارد (پشتیبانی فارسی آن تضمین نیست). آلیتا از موتور خودش استفاده می‌کند."
            } else {
                "موتور روی دستگاه وجود ندارد؛ موتور آفلاین آلیتا استفاده می‌شود."
            },
        )
    }

    private suspend fun checkPersianTts(): Capability {
        val title = "صدای فارسی آفلاین دستگاه"
        val result = withTimeoutOrNull(5_000) { probeTts() }
        return when (result) {
            null -> Capability(title, CapabilityStatus.UNKNOWN, "موتور TTS دستگاه پاسخ نداد.")
            true -> Capability(title, CapabilityStatus.SUPPORTED, "صدای فارسی بدون نیاز به اینترنت روی دستگاه موجود است.")
            false -> Capability(title, CapabilityStatus.USING_BUILT_IN, "صدای فارسی آفلاین یافت نشد؛ موتور صوتی آلیتا استفاده می‌شود.")
        }
    }

    private suspend fun probeTts(): Boolean = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            var tts: TextToSpeech? = null
            tts = TextToSpeech(context) { status ->
                val engine = tts
                val ok = status == TextToSpeech.SUCCESS && engine != null && runCatching {
                    engine.voices.orEmpty().any { v ->
                        v.locale.language == "fa" && !v.isNetworkConnectionRequired &&
                            TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in v.features.orEmpty()
                    } || engine.isLanguageAvailable(Locale("fa", "IR")) >= TextToSpeech.LANG_AVAILABLE &&
                        engine.voices.isNullOrEmpty()
                }.getOrDefault(false)
                engine?.shutdown()
                if (cont.isActive) cont.resume(ok)
            }
            cont.invokeOnCancellation { tts?.shutdown() }
        }
    }

    private fun checkAbi(): Capability {
        val arm64 = "arm64-v8a" in Build.SUPPORTED_ABIS
        return Capability(
            "پردازنده ۶۴ بیتی (arm64)",
            if (arm64) CapabilityStatus.SUPPORTED else CapabilityStatus.NOT_SUPPORTED,
            if (arm64) "موتورهای بومی با بهترین سرعت اجرا می‌شوند." else "موتورهای صوتی ممکن است کند باشند.",
        )
    }
}
