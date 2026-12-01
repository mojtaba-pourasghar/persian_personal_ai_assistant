package ir.alita.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class JalaliDateTest {
    @Test fun nowruz1403() {
        assertEquals(JalaliDate(1403, 1, 1), JalaliDate.from(LocalDate.of(2024, 3, 20)))
    }

    @Test fun nowruz1404() {
        assertEquals(JalaliDate(1404, 1, 1), JalaliDate.from(LocalDate.of(2025, 3, 21)))
    }

    @Test fun knownDate() {
        assertEquals(JalaliDate(1405, 9, 7), JalaliDate.from(LocalDate.of(2026, 11, 28)))
    }

    @Test fun roundTrip() {
        var d = LocalDate.of(2015, 1, 1)
        repeat(4000) {
            assertEquals(d, JalaliDate.from(d).toLocalDate())
            d = d.plusDays(1)
        }
    }

    @Test fun leapYears() {
        assertTrue(JalaliDate.isLeapYear(1403))
        assertFalse(JalaliDate.isLeapYear(1404))
        assertEquals(30, JalaliDate.monthLength(1403, 12))
        assertEquals(29, JalaliDate.monthLength(1404, 12))
    }

    @Test fun formatting() {
        assertEquals("۱۴۰۵/۰۹/۰۷", JalaliDate(1405, 9, 7).formatNumeric())
        assertEquals("۷ آذر ۱۴۰۵", JalaliDate(1405, 9, 7).formatLong())
    }
}
