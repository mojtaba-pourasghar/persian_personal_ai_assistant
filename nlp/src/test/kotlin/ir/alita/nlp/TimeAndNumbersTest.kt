package ir.alita.nlp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class TimeAndNumbersTest {
    private val zone = ZoneId.of("Asia/Tehran")
    private val now = ZonedDateTime.of(2026, 11, 28, 10, 0, 0, 0, zone).toInstant().toEpochMilli()

    private fun parse(s: String) = TimeParser.parse(Text.key(s), now, zone)!!

    @Test fun numbers() {
        assertEquals(25, Numbers.parseAt(Text.tokens("بیست و پنج"), 0)!!.first)
        assertEquals(1405, Numbers.parseAt(Text.tokens("هزار و چهارصد و پنج"), 0)!!.first)
        assertEquals(8, Numbers.firstIn(Text.tokens(Text.key("ساعت ۸ صبح"))))
    }

    @Test fun tomorrowAtEightAm() {
        val r = parse("فردا ساعت ۸ صبح")
        assertEquals(29, r.dateTime.dayOfMonth); assertEquals(8, r.dateTime.hour)
    }

    @Test fun halfPastEightPm() {
        val r = parse("ساعت هشت و نیم شب")
        assertEquals(20, r.dateTime.hour); assertEquals(30, r.dateTime.minute)
    }

    @Test fun quarterToNine() {
        val r = parse("یه ربع به نه صبح")
        assertEquals(8, r.dateTime.hour); assertEquals(45, r.dateTime.minute)
    }

    @Test fun relative() {
        assertEquals(10, parse("ده دقیقه دیگه").dateTime.minute)
        assertEquals(10, parse("نیم ساعت دیگه").dateTime.hour); assertEquals(30, parse("نیم ساعت دیگه").dateTime.minute)
        assertEquals(12, parse("دو ساعت دیگه").dateTime.hour)
    }

    @Test fun weekday() {
        val r = parse("جمعه")
        assertEquals(java.time.DayOfWeek.FRIDAY, r.dateTime.dayOfWeek)
        assertTrue(r.dateTime.isAfter(ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(now), zone)))
    }

    @Test fun fuzzyPhonetic() {
        assertEquals(1f, Fuzzy.similarity("زهرا", "ذهرا"))
        assertTrue(Fuzzy.similarity("صالحی", "سالحی") == 1f)
        assertTrue(Fuzzy.similarity("احمدی", "محمدی") < 0.9f)
    }

    @Test fun morphology() {
        val a = Morphology.analyze("پیامشو")
        assertEquals("پیام", a.base); assertEquals(Morphology.Person.THIRD_SINGULAR, a.person); assertTrue(a.objectMarker)
    }

    @Test fun naiveBayesFallback() {
        val nb = NaiveBayesIntentClassifier.seeded()
        assertEquals(ir.alita.core.domain.nlp.Intent.CALL, nb.predict(Text.key("با مامان تماس بگیر"))!!.intent)
    }
}
