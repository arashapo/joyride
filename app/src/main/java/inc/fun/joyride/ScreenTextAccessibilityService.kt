package inc.`fun`.joyride

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.os.Handler
import android.os.Looper

/**
 * User-enabled accessibility bridge. It reads visible text only on request
 * and can operate a matching, explicitly requested Android settings switch.
 * Screen contents are never uploaded or persisted.
 */
class ScreenTextAccessibilityService : AccessibilityService() {
    companion object {
        private data class ToggleRequest(val aliases: List<String>, val enable: Boolean, val packageHints: List<String>)
        private data class DtmfRequest(
            val digits: String,
            var index: Int = 0,
            var keypadOpenAttempts: Int = 0,
            var digitClickAttempts: Int = 0
        )

        @Volatile private var activeService: ScreenTextAccessibilityService? = null
        @Volatile private var pendingToggle: ToggleRequest? = null
        @Volatile private var toggleResult: Boolean? = null
        @Volatile private var clickAttempted = false
        @Volatile private var pendingDtmf: DtmfRequest? = null
        @Volatile private var dtmfResult: Boolean? = null
        @Volatile private var dtmfAdvanceScheduled = false
        private val mainHandler = Handler(Looper.getMainLooper())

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

        fun requestDtmf(digits: String): Boolean {
            val safeDigits = digits.filter { it in '0'..'9' || it == '*' || it == '#' }
            if (activeService == null || safeDigits.isEmpty() || safeDigits.length > 16) return false
            pendingDtmf = DtmfRequest(safeDigits)
            dtmfResult = null
            dtmfAdvanceScheduled = false
            activeService?.processPendingDtmf()
            return true
        }

        fun consumeDtmfResult(): Boolean? {
            val result = dtmfResult
            dtmfResult = null
            return result
        }

        fun cancelDtmf() {
            pendingDtmf = null
            dtmfResult = null
            dtmfAdvanceScheduled = false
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
        processPendingDtmf()
    }

    private fun processPendingToggle() {
        val request = pendingToggle ?: return
        // Only operate on the currently focused window. Android may expose
        // background Settings/Phone windows in the accessibility window list;
        // interacting with one of those could change a hidden, unrelated control.
        val root = windows.asSequence()
            .filter { it.isFocused }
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
            val clicked = switch.performAction(AccessibilityNodeInfo.ACTION_CLICK) ||
                (switch.parent?.let { parent ->
                    parent.isClickable && parent.isEnabled &&
                        parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                } == true)
            if (!clicked) {
                // Do not leave the caller waiting for a toggle that Android
                // rejected. The caller can safely report that it was not changed.
                toggleResult = false
                pendingToggle = null
                clickAttempted = false
            }
        }
    }

    private fun processPendingDtmf() {
        val request = pendingDtmf ?: return
        if (dtmfAdvanceScheduled) return
        // Never tap digits in a background dialer window. A stale in-call
        // window can remain exposed while another app is in the foreground.
        val root = windows.asSequence().filter { it.isFocused }
            .mapNotNull { it.root }.firstOrNull { window ->
            val pkg = window.packageName?.toString().orEmpty().lowercase()
            val recognizedPhoneUi = listOf("incallui", "dialer", "com.android.phone", "phone").any(pkg::contains)
            if (!recognizedPhoneUi) return@firstOrNull false
            val visible = linkedSetOf<String>()
            collectText(window, visible)
            val labels = visible.joinToString(" ").lowercase()
            listOf("end call", "hang up", "پایان تماس", "قطع تماس", "پایان دادن به تماس", "در حال مکالمه", "تماس برقرار شد")
                .any(labels::contains)
        } ?: return
        if (request.index >= request.digits.length) {
            dtmfResult = true
            pendingDtmf = null
            dtmfAdvanceScheduled = false
            return
        }
        val digit = request.digits[request.index].toString()
        val button = findDigitButton(root, digit)
        if (button == null) {
            // The in-call screen can appear before its keypad control is ready.
            // Retry briefly instead of permanently giving up after one event.
            if (request.keypadOpenAttempts < 8) {
                request.keypadOpenAttempts++
                val keypad = findKeypadButton(root)
                if (keypad != null) {
                    keypad.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                }
                dtmfAdvanceScheduled = true
                mainHandler.postDelayed({
                    dtmfAdvanceScheduled = false
                    if (pendingDtmf === request) processPendingDtmf()
                }, 500)
            } else {
                dtmfResult = false
                pendingDtmf = null
                dtmfAdvanceScheduled = false
            }
            return
        }
        val clicked = button.performAction(AccessibilityNodeInfo.ACTION_CLICK) ||
            (button.parent?.let { parent ->
                parent.isClickable && parent.isEnabled &&
                    parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            } == true)
        if (!clicked) {
            // Some dialers expose the digit label as a child of the actual
            // clickable key. Retry briefly instead of leaving DTMF pending
            // until the service-level timeout.
            if (request.digitClickAttempts < 3) {
                request.digitClickAttempts++
                dtmfAdvanceScheduled = true
                mainHandler.postDelayed({
                    dtmfAdvanceScheduled = false
                    if (pendingDtmf === request) processPendingDtmf()
                }, 250)
            } else {
                dtmfResult = false
                pendingDtmf = null
                dtmfAdvanceScheduled = false
            }
            return
        }
        request.digitClickAttempts = 0
        request.index += 1
        if (request.index >= request.digits.length) {
            dtmfResult = true
            pendingDtmf = null
            dtmfAdvanceScheduled = false
        } else {
            dtmfAdvanceScheduled = true
            mainHandler.postDelayed({
                dtmfAdvanceScheduled = false
                processPendingDtmf()
            }, 350)
        }
    }

