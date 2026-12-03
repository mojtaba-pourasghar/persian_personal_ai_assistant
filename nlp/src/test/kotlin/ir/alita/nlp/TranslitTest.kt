package ir.alita.nlp

import ir.alita.core.domain.nlp.ContactEntry
import ir.alita.core.domain.nlp.KnowledgeSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslitTest {
    @Test
    fun persianMatchesFinglish() {
        assertTrue(Translit.sameName("الهام", "Elham"))
        assertTrue(Translit.sameName("مریم", "Maryam"))
        assertTrue(Translit.sameName("فاطمه", "Fateme"))
        assertTrue(Translit.sameName("فاطمه", "Fatemeh"))
        assertTrue(Translit.sameName("خسرو", "Khosro"))
        assertTrue(Translit.sameName("محمد", "Mohamad"))
        assertTrue(Translit.sameName("الحام", "الهام")) // recognizer spelling variant
        assertFalse(Translit.sameName("الهام", "Maryam"))
        assertFalse(Translit.sameName("پیام", "Payam")) // command word, not a name
    }

    @Test
    fun callResolvesFinglishContact() {
        val kb = KnowledgeSnapshot(contacts = listOf(ContactEntry("1", "Elham"), ContactEntry("2", "Payam Rezaei"), ContactEntry("3", "مادر")))
        val r = PersianNlpEngine().parseText("به الهام زنگ بزن", ir.alita.core.domain.nlp.DialogueContext(), kb)
        assertTrue(r.toString(), r.toString().contains("target=1"))
        val m = PersianNlpEngine().parseText("به الهام پیام بده بگو دوست دارم", ir.alita.core.domain.nlp.DialogueContext(), kb)
        assertTrue(m.toString(), m.toString().contains("target=1"))
        assertEquals("lhm", Translit.skeleton("Elham"))
    }
}
