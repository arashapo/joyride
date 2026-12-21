package inc.`fun`.joyride

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * User-enabled accessibility bridge. It reads visible text only on request
 * and can operate a matching, explicitly requested Android settings switch.
 * Screen contents are never uploaded or persisted.
 */
class ScreenTextAccessibilityService : AccessibilityService() {
    companion object {
        private data class ToggleRequest(val aliases: List<String>, val enable: Boolean, val packageHints: List<String>)

        @Volatile private var activeService: ScreenTextAccessibilityService? = null
        @Volatile private var pendingToggle: ToggleRequest? = null
        @Volatile private var toggleResult: Boolean? = null
        @Volatile private var clickAttempted = false

        fun isConnected(): Boolean = activeService != null

        fun readVisibleText(): String? = activeService?.extractVisibleText()

        fun requestToggle(aliases: List<String>, enable: Boolean): Boolean =
            requestToggleInPackages(aliases, enable, listOf("settings", "systemui"))

        fun requestSpeakerphoneToggle(enable: Boolean): Boolean =
            requestToggleInPackages(
                listOf("speaker", "speakerphone", "بلندگو", "اسپیکر"),
                enable,
                listOf("incallui", "dialer", "com.android.phone")
            )

        private fun requestToggleInPackages(
            aliases: List<String>,
            enable: Boolean,
            packageHints: List<String>
        ): Boolean {
            if (activeService == null || aliases.isEmpty()) return false
            toggleResult = null
            clickAttempted = false
            pendingToggle = ToggleRequest(
                aliases.map { it.lowercase() },
                enable,
                packageHints.map { it.lowercase() }
            )
            activeService?.processPendingToggle()
            return true
        }

        fun consumeToggleResult(): Boolean? {
            val result = toggleResult
            toggleResult = null
            return result
        }

        fun cancelToggle() {
            pendingToggle = null
            toggleResult = null
            clickAttempted = false
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        activeService = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        processPendingToggle()
    }

    private fun processPendingToggle() {
        val request = pendingToggle ?: return
        val root = windows.asSequence()
            .mapNotNull { it.root }
            .firstOrNull {
                val pkg = it.packageName?.toString().orEmpty().lowercase()
                request.packageHints.any { hint -> pkg.contains(hint) }
            } ?: return
        val activePackage = root.packageName?.toString().orEmpty().lowercase()
        if (request.packageHints.none { activePackage.contains(it) }) return
        val switch = findMatchingSwitch(root, request.aliases) ?: return
        if (switch.isChecked == request.enable) {
            toggleResult = true
            pendingToggle = null
            clickAttempted = false
        } else if (!clickAttempted && switch.isEnabled) {
            clickAttempted = true
            switch.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (activeService === this) activeService = null
        cancelToggle()
        super.onDestroy()
    }

    private fun extractVisibleText(): String {
        val roots = windows.mapNotNull { it.root }
        val root = roots.firstOrNull {
            it.packageName?.toString() != packageName && it.isFocused
        } ?: roots.firstOrNull {
            it.packageName?.toString() != packageName
        } ?: rootInActiveWindow ?: return ""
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

    private fun findMatchingSwitch(
        node: AccessibilityNodeInfo,
        aliases: List<String>
    ): AccessibilityNodeInfo? {
        if (!node.isVisibleToUser || node.isPassword) return null
        if (node.isCheckable) {
            val rowText = linkedSetOf<String>()
            node.parent?.let { collectText(it, rowText) }
            val ownText = (
                listOfNotNull(node.text?.toString(), node.contentDescription?.toString()) + rowText
            ).joinToString(" ").lowercase()
            if (aliases.any { ownText.contains(it) }) return node
        }
        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            val found = findMatchingSwitch(child, aliases)
            if (found != null) return found
        }
        return null
    }
}
