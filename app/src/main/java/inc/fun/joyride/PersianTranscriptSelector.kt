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
            val actionParameter = when (parsed.target) {
                PersianCommandUnderstanding.Target.VOLUME,
                PersianCommandUnderstanding.Target.BRIGHTNESS ->
                    PersianCommandParameters.parseVolumePercent(candidate)
                        ?.toString() ?: PersianIntentEngine.canonicalize(candidate)
                PersianCommandUnderstanding.Target.ALARM -> {
                    val time = PersianCommandParameters.parseAlarmTime(candidate)
                    if (time == null) PersianIntentEngine.canonicalize(candidate) else {
                        val hour = PersianCommandParameters.resolveAlarmHour(time.first, candidate)
                        "${hour ?: "ambiguous:${time.first}"}:${time.second}"
                    }
                }
                PersianCommandUnderstanding.Target.TIMER ->
                    PersianCommandParameters.parseTimerSeconds(candidate)
                        ?.toString() ?: PersianIntentEngine.canonicalize(candidate)
                else -> ""
            }
            val signature = when (parsed.kind) {
                PersianCommandUnderstanding.Kind.ACTION ->
                    "ACTION:${parsed.target}:${parsed.operation}:$actionParameter"
                PersianCommandUnderstanding.Kind.QUESTION -> "QUESTION"
                PersianCommandUnderstanding.Kind.NEGATED -> "NEGATED"
                PersianCommandUnderstanding.Kind.AMBIGUOUS -> "AMBIGUOUS"
                PersianCommandUnderstanding.Kind.SEARCH ->
                    "SEARCH:${PersianIntentEngine.extractSearchQuery(candidate)}"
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
        val bestScore = ranked.maxOf { it.score }
        // If ASR alternatives imply different actionable requests, do not choose
        // one merely because its phrase happens to score slightly higher.
        val meaningful = ranked.filter { it.score > 0 }
        if (meaningful.any { it.score >= 80 } &&
            meaningful.map { it.signature }.distinct().size > 1
        ) return null
        // If every alternative is unknown, their order is not evidence of intent.
        if (bestScore == 0) return null
        val best = ranked.filter { it.score == bestScore }
        if (best.map { it.signature }.distinct().size > 1) return null
        return best.first().text
    }
}
