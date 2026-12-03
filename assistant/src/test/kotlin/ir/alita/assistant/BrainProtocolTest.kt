package ir.alita.assistant

import ir.alita.assistant.brain.BrainAction
import ir.alita.assistant.brain.BrainAnswer
import ir.alita.assistant.brain.BrainPlanner
import ir.alita.assistant.brain.BrainProtocol
import ir.alita.assistant.brain.BrainRequest
import ir.alita.assistant.brain.BrainTurn
import ir.alita.assistant.brain.Json
import ir.alita.core.domain.action.ActionType
import ir.alita.core.domain.nlp.AppEntry
import ir.alita.core.domain.nlp.ContactEntry
import ir.alita.core.domain.nlp.DialogueContext
import ir.alita.core.domain.nlp.KnowledgeSnapshot
import ir.alita.nlp.PersianNlpEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrainProtocolTest {
    private val kb = KnowledgeSnapshot(
        apps = listOf(AppEntry("org.telegram.messenger", "Telegram"), AppEntry("com.instagram.android", "Instagram"), AppEntry("com.android.settings", "Settings")),
        contacts = listOf(ContactEntry("1", "Elham"), ContactEntry("5", "سارا")),
    )
    private val planner = BrainPlanner(PersianNlpEngine())

    @Test fun jsonRoundTrip() {
        val text = """{"a":"سلام \"دوست\"\n","b":[1,2.5,true,null],"c":{}}"""
        val v = Json.parse(text) as Map<*, *>
        assertEquals("سلام \"دوست\"\n", v["a"])
        assertEquals(listOf(1.0, 2.5, true, null), v["b"])
        assertEquals(v, Json.parse(Json.write(v)))
    }

    @Test fun answerParsingIsLenient() {
        val a = BrainProtocol.parseAnswer(
            "<think>hmm</think>```json\n{\"reply\":\"باشه\",\"actions\":[{\"action\":\"open_app\",\"target\":\"تلگرام\"},{\"action\":\"DELETE_FILE\",\"target\":\"x\"},{\"action\":\"PAYMENT\"},{\"action\":\"WAIT\",\"text\":3}],\"ask\":false}\n```",
        )!!
        assertEquals("باشه", a.reply)
        assertEquals(listOf(ActionType.OPEN_APP, ActionType.WAIT), a.actions.map { it.action })
        assertEquals("3", a.actions[1].text)
        assertEquals("سلام!", BrainProtocol.parseAnswer("سلام!")!!.reply)
        assertNull(BrainProtocol.parseAnswer("{\"reply\":\"\",\"actions\":[]}"))
        val back = BrainProtocol.parseAnswer(BrainProtocol.encode(a))
        assertEquals(a, back)
    }

    @Test fun responseContentAndRequestBody() {
        assertEquals("{\"reply\":\"x\"}", BrainProtocol.contentOf("""{"choices":[{"message":{"role":"assistant","content":"{\"reply\":\"x\"}"}}]}"""))
        val body = Json.parse(BrainProtocol.requestBody(BrainRequest("سلام", listOf(BrainTurn("قبلی", "جواب")), "2026-12-03 10:00", "Telegram", null))) as Map<*, *>
        val messages = body["messages"] as List<*>
        assertEquals(4, messages.size)
        assertEquals("سلام", (messages.last() as Map<*, *>)["content"])
        assertTrue(((messages.first() as Map<*, *>)["content"] as String).contains("Telegram"))
    }

    private fun steps(vararg a: BrainAction) = (planner.plan(BrainAnswer("", a.toList()), DialogueContext(), kb) as BrainPlanner.Result.Steps).steps

    @Test fun canonicalPhrasesResolveOnThePhone() {
        assertEquals("org.telegram.messenger", steps(BrainAction(ActionType.OPEN_APP, "تلگرام")).single().target)
        assertEquals(ActionType.CLOSE_APP, steps(BrainAction(ActionType.CLOSE_APP, "اینستاگرام")).single().action)
        steps(BrainAction(ActionType.SEND_MESSAGE, "الهام", "دیر میام")).single().let {
            assertEquals(ActionType.SEND_MESSAGE, it.action); assertEquals("1", it.target); assertEquals("دیر میام", it.value)
        }
        assertEquals("5", steps(BrainAction(ActionType.DIAL_CONTACT, "سارا")).single().target)
        assertEquals(ActionType.OPEN_CHAT, steps(BrainAction(ActionType.OPEN_CHAT, "سارا")).single().action)
        assertEquals(ActionType.READ_MESSAGES, steps(BrainAction(ActionType.READ_MESSAGES, "سارا")).single().action)
        assertEquals(ActionType.READ_MESSAGES, steps(BrainAction(ActionType.READ_MESSAGES)).single().action)
        assertEquals(ActionType.OPEN_SETTINGS, steps(BrainAction(ActionType.OPEN_SETTINGS, "وای فای")).single().action)
    }

    @Test fun directActionsAreValidated() {
        val s = steps(
            BrainAction(ActionType.MEDIA_PLAY_PAUSE, text = "play"),
            BrainAction(ActionType.SET_VOLUME, "music", "۵۰%"),
            BrainAction(ActionType.TOGGLE_DND, text = "off"),
            BrainAction(ActionType.WEB_SEARCH, text = "هوای تهران"),
            BrainAction(ActionType.OPEN_URL, "https://digikala.com/x"),
            BrainAction(ActionType.WAIT, text = "999"),
        )
        assertEquals(listOf(ActionType.MEDIA_PLAY_PAUSE, ActionType.SET_VOLUME, ActionType.TOGGLE_DND, ActionType.WEB_SEARCH, ActionType.OPEN_URL, ActionType.WAIT), s.map { it.action })
        assertEquals("50%", s[1].value)
        assertEquals("off", s[2].value)
        assertEquals("60", s[5].value)
        assertNull(BrainPlanner.direct(BrainAction(ActionType.OPEN_URL, "javascript:alert(1)")))
        assertNull(BrainPlanner.direct(BrainAction(ActionType.SET_VOLUME, "music", "rm -rf")))
        assertNotNull(BrainPlanner.direct(BrainAction(ActionType.TELL_BATTERY)))
    }
}
