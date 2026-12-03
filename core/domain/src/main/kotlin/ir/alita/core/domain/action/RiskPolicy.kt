package ir.alita.core.domain.action

import javax.inject.Inject

/**
 * One executable step. [target] is the primary object (app package, contact id, URL…),
 * [value] the payload (message text, query, level…) and [params] any extra slot.
 */
data class PlannedStep(
    val action: ActionType,
    val target: String? = null,
    val value: String? = null,
    val params: Map<String, String> = emptyMap(),
) {
    /** Human readable target for confirmations and UI (e.g. contact display name). */
    val targetLabel: String? get() = params[P_TARGET_LABEL] ?: target

    companion object {
        const val P_TARGET_LABEL = "targetLabel"
        const val P_APP = "app"
        const val P_APP_LABEL = "appLabel"
        const val P_ENGINE = "engine"
        const val P_WHEN = "when"
        const val P_COUNT = "count"
        const val P_KIND = "kind"
    }
}

/**
 * Single source of truth for "what confirmation does this need?". Rules (non-negotiable):
 *  1. Voice verification alone never authorizes a HIGH action: it also needs a spoken «بله» to
 *     a question that names the exact action, and either an unlocked phone (the owner already
 *     passed the screen lock) or a fresh fingerprint / screen-lock check.
 *  2. A workflow is as risky as its riskiest step; learning cannot lower risk.
 *  3. FORBIDDEN actions are never executed, regardless of confirmation.
 */
class RiskPolicy @Inject constructor() {

    fun riskOf(step: PlannedStep): RiskLevel = step.action.defaultRisk

    fun riskOf(steps: List<PlannedStep>): RiskLevel =
        steps.maxOfOrNull { riskOf(it) } ?: RiskLevel.LOW

    fun requiredConfirmation(risk: RiskLevel, mediumNeedsSpokenConfirm: Boolean = true): Confirmation =
        when (risk) {
            RiskLevel.LOW -> Confirmation.VOICE
            RiskLevel.MEDIUM -> if (mediumNeedsSpokenConfirm) Confirmation.VOICE_AND_SPOKEN else Confirmation.VOICE
            RiskLevel.HIGH -> Confirmation.DEVICE_AUTH
            RiskLevel.FORBIDDEN -> Confirmation.NEVER
        }

    fun isAllowed(risk: RiskLevel, given: Set<Confirmation>, mediumNeedsSpokenConfirm: Boolean = true): Boolean =
        when (requiredConfirmation(risk, mediumNeedsSpokenConfirm)) {
        Confirmation.VOICE -> Confirmation.VOICE in given
        Confirmation.VOICE_AND_SPOKEN ->
            Confirmation.VOICE in given && Confirmation.VOICE_AND_SPOKEN in given
        Confirmation.DEVICE_AUTH -> Confirmation.DEVICE_AUTH in given ||
            (Confirmation.VOICE_AND_SPOKEN in given && Confirmation.DEVICE_UNLOCKED in given)
        // Never a requirement by itself; only counts together with a spoken «بله» for HIGH.
        Confirmation.DEVICE_UNLOCKED, Confirmation.NEVER -> false
    }

    /** Example actions per level, shown in the security screen. */
    fun examples(risk: RiskLevel): List<ActionType> =
        ActionType.entries.filter { it.defaultRisk == risk }
}
