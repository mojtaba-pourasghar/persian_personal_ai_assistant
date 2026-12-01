package ir.alita.core.common

import org.junit.Assert.assertEquals
import org.junit.Test

class PersianNumbersTest {
    @Test fun digits() {
        assertEquals("۱۲۳۴", PersianNumbers.toPersianDigits("1234"))
        assertEquals("1234", PersianNumbers.toLatinDigits("۱۲۳۴"))
    }

    @Test fun words() {
        assertEquals("صفر", PersianNumbers.toWords(0))
        assertEquals("سه", PersianNumbers.toWords(3))
        assertEquals("نوزده", PersianNumbers.toWords(19))
        assertEquals("بیست و یک", PersianNumbers.toWords(21))
        assertEquals("صد و پنج", PersianNumbers.toWords(105))
        assertEquals("هزار و چهارصد و پنج", PersianNumbers.toWords(1405))
        assertEquals("دو هزار و بیست و شش", PersianNumbers.toWords(2026))
        assertEquals("یک میلیون و دویست هزار", PersianNumbers.toWords(1_200_000))
    }
}
