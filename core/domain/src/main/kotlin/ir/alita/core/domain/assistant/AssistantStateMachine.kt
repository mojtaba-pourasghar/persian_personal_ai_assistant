package ir.alita.core.domain.assistant

import ir.alita.core.domain.assistant.AssistantEvent as E
import ir.alita.core.domain.assistant.AssistantState as S

/**
 * Pure transition function of the assistant. Invalid transitions return the current state
 * unchanged, which makes the orchestration robust against late/duplicate engine callbacks.
 */
object AssistantStateMachine {

    fun reduce(state: S, event: E): S {
        // Global transitions
        when (event) {
            is E.Disable -> return S.Disabled(event.reason)
            is E.Failure -> return if (state is S.Disabled) state else S.Error(event.message)
            E.Cancel -> return if (state is S.Disabled) state else S.Idle
            else -> Unit
        }
        return when (state) {
            is S.Disabled -> if (event == E.EnginesReady) S.Idle else state
            S.Idle -> when (event) {
                E.WakeWordDetected -> S.WakeDetected
                // Push-to-talk comes from a deliberate tap inside the unlocked app.
                E.PushToTalk -> S.Listening()
                else -> state
            }
            S.WakeDetected -> when (event) {
                E.VerificationStarted -> S.VerifyingSpeaker
                E.SpeakerAccepted -> S.Listening()
                E.SpeakerRejected -> S.Idle
                else -> state
            }
            S.VerifyingSpeaker -> when (event) {
                E.SpeakerAccepted -> S.Listening()
                E.SpeakerRejected -> S.Idle
                else -> state
            }
            is S.Listening -> when (event) {
                is E.PartialTranscript -> S.Listening(event.text)
                is E.FinalTranscript -> S.Processing(event.text)
                else -> state
            }
            is S.Processing -> when (event) {
                is E.ConfirmationRequired -> S.NeedsConfirmation(event.prompt)
                is E.StepStarted -> S.Executing(event.label, event.index, event.count)
                is E.Speak -> S.Speaking(event.text)
                else -> state
            }
            is S.NeedsConfirmation -> when (event) {
                E.Confirmed -> S.Processing("")
                E.Denied -> S.Speaking("باشه، انجام نمی‌دم.")
                is E.Speak -> S.Speaking(event.text)
                else -> state
            }
            is S.Executing -> when (event) {
                is E.StepStarted -> S.Executing(event.label, event.index, event.count)
                is E.ConfirmationRequired -> S.NeedsConfirmation(event.prompt)
                is E.Speak -> S.Speaking(event.text)
                else -> state
            }
            is S.Speaking -> when (event) {
                E.SpeechFinished -> S.Idle
                // Barge-in: the user says the wake word while the assistant talks.
                E.WakeWordDetected -> S.WakeDetected
                is E.Speak -> S.Speaking(event.text)
                else -> state
            }
            is S.Error -> when (event) {
                is E.Speak -> S.Speaking(event.text)
                E.WakeWordDetected -> S.WakeDetected
                E.PushToTalk -> S.Listening()
                E.EnginesReady -> S.Idle
                else -> state
            }
        }
    }

}
