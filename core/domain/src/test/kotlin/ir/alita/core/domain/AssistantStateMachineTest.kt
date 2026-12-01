package ir.alita.core.domain

import ir.alita.core.domain.assistant.AssistantEvent as E
import ir.alita.core.domain.assistant.AssistantState as S
import ir.alita.core.domain.assistant.AssistantStateMachine
import ir.alita.core.domain.assistant.DisabledReason
import org.junit.Assert.assertEquals
import org.junit.Test

class AssistantStateMachineTest {
    private fun run(start: S, vararg events: E) =
        events.fold(start) { s, e -> AssistantStateMachine.reduce(s, e) }

    @Test fun happyPath() {
        val end = run(
            S.Idle,
            E.WakeWordDetected, E.VerificationStarted, E.SpeakerAccepted,
            E.PartialTranscript("تلگرام"), E.FinalTranscript("تلگرام رو باز کن"),
            E.StepStarted("باز کردن تلگرام", 1, 1), E.Speak("تلگرام باز شد."),
        )
        assertEquals(S.Speaking("تلگرام باز شد."), end)
        assertEquals(S.Idle, AssistantStateMachine.reduce(end, E.SpeechFinished))
    }

    @Test fun rejectedSpeakerReturnsToIdleWithoutListening() {
        assertEquals(S.Idle, run(S.Idle, E.WakeWordDetected, E.VerificationStarted, E.SpeakerRejected))
    }

    @Test fun disabledIgnoresWakeWord() {
        val disabled = S.Disabled(DisabledReason.ENGINES_NOT_INSTALLED)
        assertEquals(disabled, run(disabled, E.WakeWordDetected, E.PushToTalk, E.Cancel))
        assertEquals(S.Idle, run(disabled, E.EnginesReady))
    }

    @Test fun sensitiveFlowRequiresConfirmation() {
        val s = run(S.Idle, E.PushToTalk, E.FinalTranscript("به علی بگو"), E.ConfirmationRequired("ارسال شود؟"))
        assertEquals(S.NeedsConfirmation("ارسال شود؟"), s)
        assertEquals(S.Speaking("باشه، انجام نمی‌دم."), run(s, E.Denied))
    }

    @Test fun failureFromAnyActiveState() {
        assertEquals(S.Error("x"), run(S.Idle, E.PushToTalk, E.Failure("x")))
    }

    @Test fun lateEventsAreIgnored() {
        assertEquals(S.Idle, run(S.Idle, E.SpeakerAccepted, E.FinalTranscript("x"), E.SpeechFinished))
    }
}
