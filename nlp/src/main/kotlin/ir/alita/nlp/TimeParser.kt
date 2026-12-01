package ir.alita.nlp

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Persian colloquial date/time expressions:
 *  امروز، فردا، پس‌فردا، دیروز، شنبه…جمعه، «ساعت ۸ صبح»، «هشت و نیم شب»، «یه ربع به نه»،
 *  «ده دقیقه دیگه»، «نیم ساعت دیگه»، «دو ساعت بعد».
 */
object TimeParser {
    data class Result(val dateTime: ZonedDateTime, val hasTime: Boolean, val hasDate: Boolean, val raw: String)

    private val weekdays = mapOf(
        "شنبه" to DayOfWeek.SATURDAY, "یکشنبه" to DayOfWeek.SUNDAY, "دوشنبه" to DayOfWeek.MONDAY,
        "سهشنبه" to DayOfWeek.TUESDAY, "سه شنبه" to DayOfWeek.TUESDAY, "چهارشنبه" to DayOfWeek.WEDNESDAY,
        "پنجشنبه" to DayOfWeek.THURSDAY, "پنج شنبه" to DayOfWeek.THURSDAY, "جمعه" to DayOfWeek.FRIDAY,
    )

    fun dayOffset(key: String): Int? = when {
        Regex("(^| )پس ?فردا( |$)").containsMatchIn(key) -> 2
        Regex("(^| )فردا( |$)").containsMatchIn(key) -> 1
        Regex("(^| )دیروز( |$)").containsMatchIn(key) -> -1
        Regex("(^| )(امروز|امشب|الان)( |$)").containsMatchIn(key) -> 0
        else -> null
    }

    fun parse(key: String, nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Result? {
        val now = Instant.ofEpochMilli(nowMillis).atZone(zone)
        val tokens = Text.tokens(key)

        // Relative: «N دقیقه/ساعت دیگه|بعد»
        Regex("(.+?) (دقیقه|ساعت) (دیگه|دیگر|بعد)").find(key)?.let { m ->
            val words = Text.tokens(m.groupValues[1])
            val amount = when {
                words.lastOrNull() == "نیم" -> null
                else -> (words.indices).firstNotNullOfOrNull { i -> Numbers.parseAt(words, i)?.takeIf { i + it.second == words.size }?.first }
            }
            val minutes = when {
                m.groupValues[1].endsWith("نیم") && m.groupValues[2] == "ساعت" -> 30L
                m.groupValues[1].endsWith("یه ربع") || m.groupValues[1].endsWith("یک ربع") -> 15L
                amount != null -> if (m.groupValues[2] == "ساعت") amount * 60L else amount.toLong()
                else -> null
            }
            if (minutes != null) return Result(now.plusMinutes(minutes), hasTime = true, hasDate = false, raw = m.value)
        }

        var date: LocalDate = now.toLocalDate()
        var hasDate = false
        dayOffset(key)?.let { date = date.plusDays(it.toLong()); hasDate = true }
        if (!hasDate) {
            for ((name, dow) in weekdays.entries.sortedByDescending { it.key.length }) {
                if (Regex("(^| )$name( |$)").containsMatchIn(key)) {
                    var d = now.toLocalDate()
                    do { d = d.plusDays(1) } while (d.dayOfWeek != dow)
                    date = d; hasDate = true
                    break
                }
            }
        }

        // Clock time
        var time: LocalTime? = null
        val idx = tokens.indexOf("ساعت")
        val start = if (idx >= 0) idx + 1 else tokens.indexOfFirst { Numbers.isNumberWord(it) && it != "یه" && it != "یک" }
        if (start in tokens.indices) {
            // «یه ربع به نه»
            val quarterTo = Regex("(یه|یک) ربع به (\\S+)").find(key)
            if (quarterTo != null) {
                Numbers.parseAt(Text.tokens(quarterTo.groupValues[2]), 0)?.let { (h, _) -> time = LocalTime.of((h - 1 + 24) % 24, 45) }
            } else {
                Numbers.parseAt(tokens, start)?.let { (h, used) ->
                    var minute = 0
                    val rest = tokens.drop(start + used)
                    if (rest.size >= 2 && rest[0] == "و") {
                        when (rest[1]) {
                            "نیم" -> minute = 30
                            "ربع" -> minute = 15
                            else -> Numbers.parseAt(rest, 1)?.let { (m, _) -> if (m in 0..59) minute = m }
                        }
                    } else if (rest.isNotEmpty() && rest[0].contains(':')) {
                        rest[0].split(':').getOrNull(1)?.toIntOrNull()?.let { minute = it }
                    }
                    if (h in 0..24) time = LocalTime.of(h % 24, minute)
                }
            }
            Regex("(\\d{1,2}):(\\d{2})").find(key)?.let { m ->
                time = LocalTime.of(m.groupValues[1].toInt() % 24, m.groupValues[2].toInt().coerceIn(0, 59))
            }
        }
        time?.let { t ->
            val pm = Regex("(عصر|شب|بعد ?از ?ظهر|بعدازظهر|غروب)").containsMatchIn(key)
            val am = Regex("(صبح|بامداد)").containsMatchIn(key)
            var h = t.hour
            if (pm && h < 12) h += 12
            if (Regex("ظهر").containsMatchIn(key) && !pm && h < 6) h += 12
            if (!am && !pm && h in 1..6) h += 12 // «ساعت ۵» spoken casually usually means 17:00
            time = LocalTime.of(h % 24, t.minute)
        }

        if (time == null && !hasDate) return null
        var dt = date.atTime(time ?: LocalTime.of(9, 0)).atZone(zone)
        if (!hasDate && time != null && dt.isBefore(now)) dt = dt.plusDays(1)
        return Result(dt, hasTime = time != null, hasDate = hasDate, raw = key)
    }
}
