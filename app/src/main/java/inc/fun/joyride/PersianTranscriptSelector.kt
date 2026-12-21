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
        // Never let a high-scoring action override another plausible
        // transcript that negates it, asks a question, or expresses a
        // different supported intent. Unclassified noise remains ignorable.
        val actionable = ranked.filter { it.signature.startsWith("ACTION:") }
        if (actionable.map { it.signature }.distinct().size > 1) return null
        if (actionable.isNotEmpty() && ranked.any {
                it.signature !in actionable.map(Ranked::signature) &&
                    it.signature != "UNKNOWN"
            }
        ) return null

        val bestScore = ranked.maxOf { it.score }
        if (bestScore == 0) return candidates.first()
        val best = ranked.filter { it.score == bestScore }
        if (best.map { it.signature }.distinct().size > 1) return null
        return best.first().text
    }
}
