package ir.alita.assistant

import ir.alita.core.common.PersianNumbers

/** Persian natural-language responses (template based, with a «short replies» mode). */
object ResponseComposer {
    fun compose(report: ExecutionReport, short: Boolean): String {
        val o = report.outcomes
        if (o.isEmpty()) return "کاری برای انجام نبود."
        val failure = o.firstOrNull { it.status !in setOf(StepStatus.SUCCESS, StepStatus.SKIPPED) }
        if (failure == null) {
            if (short) return o.lastOrNull { !it.message.isNullOrBlank() }?.message?.takeIf { it.length < 60 } ?: "انجام شد."
            val messages = o.mapNotNull { it.message?.takeIf(String::isNotBlank) }
            return when {
                messages.isEmpty() -> "انجام شد."
                messages.size == 1 -> messages[0]
                else -> messages.joinToString(" ")
            }
        }
        val label = failure.step.action.label
        val done = o.count { it.status == StepStatus.SUCCESS }
        val prefix = if (done > 0 && !short) "${PersianNumbers.toWords(done.toLong())} مرحله انجام شد، اما " else ""
        return prefix + when (failure.status) {
            StepStatus.UNCERTAIN -> "مطمئن نیستم «$label» درست انجام شده باشد؛ لطفاً خودت بررسی کن." + (failure.message?.let { " ($it)" } ?: "")
            StepStatus.REJECTED -> failure.message ?: "این عملیات نیاز به تأیید تو داره."
            StepStatus.CANCELLED -> failure.message ?: "لغو شد."
            else -> "نتوانستم «$label» را انجام بدهم." + (failure.message?.let { " $it" } ?: "")
        }
    }

    fun count(n: Int, noun: String): String = "${PersianNumbers.toWords(n.toLong())} $noun"

    const val LISTENING = "بله، گوش می‌کنم."
    const val NOT_UNDERSTOOD = "متوجه نشدم. می‌شه دوباره بگی؟"
    const val OFFLINE = "این یکی رو خودم بلد نیستم و الان به سرورم وصل نیستم. وقتی اینترنت وصل شد دوباره بگو."
    const val OK = "باشه."
    const val LEARNED = "یاد گرفتم."
    const val NOT_SAVED = "باشه، ذخیره نکردم."
    const val NOTHING_TO_CONFIRM = "چیزی برای تأیید نیست."
    const val UNKNOWN_SPEAKER = "شما را نمی‌شناسم."
}
