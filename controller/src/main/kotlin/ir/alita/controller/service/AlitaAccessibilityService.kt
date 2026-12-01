package ir.alita.controller.service

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Accessibility bridge. Privacy by design: it only remembers the foreground package name; the
 * window tree is read on demand while executing a command the owner asked for, and is never
 * stored or transmitted.
 */
class AlitaAccessibilityService : AccessibilityService() {
    override fun onServiceConnected() {
        instance = this
        connected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            event.packageName?.toString()?.let { foreground.value = it }
        }
        contentVersion.value = contentVersion.value + 1
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        instance = null
        connected.value = false
        super.onDestroy()
    }

    companion object {
        @Volatile var instance: AlitaAccessibilityService? = null
            private set
        val connected = MutableStateFlow(false)
        val foreground = MutableStateFlow<String?>(null)
        /** Incremented on every UI change; lets waiters poll cheaply. */
        val contentVersion = MutableStateFlow(0L)

        val isEnabled: StateFlow<Boolean> get() = connected

        fun root(): AccessibilityNodeInfo? = instance?.rootInActiveWindow
        fun global(action: Int): Boolean = instance?.performGlobalAction(action) == true
    }
}
