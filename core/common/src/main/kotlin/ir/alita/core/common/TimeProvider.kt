package ir.alita.core.common

import javax.inject.Inject

/** Abstraction over the clock so that time-dependent logic is testable. */
interface TimeProvider {
    fun nowMillis(): Long
}

class SystemTimeProvider @Inject constructor() : TimeProvider {
    override fun nowMillis(): Long = System.currentTimeMillis()
}
