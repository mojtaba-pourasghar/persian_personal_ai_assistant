package ir.alita.tts

import ir.alita.tts.PhraseIndex.Piece
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhraseIndexTest {
    // Keys exactly as produced by tools/avasho/make_phrase_pack.py (match_key)
    private val index = PhraseIndex.parse(
        "بله گوش میکنم\ta.mp3\nمیشه دوباره بگی\tb.mp3\nپیامها رو بخونم\tc.mp3\nتلگرام باز شد\td.mp3\n",
    )

    @Test fun keysMatchThePythonToolForRealPhrases() {
        assertEquals("a.mp3", index.lookup("بله، گوش می‌کنم."))
        assertEquals("c.mp3", index.lookup("پیام‌ها رو بخونم؟"))
        assertEquals("d.mp3", index.lookup("تلگرام باز شد."))
        assertNull(index.lookup("کروم باز شد."))
    }

    @Test fun wholeTextBeatsSplitting() {
        assertEquals(listOf(Piece.Clip("a.mp3")), index.plan("بله، گوش می‌کنم."))
    }

    @Test fun mixedReplyKeepsOrderAndFallsBackPerSentence() {
        val p = index.plan("تلگرام باز شد. سه پیام جدید داری. پیام‌ها رو بخونم؟")
        assertEquals(listOf(Piece.Clip("d.mp3"), Piece.Live("سه پیام جدید داری."), Piece.Clip("c.mp3")), p)
    }

    @Test fun emptyIndexIsAllLive() {
        assertEquals(listOf(Piece.Live("سلام.")), PhraseIndex.parse("").plan("سلام."))
    }
}
