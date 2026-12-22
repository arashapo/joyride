package inc.`fun`.joyride

/** Conservative parser for listing and cancelling locally scheduled reminders. */
object ReminderCommandParser {
    enum class Action { LIST, CANCEL_ALL, CANCEL_MATCHING, CANCEL_NEEDS_TITLE, NONE }
    data class Request(val action: Action, val titleQuery: String = "")

    fun parse(input: String): Request {
        val text = PersianIntentEngine.canonicalize(input)
        val listPhrases = listOf(
            "یادآوری ها رو بخون", "یادآوری ها را بخوان",
            "فهرست یادآوری ها", "چه یادآوری هایی دارم",
            "یادآوری های من", "یادآوری هام رو بخون"
        )
        if (listPhrases.any { PersianIntentEngine.containsPhrase(text, it) }) {
            return Request(Action.LIST)
        }
        val hasReminder = PersianIntentEngine.containsPhrase(text, "یادآوری")
        val hasCancel = listOf("لغو کن", "حذف کن", "کنسل کن", "پاک کن").any {
            PersianIntentEngine.containsPhrase(text, it)
        } || Regex("""^(?:لطفا\\s+)?(?:لغو|حذف|کنسل|پاک)\\s+یاداوری(?:\\s|$)""")
            .containsMatchIn(text)
        if (!hasReminder || !hasCancel) return Request(Action.NONE)
        if (PersianIntentEngine.matchesAny(text, "همه", "تمام", "همگی", "همه یادآوری ها", "تمام یادآوری ها")) {
            return Request(Action.CANCEL_ALL)
        }
        val title = text
            .replace(Regex("""^(?:لطفا\s+)?(?:لغو|حذف|کنسل|پاک)\s+یاداوری\s*"""), "")
            .replace(Regex("""^یاداوری\s*"""), "")
            .replace(Regex("""\s*(?:را|رو)\s*(?:لغو|حذف|کنسل|پاک)\s*کن$"""), "")
            .replace(Regex("""\s*(?:لغو|حذف|کنسل|پاک)\s*کن$"""), "")
            .trim()
        if (title.isBlank()) return Request(Action.CANCEL_NEEDS_TITLE)
        return Request(Action.CANCEL_MATCHING, title)
    }
}
