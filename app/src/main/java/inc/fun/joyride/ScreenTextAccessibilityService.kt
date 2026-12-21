package inc.`fun`.joyride

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * User-enabled accessibility bridge used only when the user explicitly says
 * to read the current screen. It does not upload or persist screen contents.
 */
class ScreenTextAccessibilityService : AccessibilityService() {
    companion object {
        @Volatile private var activeService: ScreenTextAccessibilityService? = null

        fun readVisibleText(): String? = activeService?.extractVisibleText()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        activeService = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Screen contents are collected on demand, not continuously stored.
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (activeService === this) activeService = null
        super.onDestroy()
    }

    private fun extractVisibleText(): String {
        val root = rootInActiveWindow ?: return ""
        val collected = linkedSetOf<String>()
        collectText(root, collected)
        return collected.joinToString(separator = ". ").take(3500)
    }

    private fun collectText(node: AccessibilityNodeInfo, output: MutableSet<String>) {
        if (!node.isVisibleToUser || node.isPassword) return
        node.text?.toString()?.trim()?.takeIf { it.length > 1 }?.let(output::add)
        node.contentDescription?.toString()?.trim()?.takeIf { it.length > 1 }?.let(output::add)
        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            collectText(child, output)
        }
    }
}
