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
                PersianCommandUnderstanding.Kind.SEARCH -> {
                    val query = PersianIntentEngine.extractSearchQuery(candidate)
                    "SEARCH:${query.ifBlank { PersianIntentEngine.canonicalize(candidate) }}"
                }
                PersianCommandUnderstanding.Kind.APP_LAUNCH ->
                    "APP_LAUNCH:${PersianIntentEngine.canonicalize(candidate)}"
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
        // Ignore unclassified noise, but never let one supported meaning
        // override another plausible, semantically different transcript.
        val meaningfulSignatures = ranked
            .map { it.signature }
            .filter { it != "UNKNOWN" }
            .distinct()
        if (meaningfulSignatures.size > 1) return null

        val bestScore = ranked.maxOf { it.score }
        if (bestScore == 0) return candidates.first()
        val best = ranked.filter { it.score == bestScore }
        if (best.map { it.signature }.distinct().size > 1) return null
        return best.first().text
    }
}
