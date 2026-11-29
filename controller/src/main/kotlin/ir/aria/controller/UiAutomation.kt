package ir.aria.controller

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import ir.aria.controller.service.AriaAccessibilityService
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Small, defensive UI-automation toolkit over the accessibility tree. Every action is followed
 * by an explicit check of the resulting screen; callers never assume a click "worked".
 */
object UiAutomation {
    val available: Boolean get() = AriaAccessibilityService.instance != null

    fun foreground(): String? = AriaAccessibilityService.root()?.packageName?.toString() ?: AriaAccessibilityService.foreground.value

    suspend fun waitForPackage(pkg: String, timeoutMs: Long = 4000): Boolean =
        waitUntil(timeoutMs) { foreground() == pkg }

    suspend fun waitUntil(timeoutMs: Long, check: () -> Boolean): Boolean =
        withTimeoutOrNull(timeoutMs) {
            while (!check()) delay(150)
            true
        } ?: false

    fun nodes(predicate: (AccessibilityNodeInfo) -> Boolean): List<AccessibilityNodeInfo> {
        val root = AriaAccessibilityService.root() ?: return emptyList()
        val out = mutableListOf<AccessibilityNodeInfo>()
        val stack = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        while (stack.isNotEmpty()) {
            val n = stack.removeLast()
            if (predicate(n)) out += n
            for (i in 0 until n.childCount) n.getChild(i)?.let { stack.add(it) }
        }
        return out
    }

    fun byViewId(id: String) = AriaAccessibilityService.root()?.findAccessibilityNodeInfosByViewId(id).orEmpty().filter { it.isVisibleToUser }

    fun byText(vararg texts: String): List<AccessibilityNodeInfo> = nodes { n ->
        n.isVisibleToUser && texts.any { t ->
            n.text?.toString()?.contains(t, ignoreCase = true) == true || n.contentDescription?.toString()?.contains(t, ignoreCase = true) == true
        }
    }

    fun byDescription(vararg descs: String): List<AccessibilityNodeInfo> = nodes { n ->
        n.isVisibleToUser && descs.any { d -> n.contentDescription?.toString()?.equals(d, ignoreCase = true) == true }
    }

    fun editTexts(): List<AccessibilityNodeInfo> = nodes { it.isVisibleToUser && it.isEditable }

    fun click(node: AccessibilityNodeInfo): Boolean {
        var n: AccessibilityNodeInfo? = node
        while (n != null && !n.isClickable) n = n.parent
        return n?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
    }

    fun setText(node: AccessibilityNodeInfo, text: String): Boolean {
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text) }
        return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    fun back() = AriaAccessibilityService.global(AccessibilityService.GLOBAL_ACTION_BACK)
    fun home() = AriaAccessibilityService.global(AccessibilityService.GLOBAL_ACTION_HOME)

    /** Text currently visible on screen (used only to verify a just-performed action). */
    fun visibleText(): String = nodes { it.isVisibleToUser && !it.text.isNullOrEmpty() }.joinToString("\n") { it.text.toString() }
}
