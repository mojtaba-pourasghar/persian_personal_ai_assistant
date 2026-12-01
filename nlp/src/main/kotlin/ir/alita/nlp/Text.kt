package ir.alita.nlp

import ir.alita.core.common.PersianTextNormalizer

/** Canonical text helpers. All NLP matching is done on [key] form (see PersianTextNormalizer.matchKey). */
object Text {
    fun key(s: String): String = PersianTextNormalizer.matchKey(s)

    fun tokens(key: String): List<String> = key.split(' ').filter { it.isNotEmpty() }

    /** Words that never carry entity meaning on their own. */
    val STOPWORDS = setOf(
        "رو", "را", "به", "برای", "با", "از", "در", "تو", "توی", "داخل", "که", "و", "یه", "یک", "این", "اون", "آن",
        "اول", "من", "منو", "مرا", "لطفا", "لطفاً", "آلیتا", "الیتا", "علیتا", "سلام", "هم", "رو،", "بهم", "برام", "واسه", "واسم", "دیگه", "الان",
        "میشه", "می‌شه", "میتونی", "بی‌زحمت", "بیزحمت", "یکم", "کمی", "همه", "همهٔ", "ها", "های", "چی", "چه", "کی", "کجا",
        "برنامه", "اپ", "اپلیکیشن", "نرم‌افزار", "نرمافزار", "صفحه", "قسمت", "بخش",
    )

    /** Action verb fragments (key form). Used for clause splitting and slot boundaries. */
    val VERB_MARKERS = listOf(
        "باز کن", "بازکن", "باز کنی", "اجرا کن", "بیار", "بالا بیار", "راه بنداز", "برو", "ببند", "بخون", "بخوان", "بگو", "بنویس",
        "بفرست", "بفرس", "ارسال کن", "پیام بده", "زنگ بزن", "تماس بگیر", "جستجو کن", "سرچ کن", "بگرد", "پیدا کن", "حذف کن",
        "پاک کن", "کم کن", "زیاد کن", "قطع کن", "پخش کن", "برگرد", "نشون بده", "نشان بده", "روشن کن", "خاموش کن", "بذار", "بزن",
    )

    private val verbRx = Regex(VERB_MARKERS.joinToString("|") { Regex.escape(it) })

    fun hasVerb(key: String): Boolean = verbRx.containsMatchIn(key)
}
