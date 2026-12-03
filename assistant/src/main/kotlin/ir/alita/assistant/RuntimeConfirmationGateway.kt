package ir.alita.assistant

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Bridges execution-time confirmations to whoever can obtain them: the voice runtime asks
 * spoken yes/no questions, the UI layer shows BiometricPrompt. Unbound delegates fail safe
 * (deny).
 */
@Singleton
class RuntimeConfirmationGateway @Inject constructor() : ConfirmationGateway {
    @Volatile var spoken: (suspend (String) -> Boolean?)? = null
    @Volatile var device: (suspend (String, String) -> Boolean)? = null
    @Volatile var unlocked: (() -> Boolean)? = null

    override suspend fun askSpoken(question: String): Boolean? = spoken?.invoke(question)
    override suspend fun deviceAuth(title: String, description: String): Boolean = device?.invoke(title, description) ?: false
    override suspend fun deviceUnlocked(): Boolean = unlocked?.invoke() ?: false
}
