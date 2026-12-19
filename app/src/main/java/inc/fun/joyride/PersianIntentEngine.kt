package inc.`fun`.joyride

/**
 * Conservative language guard. It deliberately refuses ambiguous negative
 * commands instead of accidentally executing the opposite operation.
 */
object PersianIntentEngine {
    private val negations = listOf(
        "نکن", "نکنه", "انجام نده", "باز نکن", "اجرا نکن", "فعال نکن",
        "غیرفعال نکن", "خاموش نکن", "روشن نکن", "حذف نکن", "پاک نکن",
        "تغییر نده", "نباید", "نمیخوام", "نمی خواهم", "نمی‌خواهم"
    )

    fun isExplicitlyNegated(normalizedText: String): Boolean {
        val text = PersianTextNormalizer.normalize(normalizedText)
        return negations.any { text.contains(PersianTextNormalizer.normalize(it)) }
    }

    fun extractSearchQuery(normalizedText: String): String {
        val text = PersianTextNormalizer.normalize(normalizedText)
        val prefixes = listOf("درباره", "برای", "در مورد")
        val markers = listOf("جستجو کن", "جستجو", "سرچ کن", "سرچ", "گوگل کن")
        val marker = markers.firstOrNull { text.contains(it) } ?: return ""
        val after = text.substringAfter(marker).trim()
        val before = text.substringBefore(marker).trim()
        var query = if (after.isNotBlank()) after else before
        prefixes.forEach { prefix -> query = query.removePrefix("$prefix ").trim() }
        return query
    }

    fun isAppLaunchRequest(normalizedText: String): Boolean {
        val text = PersianTextNormalizer.normalize(normalizedText)
        return text.startsWith("باز کن ") || text.startsWith("اجرا کن ") ||
            text.endsWith(" باز کن") || text.endsWith(" اجرا کن")
    }
}
