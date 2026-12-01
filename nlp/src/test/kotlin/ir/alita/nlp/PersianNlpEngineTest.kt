package ir.alita.nlp

import ir.alita.core.domain.action.ActionType
import ir.alita.core.domain.action.PlannedStep
import ir.alita.core.domain.learning.LearnedTargetType
import ir.alita.core.domain.nlp.AliasEntry
import ir.alita.core.domain.nlp.AppEntry
import ir.alita.core.domain.nlp.ContactEntry
import ir.alita.core.domain.nlp.CorrectionEntry
import ir.alita.core.domain.nlp.DialogueContext
import ir.alita.core.domain.nlp.EntityType
import ir.alita.core.domain.nlp.Intent
import ir.alita.core.domain.nlp.KnowledgeSnapshot
import ir.alita.core.domain.nlp.MissingSlot
import ir.alita.core.domain.nlp.ParseResult
import ir.alita.core.domain.nlp.TeachRequest
import ir.alita.core.domain.nlp.TriggerEntry
import ir.alita.core.domain.nlp.Utterance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class PersianNlpEngineTest {
    private val engine = PersianNlpEngine()
    private val kb = KnowledgeSnapshot(
        apps = listOf(
            AppEntry("org.telegram.messenger", "Telegram"),
            AppEntry("com.whatsapp", "WhatsApp"),
            AppEntry("com.android.chrome", "Chrome"),
            AppEntry("com.android.settings", "تنظیمات"),
            AppEntry("com.google.android.calendar", "Calendar"),
            AppEntry("com.instagram.android", "Instagram"),
        ),
        contacts = listOf(
            ContactEntry("1", "علی احمدی"), ContactEntry("2", "علی رضایی"), ContactEntry("3", "مامان"),
            ContactEntry("4", "رضا کریمی"), ContactEntry("5", "سارا"),
        ),
        nowMillis = 1_764_316_800_000, // 2025-11-28
    )

    private fun understood(text: String, ctx: DialogueContext = DialogueContext(), k: KnowledgeSnapshot = kb): List<PlannedStep> {
        val r = engine.parse(Utterance(text), ctx, k)
        if (r !is ParseResult.Understood) fail("«$text» → $r")
        return (r as ParseResult.Understood).command.steps
    }

    @Test fun openTelegram() {
        val s = understood("تلگرام رو باز کن")
        assertEquals(ActionType.OPEN_APP, s.single().action)
        assertEquals("org.telegram.messenger", s.single().target)
    }

    @Test fun colloquialVariantsOpenApps() {
        assertEquals("com.instagram.android", understood("اینستا رو بیار بالا").single().target)
        assertEquals("com.whatsapp", understood("واتساپو باز کن").single().target)
        assertEquals("com.whatsapp", understood("لطفاً واتس‌اپ را اجرا کن").single().target)
    }

    @Test fun settings() {
        val s = understood("برو توی تنظیمات").single()
        assertEquals(ActionType.OPEN_SETTINGS, s.action)
        val wifi = understood("برو توی تنظیمات وای فای").single()
        assertEquals("android.settings.WIFI_SETTINGS", wifi.target)
    }

    @Test fun readNewMessages() {
        val s = understood("پیام‌های جدیدم رو بخون").single()
        assertEquals(ActionType.READ_MESSAGES, s.action)
        assertEquals("true", s.params["unread"])
    }

    @Test fun lastMessageOfAliIsAmbiguousThenCorrectionLearned() {
        val r = engine.parse(Utterance("آخرین پیام علی چی بود؟"), DialogueContext(), kb)
        assertTrue(r is ParseResult.NeedsClarification)
        r as ParseResult.NeedsClarification
        assertEquals(MissingSlot.CONTACT, r.slot)
        assertEquals(2, r.options.size)
        // After the user corrected «علی» → علی احمدی twice, no more question.
        val learned = kb.copy(corrections = listOf(CorrectionEntry("علی", EntityType.CONTACT, "1", 2)))
        val s = understood("آخرین پیام علی چی بود؟", k = learned).single()
        assertEquals("1", s.target)
        assertEquals("1", s.params[PlannedStep.P_COUNT])
    }

    @Test fun sendWithPronounUsesDialogueContext() {
        val ctx = DialogueContext(lastContact = "1", lastContactLabel = "علی احمدی", activeApp = "org.telegram.messenger", activeAppLabel = "Telegram")
        val s = understood("بهش بگو فردا تماس می‌گیرم", ctx).single()
        assertEquals(ActionType.SEND_MESSAGE, s.action)
        assertEquals("1", s.target)
        assertEquals("فردا تماس می‌گیرم", s.value)
        assertEquals("org.telegram.messenger", s.params[PlannedStep.P_APP])
    }

    @Test fun sendWithKe() {
        val s = understood("به مامان پیام بده که دیر میام").single()
        assertEquals("3", s.target)
        assertEquals("دیر میام", s.value)
    }

    @Test fun sendWithoutTextAsksForIt() {
        val r = engine.parse(Utterance("به سارا پیام بده"), DialogueContext(), kb)
        assertTrue(r is ParseResult.NeedsClarification && r.slot == MissingSlot.MESSAGE_TEXT)
    }

    @Test fun volumeDown() {
        val s = understood("صدای گوشی رو کم کن").single()
        assertEquals(ActionType.SET_VOLUME, s.action)
        assertEquals("down", s.value)
        assertEquals("mute", understood("گوشی رو بی‌صدا کن").single().value)
    }

    @Test fun back() = assertEquals(ActionType.GO_BACK, understood("برگرد به صفحه قبل").single().action)

    @Test fun todaysFiles() {
        val s = understood("فایل‌های امروز رو پیدا کن").single()
        assertEquals(ActionType.FIND_FILES, s.action)
        assertEquals("0", s.params[PlannedStep.P_WHEN])
    }

    @Test fun closeThatAppUsesActiveApp() {
        val ctx = DialogueContext(activeApp = "org.telegram.messenger", activeAppLabel = "Telegram")
        val s = understood("اون برنامه رو ببند", ctx).single()
        assertEquals(ActionType.CLOSE_APP, s.action)
        assertEquals("org.telegram.messenger", s.target)
    }

    @Test fun conversationScenarioFromSpec() {
        // تلگرام رو باز کن → برو توی چت علی (احمدی) → آخرین پیامش رو بخون
        val r1 = engine.parse(Utterance("تلگرام رو باز کن"), DialogueContext(), kb) as ParseResult.Understood
        var ctx = DialogueContext(activeApp = r1.command.steps[0].target, activeAppLabel = "Telegram")
        val k = kb.copy(corrections = listOf(CorrectionEntry("علی", EntityType.CONTACT, "1", 1)))
        val chat = understood("برو توی چت علی", ctx, k).single()
        assertEquals(ActionType.OPEN_CHAT, chat.action)
        assertEquals("org.telegram.messenger", chat.params[PlannedStep.P_APP])
        ctx = ctx.copy(lastContact = chat.target, lastContactLabel = "علی احمدی")
        val read = understood("آخرین پیامش رو بخون", ctx, k).single()
        assertEquals(ActionType.READ_MESSAGES, read.action)
        assertEquals("1", read.target)
        assertEquals("org.telegram.messenger", read.params[PlannedStep.P_APP])
    }

    @Test fun multiStepBrowserSearchFromSpec() {
        val s = understood("مرورگر رو باز کن، سایت گوگل رو بیار و عبارت آموزش برنامه‌نویسی کاتلین رو جستجو کن")
        assertEquals(listOf(ActionType.OPEN_APP, ActionType.OPEN_URL, ActionType.WEB_SEARCH), s.map { it.action })
        assertEquals("https://www.google.com", s[1].target)
        assertEquals("آموزش برنامه‌نویسی کاتلین", s[2].value)
    }

    @Test fun dictatedTextIsNotSplit() {
        val s = understood("به سارا بگو فردا میام و زنگ می‌زنم").single()
        assertEquals("فردا میام و زنگ می‌زنم", s.value)
    }

    @Test fun learnedAliasResolvesApp() {
        val k = kb.copy(aliases = listOf(AliasEntry("تلگ", LearnedTargetType.APP, "org.telegram.messenger", "Telegram")))
        assertEquals("org.telegram.messenger", understood("تلگ رو باز کن", k = k).single().target)
    }

    @Test fun teachAlias() {
        val r = engine.parse(Utterance("وقتی گفتم تلگ یعنی تلگرام"), DialogueContext(), kb)
        val t = (r as ParseResult.Teach).request as TeachRequest.Alias
        assertEquals("تلگ", t.spoken)
        assertEquals("org.telegram.messenger", t.value)
    }

    @Test fun teachWorkflowFromSpec() {
        val r = engine.parse(Utterance("می‌خوام وقتی گفتم شروع کار، اول تقویم رو باز کنی، بعد یادآوری‌ها رو بخونی."), DialogueContext(), kb)
        val w = (r as ParseResult.Teach).request as TeachRequest.Workflow
        assertEquals("شروع کار", w.name)
        assertEquals(listOf(ActionType.OPEN_CALENDAR, ActionType.READ_REMINDERS), w.steps.map { it.action })
    }

    @Test fun workflowTriggerRuns() {
        val k = kb.copy(triggers = listOf(TriggerEntry(7, "شروع کار", Text.key("بریم سر کار"))))
        val r = engine.parse(Utterance("بریم سر کار"), DialogueContext(), k) as ParseResult.Understood
        assertEquals(Intent.RUN_WORKFLOW, r.command.intent)
        assertEquals("7", r.command.steps.single().params["workflowId"])
    }

    @Test fun preferences() {
        val r = engine.parse(Utterance("مرورگر پیش‌فرض من کروم است"), DialogueContext(), kb) as ParseResult.Teach
        assertEquals("Chrome", (r.request as TeachRequest.Preference).value)
        val s = engine.parse(Utterance("پاسخ‌ها رو کوتاه بده"), DialogueContext(), kb) as ParseResult.Teach
        assertEquals("short_replies", (s.request as TeachRequest.Preference).key)
    }

    @Test fun repliesAndInfo() {
        assertEquals(Intent.CONFIRM, (engine.parse(Utterance("آره"), DialogueContext(), kb) as ParseResult.Reply).intent)
        assertEquals(Intent.DENY, (engine.parse(Utterance("نه، علی احمدی"), DialogueContext(), kb) as ParseResult.Reply).intent)
        assertEquals(Intent.CANCEL, (engine.parse(Utterance("بی‌خیال"), DialogueContext(), kb) as ParseResult.Reply).intent)
        assertEquals(Intent.LISTEN, (engine.parse(Utterance("گوش کن"), DialogueContext(), kb) as ParseResult.Reply).intent)
        assertEquals(ActionType.TELL_TIME, understood("ساعت چنده؟").single().action)
        assertEquals(ActionType.TELL_BATTERY, understood("شارژ گوشی چقدره").single().action)
    }

    @Test fun callAndReminders() {
        assertEquals("4", understood("به رضا زنگ بزن").single().target)
        val rem = understood("یادآوری‌های فردا رو بخون").single()
        assertEquals(ActionType.READ_REMINDERS, rem.action)
        assertEquals("1", rem.value)
    }

    @Test fun unknownAppAsksInsteadOfGuessing() {
        val r = engine.parse(Utterance("فلان‌برنامه رو باز کن"), DialogueContext(), kb)
        assertTrue(r.toString(), r is ParseResult.NeedsClarification)
    }

    @Test fun gibberishIsNotUnderstood() {
        assertTrue(engine.parse(Utterance("آسمان آبی است"), DialogueContext(), kb) is ParseResult.NotUnderstood)
    }

    @Test fun slotFilling() {
        val r = engine.parse(Utterance("آخرین پیام علی چی بود"), DialogueContext(), kb) as ParseResult.NeedsClarification
        val filled = SlotResolver.fill(r.slot, "نه، علی احمدی", r.partial.steps, r.options, kb) as SlotResolver.Result.Filled
        assertEquals("1", filled.steps.single().target)
        assertNull(filled.steps.single().value)
    }
}
