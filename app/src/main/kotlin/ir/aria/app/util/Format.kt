package ir.aria.app.util

import ir.aria.core.common.JalaliDate
import ir.aria.core.common.PersianNumbers
import java.time.Instant
import java.time.ZoneId

fun Long.toJalaliDate(): String = JalaliDate.fromEpochMillis(this).formatNumeric()

fun Long.toJalaliDateTime(): String {
    val t = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault())
    val time = PersianNumbers.toPersianDigits("%02d:%02d".format(t.hour, t.minute))
    return "${toJalaliDate()} - $time"
}

fun Int.fa(): String = PersianNumbers.format(this)
fun Long.fa(): String = PersianNumbers.format(this)
