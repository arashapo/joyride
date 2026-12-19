package inc.`fun`.joyride

import java.util.Locale

/** Resolves an installed app only when its label match is unambiguous. */
object InstalledAppMatcher {
    sealed class Result {
        data class Found(val packageName: String) : Result()
        object Ambiguous : Result()
        object NotFound : Result()
    }

    fun resolve(query: String, apps: List<Pair<String, String>>): Result {
        val normalizedQuery = PersianIntentEngine.canonicalize(query)
            .removePrefix("برنامه ")
            .removeSuffix(" را")
            .trim()
            .lowercase(Locale.ROOT)
        if (normalizedQuery.isBlank()) return Result.NotFound

        val normalizedApps = apps.mapNotNull { (packageName, label) ->
            val normalizedLabel = PersianIntentEngine.canonicalize(label).trim().lowercase(Locale.ROOT)
            if (packageName.isBlank() || normalizedLabel.isBlank()) null
            else packageName to normalizedLabel
        }

        val exact = normalizedApps.filter { it.second == normalizedQuery }
        if (exact.size == 1) return Result.Found(exact.first().first)
        if (exact.size > 1) return Result.Ambiguous

        val prefix = normalizedApps.filter { it.second.startsWith(normalizedQuery) }
        return when (prefix.size) {
            1 -> Result.Found(prefix.first().first)
            0 -> Result.NotFound
            else -> Result.Ambiguous
        }
    }
}
