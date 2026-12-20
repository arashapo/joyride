package inc.`fun`.joyride

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.os.SystemClock
import android.provider.Telephony

/**
 * Reads visible text only after an explicit voice request.
 * A separately confirmed SMS send is narrowly verified in the default SMS app.
 */
class AssistantAccessibilityService : AccessibilityService() {
    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Only act on a single SMS explicitly confirmed in the assistant UI.
        val pending = pendingSms ?: return
        if (SystemClock.elapsedRealtime() > pending.expiresAt) {
            pendingSms = null
            return
        }
        val smsPackage = runCatching { Telephony.Sms.getDefaultSmsPackage(this) }.getOrNull()
        if (smsPackage.isNullOrBlank() || event?.packageName?.toString() != smsPackage) return
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return
        try {
            val allText = ArrayList<String>()
            val recipientText = ArrayList<String>()
            val editableText = ArrayList<String>()
            var visited = 0
            fun scan(node: AccessibilityNodeInfo, depth: Int) {
                if (depth > 22 || visited >= 400 || !node.isVisibleToUser) return
                visited++
                val value = node.text?.toString()?.trim().orEmpty()
                val description = node.contentDescription?.toString()?.trim().orEmpty()
                if (value.isNotBlank()) allText.add(value)
                if (description.isNotBlank()) allText.add(description)
                val viewId = node.viewIdResourceName
                val recipientField = isRecipientField(viewId, description)
                val messageComposer = isMessageComposer(viewId, description, node.hintText?.toString())
                if (recipientField) {
                    if (value.isNotBlank()) recipientText.add(value)
                    if (description.isNotBlank()) recipientText.add(description)
                }
                // Do not treat arbitrary editable text elsewhere in the SMS app
                // as the message body. If the composer cannot be identified,
                // fail closed and leave the Send button untouched.
                if (node.isEditable && !node.isPassword && messageComposer && value.isNotBlank()) {
                    editableText.add(value)
                }
                for (index in 0 until node.childCount) {
                    val child = runCatching { node.getChild(index) }.getOrNull() ?: continue
                    try { scan(child, depth + 1) } finally { runCatching { child.recycle() } }
                    if (visited >= 400) break
                }
            }
            scan(root, 0)
            val visibleRecipientDigits = digitsOnly(recipientText.joinToString(" "))
            val expectedDigits = digitsOnly(pending.number)
            val expectedBody = normalizeText(pending.body)
            val bodyMatches = expectedBody.isNotBlank() && editableText.any {
                normalizeText(it).contains(expectedBody)
            }
            // Require both exact message text and the destination number to be
            // visible in the default SMS app. Otherwise leave Send untouched.
            val requiredDigits = if (expectedDigits.length >= 10) expectedDigits.takeLast(10) else expectedDigits
            val recipientMatches = requiredDigits.length >= 7 &&
                visibleRecipientDigits.contains(requiredDigits)
            if (bodyMatches && recipientMatches) {
                fun clickSend(node: AccessibilityNodeInfo, depth: Int): Boolean {
                    if (depth > 22 || !node.isVisibleToUser) return false
                    val value = node.text?.toString().orEmpty()
                    val description = node.contentDescription?.toString().orEmpty()
                    val label = "$value $description".lowercase()
                    val isSendLabel = listOf("ارسال", "فرستادن", "send").any { label.contains(it) }
                    if (node.isEnabled && node.isClickable && isSendLabel) {
                        pendingSms = null
                        return node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    }
                    for (index in 0 until node.childCount) {
                        val child = runCatching { node.getChild(index) }.getOrNull() ?: continue
                        val clicked = try { clickSend(child, depth + 1) }
                            finally { runCatching { child.recycle() } }
                        if (clicked) return true
                    }
                    return false
                }
                clickSend(root, 0)
            }
        } finally {
            runCatching { root.recycle() }
        }
    }

    private fun digitsOnly(value: String): String = value.map { ch ->
        when (ch) {
            in '۰'..'۹' -> ('0'.code + ch.code - '۰'.code).toChar()
            in '٠'..'٩' -> ('0'.code + ch.code - '٠'.code).toChar()
            else -> ch
        }
    }.filter { it.isDigit() }.joinToString("")

    private fun normalizeText(value: String): String =
        value.replace(Regex("\\s+"), " ").trim()

    private data class PendingSms(
        val number: String,
        val body: String,
        val expiresAt: Long
    )

    override fun onInterrupt() = Unit

    private fun readVisibleScreen(): Boolean {
        // Prefer an actual app window over the keyboard or system overlays.
        val candidateWindows = runCatching { windows }.getOrNull().orEmpty()
        val appRoots = candidateWindows
            .filter { it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION }
            .mapNotNull { window -> runCatching { window.root }.getOrNull() }
        val root = appRoots.firstOrNull {
            it.packageName?.toString() != packageName && it.isVisibleToUser
        }
        appRoots.filter { it !== root }.forEach { runCatching { it.recycle() } }
        if (root == null) {
            lastCapturedScreenText = null
            onScreenText?.invoke("صفحه‌ای از برنامه دیگر برای خواندن در دسترس نیست. لطفاً دستیار را از روی حباب شناور صدا بزنید.")
            return true
        }

        val collected = ArrayList<String>()
        val seen = HashSet<String>()
        var visited = 0
        fun visit(node: AccessibilityNodeInfo, depth: Int) {
            if (depth > 24 || visited >= 500 || collected.sumOf { it.length } >= 8000) return
            visited++
            if (!node.isVisibleToUser || node.isPassword) return
            // Do not read text from editable fields (which may contain private drafts).
            if (!node.isEditable) {
                val value = node.text?.toString()?.trim().orEmpty()
                if (value.length >= 2 && seen.add(value)) collected.add(value)
                val description = node.contentDescription?.toString()?.trim().orEmpty()
                if (description.length >= 3 && seen.add(description)) collected.add(description)
            }
            for (index in 0 until node.childCount) {
                val child = runCatching { node.getChild(index) }.getOrNull() ?: continue
                try { visit(child, depth + 1) } finally { runCatching { child.recycle() } }
                if (visited >= 500 || collected.sumOf { it.length } >= 8000) break
            }
        }

        try { visit(root, 0) } finally { runCatching { root.recycle() } }
        val text = collected.joinToString(". ").take(8000)
        if (text.isBlank()) {
            lastCapturedScreenText = null
            onScreenText?.invoke("متن قابل‌خواندنی در صفحه پیدا نکردم؛ ممکن است برنامه متن را در اختیار سرویس دسترس‌پذیری نگذارد.")
        } else {
            lastCapturedScreenText = text
            onScreenText?.invoke(text)
        }
        return true
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
            pendingSms = null
        }
        super.onDestroy()
    }

    companion object {
        @Volatile private var instance: AssistantAccessibilityService? = null
        @Volatile private var lastCapturedScreenText: String? = null
        @Volatile private var pendingSms: PendingSms? = null
        @Volatile var onScreenText: ((String) -> Unit)? = null

        internal fun isRecipientField(viewId: String?, description: String?): Boolean {
            val identity = "${viewId.orEmpty()} ${description.orEmpty()}".lowercase()
            return listOf("recipient", "address", "گیرنده", "مخاطب")
                .any { identity.contains(it) }
        }

        internal fun isMessageComposer(
            viewId: String?,
            description: String?,
            hint: String?
        ): Boolean {
            if (isRecipientField(viewId, description)) return false
            val identity = "${viewId.orEmpty()} ${description.orEmpty()} ${hint.orEmpty()}".lowercase()
            return listOf("message", "compose", "sms_body", "text_input", "پیام", "متن پیام")
                .any { identity.contains(it) }
        }

        fun lastReadText(): String? = lastCapturedScreenText

        fun queueConfirmedSmsSend(number: String, body: String): Boolean {
            val service = instance ?: return false
            if (number.isBlank() || body.isBlank() ||
                Telephony.Sms.getDefaultSmsPackage(service) == null
            ) return false
            pendingSms = PendingSms(number, body.take(8000), SystemClock.elapsedRealtime() + 30_000L)
            return true
        }

        fun requestReadScreen(): Boolean {
            val service = instance ?: return false
            return service.readVisibleScreen()
        }
    }
}
