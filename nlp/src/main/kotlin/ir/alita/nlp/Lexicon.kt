package ir.alita.nlp

/** Built-in domain vocabulary. User-specific vocabulary comes from the learning engine. */
object Lexicon {
    /** Persian spoken app names → Latin keywords matched against app labels / package names. */
    val APP_NAMES: Map<String, List<String>> = mapOf(
        "تلگرام" to listOf("telegram"), "تلگرم" to listOf("telegram"),
        "واتساپ" to listOf("whatsapp"), "واتس اپ" to listOf("whatsapp"), "واتس آپ" to listOf("whatsapp"), "واتس‌اپ" to listOf("whatsapp"),
        "اینستاگرام" to listOf("instagram"), "اینستا" to listOf("instagram"),
        "کروم" to listOf("chrome"), "گوگل کروم" to listOf("chrome"), "فایرفاکس" to listOf("firefox"),
        "یوتیوب" to listOf("youtube"), "جیمیل" to listOf("gmail"), "ایمیل" to listOf("gmail", "email", "mail"),
        "نقشه" to listOf("maps", "map", "neshan", "balad"), "گوگل مپ" to listOf("maps"), "مپ" to listOf("maps"),
        "نشان" to listOf("neshan"), "بلد" to listOf("balad"),
        "دوربین" to listOf("camera"), "گالری" to listOf("gallery", "photos"), "عکسها" to listOf("gallery", "photos"),
        "تنظیمات" to listOf("settings"), "ماشین حساب" to listOf("calculator"), "ماشینحساب" to listOf("calculator"),
        "ساعت" to listOf("clock"), "تقویم" to listOf("calendar"), "مخاطبین" to listOf("contacts"),
        "تلفن" to listOf("phone", "dialer"), "شمارهگیر" to listOf("dialer", "phone"),
        "پیامک" to listOf("messages", "messaging", "sms"), "پیامکها" to listOf("messages", "messaging", "sms"),
        "فایل منیجر" to listOf("files", "file manager"), "فایلها" to listOf("files", "file manager"),
        "بله" to listOf("bale"), "ایتا" to listOf("eitaa"), "روبیکا" to listOf("rubika"), "سروش" to listOf("soroush"),
        "دیوار" to listOf("divar"), "اسنپ" to listOf("snapp"), "تپسی" to listOf("tapsi"), "دیجی کالا" to listOf("digikala"),
        "دیجیکالا" to listOf("digikala"), "بازار" to listOf("bazaar", "cafebazaar"), "مایکت" to listOf("myket"),
        "اسپاتیفای" to listOf("spotify"), "توییتر" to listOf("twitter", "x"), "ضبط صدا" to listOf("recorder", "voice recorder"),
        "یادداشت" to listOf("notes", "keep"), "پلی استور" to listOf("play store"), "موزیک" to listOf("music"),
    )

    /** Generic reference to the browser (resolved to the user's default/preferred browser). */
    val BROWSER_WORDS = setOf("مرورگر", "بروزر", "browser", "اینترنت")

    const val BROWSER = "@browser"

    val SITES: Map<String, String> = mapOf(
        "گوگل" to "https://www.google.com", "یوتیوب" to "https://www.youtube.com",
        "ویکیپدیا" to "https://fa.wikipedia.org", "ویکی پدیا" to "https://fa.wikipedia.org",
        "دیجیکالا" to "https://www.digikala.com", "دیجی کالا" to "https://www.digikala.com",
        "دیوار" to "https://divar.ir", "گیتهاب" to "https://github.com", "جیمیل" to "https://mail.google.com",
        "آپارات" to "https://www.aparat.com", "اپارات" to "https://www.aparat.com",
    )

    val SEARCH_ENGINES: Map<String, String> = mapOf(
        "گوگل" to "https://www.google.com/search?q=",
        "یوتیوب" to "https://www.youtube.com/results?search_query=",
        "ویکیپدیا" to "https://fa.wikipedia.org/w/index.php?search=",
        "آپارات" to "https://www.aparat.com/search/",
    )

    /** Spoken settings pages → Android Settings action. */
    val SETTINGS_PAGES: Map<String, String> = mapOf(
        "وای فای" to "android.settings.WIFI_SETTINGS", "وایفای" to "android.settings.WIFI_SETTINGS", "wifi" to "android.settings.WIFI_SETTINGS",
        "بلوتوث" to "android.settings.BLUETOOTH_SETTINGS", "بلوتوت" to "android.settings.BLUETOOTH_SETTINGS",
        "صفحه نمایش" to "android.settings.DISPLAY_SETTINGS", "نمایش" to "android.settings.DISPLAY_SETTINGS", "روشنایی" to "android.settings.DISPLAY_SETTINGS",
        "صدا" to "android.settings.SOUND_SETTINGS", "باتری" to "android.intent.action.POWER_USAGE_SUMMARY",
        "مکان" to "android.settings.LOCATION_SOURCE_SETTINGS", "لوکیشن" to "android.settings.LOCATION_SOURCE_SETTINGS", "جی پی اس" to "android.settings.LOCATION_SOURCE_SETTINGS",
        "برنامهها" to "android.settings.APPLICATION_SETTINGS", "حافظه" to "android.settings.INTERNAL_STORAGE_SETTINGS",
        "اینترنت" to "android.settings.DATA_ROAMING_SETTINGS", "دیتا" to "android.settings.DATA_ROAMING_SETTINGS",
        "حالت پرواز" to "android.settings.AIRPLANE_MODE_SETTINGS", "زبان" to "android.settings.LOCALE_SETTINGS",
        "تاریخ" to "android.settings.DATE_SETTINGS", "امنیت" to "android.settings.SECURITY_SETTINGS",
        "دسترسی پذیری" to "android.settings.ACCESSIBILITY_SETTINGS", "دسترسیپذیری" to "android.settings.ACCESSIBILITY_SETTINGS",
        "اعلانها" to "android.settings.NOTIFICATION_SETTINGS",
    )

    val FILE_KINDS: Map<String, String> = mapOf(
        "عکس" to "image", "عکسها" to "image", "تصویر" to "image", "تصاویر" to "image",
        "فیلم" to "video", "فیلمها" to "video", "ویدیو" to "video", "ویدیوها" to "video", "ویدئو" to "video",
        "آهنگ" to "audio", "آهنگها" to "audio", "موزیک" to "audio", "صدا" to "audio", "ویس" to "audio",
        "سند" to "document", "اسناد" to "document", "پی دی اف" to "document", "pdf" to "document",
        "دانلود" to "download", "دانلودها" to "download", "فایل" to "any", "فایلها" to "any",
    )
}