    private fun findKeypadButton(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (!node.isVisibleToUser || node.isPassword) return null
        val labels = listOfNotNull(node.text?.toString(), node.contentDescription?.toString())
            .joinToString(" ").lowercase()
        val isKeypad = listOf("keypad", "dialpad", "dial pad", "صفحه کلید", "صفحه‌کلید", "شماره گیر", "شماره‌گیر")
            .any(labels::contains)
        if (isKeypad && node.isEnabled) {
            if (node.isClickable) return node
            node.parent?.takeIf { it.isClickable && it.isEnabled }?.let { return it }
        }
        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            val found = findKeypadButton(child)
            if (found != null) return found
        }
        return null
    }

    private fun findDigitButton(node: AccessibilityNodeInfo, digit: String): AccessibilityNodeInfo? {
        if (!node.isVisibleToUser || node.isPassword) return null
        val text = node.text?.toString()?.let(PersianTextNormalizer::normalize)
        val description = node.contentDescription?.toString()?.let(PersianTextNormalizer::normalize)
        val matches = text == digit || description == digit ||
            (digit == "*" && description?.let { it.contains("star") || it.contains("ستاره") } == true) ||
            (digit == "#" && description?.let { it.contains("pound") || it.contains("hash") || it.contains("مربع") } == true)
        if (matches && node.isEnabled) {
            if (node.isClickable) return node
            node.parent?.takeIf { it.isClickable && it.isEnabled }?.let { return it }
        }
        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            val found = findDigitButton(child, digit)
            if (found != null) return found
        }
        return null
    }

    override fun onInterrupt() {
        cancelToggle()
        cancelDtmf()
    }

    override fun onDestroy() {
        if (activeService === this) activeService = null
        cancelToggle()
        cancelDtmf()
        super.onDestroy()
    }

    private fun extractVisibleText(): String {
        val roots = windows.mapNotNull { it.root }
        // Read only the foreground app. Falling back to an arbitrary window can
        // return stale content from a background browser or another app.
        val root = roots.firstOrNull {
            it.packageName?.toString() != packageName && it.isFocused
        } ?: rootInActiveWindow?.takeIf {
            it.packageName?.toString() != packageName
        } ?: return ""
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
            val labels = mutableListOf(
                node.text?.toString().orEmpty(),
                node.contentDescription?.toString().orEmpty()
            )
            // Only inspect the nearest clickable row and its direct labels.
            // Recursively reading the whole parent can include neighboring
            // settings, causing an unrelated switch to match the requested alias.
            var ancestor: AccessibilityNodeInfo? = node.parent
            var depth = 0
            while (ancestor != null && depth < 3) {
                val current = ancestor
                if (current.isClickable) {
                    labels += current.text?.toString().orEmpty()
                    labels += current.contentDescription?.toString().orEmpty()
                    for (index in 0 until current.childCount) {
                        val sibling = current.getChild(index) ?: continue
                        labels += sibling.text?.toString().orEmpty()
                        labels += sibling.contentDescription?.toString().orEmpty()
                    }
                    break
                }
                ancestor = current.parent
                depth++
            }
            val ownText = labels.joinToString(" ").lowercase()
            if (aliases.any { alias -> alias.isNotBlank() && ownText.contains(alias) }) return node
        }
        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            val found = findMatchingSwitch(child, aliases)
            if (found != null) return found
        }
        return null
    }
}
