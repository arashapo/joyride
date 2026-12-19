package inc.`fun`.joyride

/**
 * Selects speech-recognition alternatives by semantic intent rather than a
 * short hard-coded keyword list. Conflicting actions are never guessed.
 */
object PersianTranscriptSelector {
    fun select(hypotheses: List<String>): String? {
        val candidates = hypotheses.map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { PersianIntentEngine.canonicalize(it) }
        if (candidates.isEmpty()) return null
        if (candidates.size == 1) return candidates.first()

        data class Ranked(val text: String, val signature: String, val score: Int)
        val ranked = candidates.map { candidate ->
            val parsed = PersianCommandUnderstanding.understand(candidate)
            val signature = when (parsed.kind) {
                PersianCommandUnderstanding.Kind.ACTION -> "ACTION:${parsed.target}:${parsed.operation}"
                PersianCommandUnderstanding.Kind.QUESTION -> "QUESTION"
                PersianCommandUnderstanding.Kind.NEGATED -> "NEGATED"
                PersianCommandUnderstanding.Kind.AMBIGUOUS -> "AMBIGUOUS"
                PersianCommandUnderstanding.Kind.SEARCH -> "SEARCH"
                PersianCommandUnderstanding.Kind.APP_LAUNCH -> "APP_LAUNCH"
                else -> "UNKNOWN"
            }
            val score = when (parsed.kind) {
                PersianCommandUnderstanding.Kind.ACTION -> 100 + (parsed.confidence * 10).toInt()
                PersianCommandUnderstanding.Kind.APP_LAUNCH -> 90
                PersianCommandUnderstanding.Kind.SEARCH -> 80
                PersianCommandUnderstanding.Kind.QUESTION -> 40
                PersianCommandUnderstanding.Kind.NEGATED -> 35
                PersianCommandUnderstanding.Kind.AMBIGUOUS -> 20
                else -> 0
            }
            Ranked(candidate, signature, score)
        }
        val bestScore = ranked.maxOf { it.score }
        // If every alternative is unknown, their order is not evidence of intent.
        // Ask the user to repeat instead of executing an arbitrary first transcript.
        if (bestScore == 0) return null
        val best = ranked.filter { it.score == bestScore }
        if (best.map { it.signature }.distinct().size > 1) return null
        return best.first().text
    }
}
