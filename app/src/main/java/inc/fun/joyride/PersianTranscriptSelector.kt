package inc.`fun`.joyride

/**
 * Chooses between Android speech-recognition hypotheses conservatively.
 * Free-form questions keep the recognizer's first hypothesis. For actionable
 * commands, a clear best candidate wins; conflicting equal candidates are
 * rejected so the UI can ask the user to repeat instead of guessing.
 */
object PersianTranscriptSelector {
    private val actionGroups = listOf(
        "وای فای", "بلوتوث", "دوربین", "تنظیمات", "موقعیت مکانی",
        "باتری", "هات اسپات", "زبان گوشی", "تاریخ", "حریم خصوصی",
        "آلارم", "آهنگ", "نقشه", "جستجو", "صدای بیشتر",
        "صدای کمتر", "روشنایی"
    )

    private val actionVerbs = listOf(
        "باز کن", "بازش کن", "اجرا کن", "روشن کن", "خاموش کن",
        "فعال کن", "غیرفعال کن", "زیاد کن", "کم کن", "افزایش بده",
        "کاهش بده", "بگیر", "پخش کن", "جستجو کن", "سرچ کن"
    )

    private data class Candidate(
        val text: String,
        val score: Int,
        val signature: String
    )

    fun select(hypotheses: List<String>): String? {
        val candidates = hypotheses
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { PersianIntentEngine.canonicalize(it) }
        if (candidates.isEmpty()) return null
        if (candidates.size == 1) return candidates.first()

        val ranked = candidates.map { candidate ->
            val normalized = PersianIntentEngine.canonicalize(candidate)
            val matchedGroups = actionGroups.filter { PersianIntentEngine.matchesAny(normalized, it) }
            val verbs = actionVerbs.count { PersianIntentEngine.containsPhrase(normalized, it) }
            val score = if (matchedGroups.isEmpty()) 0 else 10 + verbs * 2 + matchedGroups.size
            Candidate(candidate, score, matchedGroups.joinToString("|"))
        }

        val bestScore = ranked.maxOf { it.score }
        if (bestScore == 0) return candidates.first()

        val best = ranked.filter { it.score == bestScore }
        if (best.map { it.signature }.distinct().size > 1) return null
        return best.first().text
    }
}
