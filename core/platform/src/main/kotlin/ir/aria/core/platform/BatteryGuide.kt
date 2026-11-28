package ir.aria.core.platform

import android.os.Build

data class BatteryGuide(val brand: String, val steps: List<String>)

/** Manufacturer-specific instructions so the OS does not kill the listening service. */
object BatteryGuides {
    fun forThisDevice(): BatteryGuide = forManufacturer(Build.MANUFACTURER)

    fun forManufacturer(manufacturer: String): BatteryGuide = when (manufacturer.lowercase()) {
        "xiaomi", "redmi", "poco" -> BatteryGuide(
            "شیائومی",
            listOf(
                "تنظیمات ← برنامه‌ها ← مدیریت برنامه‌ها ← آریا",
                "«ذخیره باتری» را روی «بدون محدودیت» بگذارید.",
                "«شروع خودکار» (Autostart) را روشن کنید.",
                "در صفحه برنامه‌های اخیر، آریا را قفل کنید.",
            ),
        )
        "samsung" -> BatteryGuide(
            "سامسونگ",
            listOf(
                "تنظیمات ← برنامه‌ها ← آریا ← باتری",
                "گزینه «بدون محدودیت» را انتخاب کنید.",
                "تنظیمات ← مراقبت از دستگاه ← باتری ← محدودیت‌های پس‌زمینه: آریا را از «برنامه‌های در خواب» خارج کنید.",
            ),
        )
        "huawei", "honor" -> BatteryGuide(
            "هواوی / آنر",
            listOf(
                "تنظیمات ← باتری ← راه‌اندازی برنامه",
                "مدیریت خودکار آریا را خاموش و هر سه گزینه دستی را روشن کنید.",
            ),
        )
        "oppo", "realme", "oneplus" -> BatteryGuide(
            "اوپو / ریلمی / وان‌پلاس",
            listOf(
                "تنظیمات ← باتری ← مصرف باتری برنامه‌ها ← آریا",
                "«اجازه فعالیت در پس‌زمینه» و «شروع خودکار» را روشن کنید.",
            ),
        )
        else -> BatteryGuide(
            manufacturer.ifBlank { "اندروید" },
            listOf(
                "دکمه زیر را بزنید و اجازه «نادیده گرفتن بهینه‌سازی باتری» را به آریا بدهید.",
                "در صورت وجود، گزینه «بدون محدودیت» را برای باتری آریا انتخاب کنید.",
            ),
        )
    }
}
