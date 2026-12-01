package ir.alita.nlp

import ir.alita.core.domain.nlp.Intent
import kotlin.math.exp
import kotlin.math.ln

/**
 * Multinomial Naive Bayes over character 3-grams and word unigrams. Used as a fallback when
 * no rule matches, and it learns online from utterances the user confirmed (stored as
 * intent aliases). Tiny, deterministic and fully on-device.
 */
class NaiveBayesIntentClassifier {
    private val counts = HashMap<Intent, HashMap<String, Int>>()
    private val totals = HashMap<Intent, Int>()
    private val docs = HashMap<Intent, Int>()
    private val vocab = HashSet<String>()

    fun features(key: String): List<String> {
        val padded = " $key "
        val grams = (0..padded.length - 3).map { "c:" + padded.substring(it, it + 3) }
        return grams + Text.tokens(key).map { "w:$it" }
    }

    fun train(key: String, intent: Intent) {
        docs[intent] = (docs[intent] ?: 0) + 1
        val m = counts.getOrPut(intent) { HashMap() }
        for (f in features(key)) {
            m[f] = (m[f] ?: 0) + 1
            totals[intent] = (totals[intent] ?: 0) + 1
            vocab += f
        }
    }

    data class Prediction(val intent: Intent, val probability: Double)

    fun predict(key: String): Prediction? {
        if (docs.isEmpty()) return null
        val feats = features(key)
        val totalDocs = docs.values.sum().toDouble()
        val v = vocab.size.toDouble()
        val logs = docs.keys.associateWith { intent ->
            val m = counts[intent] ?: emptyMap()
            val total = (totals[intent] ?: 0).toDouble()
            ln(docs.getValue(intent) / totalDocs) + feats.sumOf { f -> ln(((m[f] ?: 0) + 1.0) / (total + v)) }
        }
        val max = logs.values.max()
        val z = logs.values.sumOf { exp(it - max) }
        val best = logs.maxBy { it.value }
        return Prediction(best.key, exp(best.value - max) / z)
    }

    companion object {
        /** Seed examples (colloquial Tehran Persian). */
        val SEED: List<Pair<String, Intent>> = listOf(
            "تلگرام رو باز کن" to Intent.OPEN, "اینستا رو بیار بالا" to Intent.OPEN, "برنامه دوربین رو اجرا کن" to Intent.OPEN,
            "میخوام برم توی تنظیمات" to Intent.NAVIGATE, "برو توی چت علی" to Intent.NAVIGATE,
            "اون برنامه رو ببند" to Intent.CLOSE, "از تلگرام بیا بیرون" to Intent.CLOSE,
            "پیامهای جدیدم رو بخون" to Intent.READ, "آخرین پیام علی چی بود" to Intent.READ, "چه خبر از پیامها" to Intent.READ,
            "یادآوریهای امروز رو بگو" to Intent.READ, "اعلانها رو بخون" to Intent.READ,
            "بهش بگو فردا تماس میگیرم" to Intent.SEND, "به مامان پیام بده که دیر میام" to Intent.SEND,
            "برای رضا بنویس رسیدم" to Intent.SEND,
            "فایلهای امروز رو پیدا کن" to Intent.SEARCH, "دنبال آموزش کاتلین بگرد" to Intent.SEARCH, "توی گوگل سرچ کن" to Intent.SEARCH,
            "به بابا زنگ بزن" to Intent.CALL, "با علی تماس بگیر" to Intent.CALL,
            "صدای گوشی رو کم کن" to Intent.SET, "صدا رو زیاد کن" to Intent.SET, "گوشی رو بیصدا کن" to Intent.SET,
            "برگرد به صفحه قبل" to Intent.BACK, "برو عقب" to Intent.BACK, "برو صفحه اصلی" to Intent.HOME,
            "آهنگ رو قطع کن" to Intent.MEDIA, "آهنگ بعدی" to Intent.MEDIA,
            "این عکس رو پاک کن" to Intent.DELETE, "فایل رو حذف کن" to Intent.DELETE,
            "ساعت چنده" to Intent.INFO, "امروز چندمه" to Intent.INFO, "شارژ گوشی چقدره" to Intent.INFO,
        )

        fun seeded(): NaiveBayesIntentClassifier = NaiveBayesIntentClassifier().apply {
            SEED.forEach { (t, i) -> train(Text.key(t), i) }
        }
    }
}
