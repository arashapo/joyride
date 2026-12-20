package inc.`fun`.joyride

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Reads visible text only after an explicit voice request.
 * No screen events or extracted text are stored or transmitted.
 */
class AssistantAccessibilityService : AccessibilityService() {
    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Deliberately do not inspect or retain background accessibility events.
    }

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
            onScreenText?.invoke("متن قابل‌خواندنی در صفحه پیدا نکردم؛ ممکن است برنامه متن را در اختیار سرویس دسترس‌پذیری نگذارد.")
        } else {
            onScreenText?.invoke(text)
        }
        return true
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    companion object {
        @Volatile private var instance: AssistantAccessibilityService? = null
        @Volatile var onScreenText: ((String) -> Unit)? = null

        fun requestReadScreen(): Boolean {
            val service = instance ?: return false
            return service.readVisibleScreen()
        }
    }
}
