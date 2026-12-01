package ir.alita.core.common

import org.junit.Assert.assertEquals
import org.junit.Test

class PersianTextNormalizerTest {
    private val zwnj = PersianTextNormalizer.ZWNJ

    @Test fun arabicLettersAreUnified() {
        assertEquals("کتاب یک", PersianTextNormalizer.normalize("كتاب يك"))
    }

    @Test fun digitsBecomeLatin() {
        assertEquals("ساعت 10:30", PersianTextNormalizer.normalize("ساعت ۱۰:۳۰"))
        assertEquals("123", PersianTextNormalizer.normalize("١٢٣"))
    }

    @Test fun diacriticsAndTatweelRemoved() {
        assertEquals("سلام", PersianTextNormalizer.normalize("سَلامـــ"))
    }

    @Test fun miPrefixGetsZwnj() {
        assertEquals("می${zwnj}خوام برم", PersianTextNormalizer.normalize("می  خوام   برم"))
        assertEquals("نمی${zwnj}دونم", PersianTextNormalizer.normalize("نمی دونم"))
    }

    @Test fun matchKeyIgnoresSpacingVariants() {
        val a = PersianTextNormalizer.matchKey("می‌خوام تلگرام رو باز کنی!")
        val b = PersianTextNormalizer.matchKey("میخوام  تلگرام رو باز کنی")
        val c = PersianTextNormalizer.matchKey("مي خوام تلگرام رو باز كني؟")
        assertEquals(a, b)
        assertEquals(a, c)
    }
}
