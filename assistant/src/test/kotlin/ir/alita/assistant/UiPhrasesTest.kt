package ir.alita.assistant

import ir.alita.core.common.PersianTextNormalizer
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Every sentence Alita says by itself must be in the phrase list the voice studio records. */
class UiPhrasesTest {
    @Test fun everyUiPhraseIsInPhrasesJson() {
        val json = File("../tools/avasho/phrases.json").readText()
        val recorded = Regex("\"text\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"").findAll(json)
            .map { PersianTextNormalizer.matchKey(it.groupValues[1]) }.toSet()
        for (p in UiPhrase.entries) {
            assertTrue("«${p.text}» is missing from tools/avasho/phrases.json", PersianTextNormalizer.matchKey(p.text) in recorded)
        }
    }
}
