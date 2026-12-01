package ir.alita.tts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TtsFrontendTest {
    private val g2p = PersianG2P()

    @Test fun numbersDatesTimes() {
        assertEquals("سه پیام جدید داری", TtsTextNormalizer.normalize("3 پیام جدید داری"))
        assertEquals("ساعت ده و نیم", TtsTextNormalizer.normalize("ساعت ۱۰:۳۰"))
        assertEquals("هفتم آذر هزار و چهارصد و پنج", TtsTextNormalizer.normalize("1405/09/07"))
        assertEquals("پنجاه درصد", TtsTextNormalizer.normalize("50%"))
        assertEquals("دو ممیز پنج", TtsTextNormalizer.normalize("2.5"))
        assertEquals("سوم", TtsTextNormalizer.ordinal(3)); assertEquals("بیست و سوم", TtsTextNormalizer.ordinal(23))
    }

    @Test fun diacritizedTextIsDeterministic() {
        assertEquals("ʔæli", g2p.phonemizeDiacritized("عَلی"))
        assertEquals("ketɒb", g2p.phonemizeDiacritized("کِتاب"))
        assertEquals("mohæmmæd", g2p.phonemizeDiacritized("مُحَمَّد"))
    }

    @Test fun personalDictionaryWins() {
        val p = PersianG2P(personal = mapOf("مهسا" to "mæhsɒ"))
        assertEquals("mæhsɒ", p.word("مهسا"))
        val q = PersianG2P(personal = mapOf("نیما" to "نیما"))
        assertEquals("nimɒ", q.word("نیما"))
    }

    @Test fun lexiconAndRules() {
        assertEquals("telegerɒm bɒz ʃod.", g2p.phonemize("تلگرام باز شد."))
        assertEquals("ʔæli ʔæhmædi", g2p.phonemize("علی احمدی"))
        val r = g2p.phonemize("خانه")
        assertTrue(r, r.endsWith("e"))
        // only symbols of the shared alphabet are produced
        val all = g2p.phonemize("منظورت علی احمدی هست؟ این عملیات نیاز به تأیید تو داره، دوستِ من.")
        assertTrue(all, all.all { it in PersianG2P.PHONEMES || it in " ,.?!" })
    }

    @Test fun syllableRepair() {
        assertEquals("hæstæm", g2p.repairSyllables("hstm"))
        assertEquals("kætɒb", g2p.repairSyllables("ktɒb"))
        val r = g2p.rules("درخت")
        assertTrue(r, !Regex("[^æeoɒiu]{3}").containsMatchIn(r) && !Regex("^[^æeoɒiu]{2}").containsMatchIn(r))
    }

    @Test fun piperEncoding() {
        val json = """{"audio":{"sample_rate":22050},"inference":{"noise_scale":0.667},"phoneme_id_map":{"_":[0],"^":[1],"$":[2]," ":[3],"æ":[4],"l":[5],"ʔ":[6],"i":[7]}}"""
        val map = PiperPhonemeEncoder.parseIdMap(json)
        assertEquals(listOf(6L), map["ʔ"])
        val e = PiperPhonemeEncoder(map).encode("ʔæli")
        assertEquals(listOf(1L, 0, 6, 0, 4, 0, 5, 0, 7, 0, 2), e.ids.toList())
        assertEquals(22050.0, PiperPhonemeEncoder.parseNumber(json, "sample_rate", 0.0), 0.0)
    }
}
