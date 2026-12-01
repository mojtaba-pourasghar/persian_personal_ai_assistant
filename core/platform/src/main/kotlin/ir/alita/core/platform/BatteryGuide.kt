package ir.alita.core.platform

import android.os.Build

data class BatteryGuide(val brand: String, val steps: List<String>)

/** Manufacturer-specific instructions so the OS does not kill the listening service. */
object BatteryGuides {
    fun forThisDevice(): BatteryGuide = forManufacturer(Build.MANUFACTURER)

    fun forManufacturer(manufacturer: String): BatteryGuide = when (manufacturer.lowercase()) {
        "xiaomi", "redmi", "poco" -> BatteryGuide(
            "شیائومی",
            listOf(
                "تنظیمات ← برنامه‌ها ← مدیریت برنامه‌ها ← آلیتا",
                "«ذخیره باتری» را روی «بدون محدودیت» بگذارید.",
                "«شروع خودکار» (Autostart) را روشن کنید.",
                "در صفحه برنامه‌های اخیر، آلیتا را قفل کنید.",
            ),
        )
        "samsung" -> BatteryGuide(
            "سامسونگ",
            listOf(
                "تنظیمات ← برنامه‌ها ← آلیتا ← باتری",
                "گزینه «بدون محدودیت» را انتخاب کنید.",
                "تنظیمات ← مراقبت از دستگاه ← باتری ← محدودیت‌های پس‌زمینه: آلیتا را از «برنامه‌های در خواب» خارج کنید.",
            ),
        )
        "huawei", "honor" -> BatteryGuide(
            "هواوی / آنر",
            listOf(
                "تنظیمات ← باتری ← راه‌اندازی برنامه",
                "مدیریت خودکار آلیتا را خاموش و هر سه گزینه دستی را روشن کنید.",
            ),
        )
        "oppo", "realme", "oneplus" -> BatteryGuide(
            "اوپو / ریلمی / وان‌پلاس",
            listOf(
                "تنظیمات ← باتری ← مصرف باتری برنامه‌ها ← آلیتا",
                "«اجازه فعالیت در پس‌زمینه» و «شروع خودکار» را روشن کنید.",
            ),
        )
        else -> BatteryGuide(
            manufacturer.ifBlank { "اندروید" },
            listOf(
                "دکمه زیر را بزنید و اجازه «نادیده گرفتن بهینه‌سازی باتری» را به آلیتا بدهید.",
                "در صورت وجود، گزینه «بدون محدودیت» را برای باتری آلیتا انتخاب کنید.",
            ),
        )
    }
}
