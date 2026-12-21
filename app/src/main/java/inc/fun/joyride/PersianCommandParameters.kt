package inc.`fun`.joyride

/** Parses spoken Persian timer durations; rejects missing or over-24-hour values. */
object PersianCommandParameters {
    private val numbers = mapOf(
        "صفر" to 0, "یک" to 1, "اول" to 1, "دو" to 2, "سه" to 3,
        "چهار" to 4, "پنج" to 5, "شش" to 6, "هفت" to 7, "هشت" to 8,
        "نه" to 9, "ده" to 10, "یازده" to 11, "دوازده" to 12,
        "سیزده" to 13, "چهارده" to 14, "پانزده" to 15, "شانزده" to 16,
        "هفده" to 17, "هجده" to 18, "نوزده" to 19, "بیست" to 20,
        "سی" to 30, "چهل" to 40, "پنجاه" to 50, "شصت" to 60,
        "هفتاد" to 70, "هشتاد" to 80, "نود" to 90
    )

    private fun numberValue(value: String): Long? {
        value.toLongOrNull()?.let { return it }
        numbers[value]?.toLong()?.let { return it }
        val parts = value.split(" و ")
        if (parts.size != 2) return null
        val tens = numbers[parts[0]] ?: return null
        val units = numbers[parts[1]] ?: return null
        if (tens !in 20..90 || tens % 10 != 0 || units !in 1..9) return null
        return (tens + units).toLong()
    }

    /** Parses an explicit media-volume percentage; values outside 0..100 are rejected. */
    fun parsePercentage(input: String): Int? {
        val text = PersianTextNormalizer.normalize(input)
        val spokenNumbers = numbers.keys.sortedByDescending { it.length }
            .joinToString("|") { Regex.escape(it) }
        val match = Regex(
            """(?<![\p{L}\d])(\d{1,3}|$spokenNumbers)\s*(?:درصد|%)(?![\p{L}])"""
        ).find(text) ?: return null
        return numberValue(match.groupValues[1])?.toInt()?.takeIf { it in 0..100 }
    }

    /** Parses a spoken alarm clock time; the caller must resolve AM/PM when needed. */
    fun parseAlarmTime(input: String): Pair<Int, Int>? {
        val text = PersianTextNormalizer.normalize(input)
        val numberWords = numbers.keys.sortedByDescending { it.length }
            .joinToString("|") { Regex.escape(it) }
        val unitWords = listOf("یک", "اول", "دو", "سه", "چهار", "پنج", "شش", "هفت", "هشت", "نه")
            .joinToString("|") { Regex.escape(it) }
        val tensWords = listOf("بیست", "سی", "چهل", "پنجاه", "شصت", "هفتاد", "هشتاد", "نود")
            .joinToString("|") { Regex.escape(it) }
        val spokenNumber = "(?:(?:(?:$tensWords)\\s+و\\s+(?:$unitWords))|$numberWords)"
        val pattern = Regex(
            """(?<![\p{L}\d])(?:ساعت\s*)?(\d{1,2}|$spokenNumber)(?::(\d{1,2}))?(?:\s+و\s+(نیم|ربع|سه\s+ربع))?(?:\s+و\s+($spokenNumber))?(?![\p{L}\d])"""
        )
        val match = pattern.find(text) ?: return null
        val hour = numberValue(match.groupValues[1])?.toInt() ?: return null
        val spokenMinute = when (match.groupValues[3].replace(Regex("\\s+"), " ").trim()) {
            "نیم" -> 30
            "ربع" -> 15
            "سه ربع" -> 45
            else -> match.groupValues[4].takeIf { it.isNotBlank() }
                ?.let { numberValue(it)?.toInt() }
        }
        val minute = match.groupValues[2].takeIf { it.isNotBlank() }?.toIntOrNull()
            ?: spokenMinute ?: 0
        if (hour !in 0..23 || minute !in 0..59) return null
        return hour to minute
    }

    data class CalendarEventDetails(
        val title: String,
        val dayOffset: Int?,
        val time: Pair<Int, Int>?
    )

    /** Extracts a short event title and only explicit relative date/time details. */
    fun parseCalendarEvent(input: String): CalendarEventDetails? {
        var text = PersianTextNormalizer.normalize(input)
        if (text.isBlank()) return null
        val dayOffset = when {
            PersianIntentEngine.containsPhrase(text, "پس فردا") -> 2
            PersianIntentEngine.containsPhrase(text, "فردا") -> 1
            PersianIntentEngine.containsPhrase(text, "امروز") -> 0
            else -> null
        }
        val hasClockWord = PersianIntentEngine.containsPhrase(text, "ساعت")
        val time = if (hasClockWord) parseAlarmTime(text) else null
        val numberWords = numbers.keys.sortedByDescending { it.length }
            .joinToString("|") { Regex.escape(it) }
        val spokenNumber = "(?:(?:بیست|سی|چهل|پنجاه|شصت|هفتاد|هشتاد|نود)\\s+و\\s+(?:یک|دو|سه|چهار|پنج|شش|هفت|هشت|نه)|$numberWords)"
        text = text.replace(
            Regex("""ساعت\s*(?:\d{1,2}(?::\d{1,2})?|$spokenNumber)(?:\s+(?:صبح|شب|عصر|ظهر))?"""),
            " "
        )
        text = text.replace(Regex("""(?<![\p{L}])(?:پس\s+فردا|فردا|امروز)(?![\p{L}])"""), " ")
        listOf(
            "لطفا", "لطفاً", "یادم بنداز", "یادآوری کن", "یادم باشه", "یادت باشه", "یادآورم کن", "یادآور شو", "در تقویم", "توی تقویم", "تو تقویم",
            "رویداد", "قرار ملاقات", "ثبت کن", "اضافه کن", "ایجاد کن",
            "بذار", "بگذار", "تنظیم کن", "برای", "رو", "را"
        ).forEach { phrase ->
            text = text.replace(Regex("""(?<![\p{L}])""" + Regex.escape(phrase) + """(?![\p{L}])"""), " ")
        }
        val title = text.replace(Regex("""[،,;؛.!؟?]+"""), " ")
            .replace(Regex("""\s+"""), " ").trim()
        if (title.isBlank() || title.length > 100) return null
        return CalendarEventDetails(title, dayOffset, time)
    }

    fun parseTimerSeconds(input: String): Int? {
        val text = PersianTextNormalizer.normalize(input)
        if (text.isBlank()) return null
        val unitWords = listOf("یک", "اول", "دو", "سه", "چهار", "پنج", "شش", "هفت", "هشت", "نه")
            .joinToString("|") { Regex.escape(it) }
        val tensWords = listOf("بیست", "سی", "چهل", "پنجاه", "شصت", "هفتاد", "هشتاد", "نود")
            .joinToString("|") { Regex.escape(it) }
        val compoundNumber = "(?:$tensWords)\\s+و\\s+(?:$unitWords)"
        val simpleNumbers = numbers.keys.sortedByDescending { it.length }
            .joinToString("|") { Regex.escape(it) }
        val numberPattern = "(\\d+|نیم|$compoundNumber|$simpleNumbers)"
        val durationPattern = Regex(numberPattern + "\\s*(ساعت|دقیقه|ثانیه)")
        var total = 0L
        var found = false
        durationPattern.findAll(text).forEach { match ->
            val amount = if (match.groupValues[1] == "نیم") 0.5 else
                numberValue(match.groupValues[1])?.toDouble() ?: return null
            val multiplier = when (match.groupValues[2]) {
                "ساعت" -> 3600.0
                "دقیقه" -> 60.0
                else -> 1.0
            }
            val seconds = (amount * multiplier).toLong()
            if (seconds <= 0L || seconds > 86_400L || total > 86_400L - seconds) return null
            total += seconds
            found = true
        }
        val halfHourAlreadyParsed = durationPattern.findAll(text)
            .any { it.groupValues[1] == "نیم" }
        if (!halfHourAlreadyParsed && Regex("ساعت\\s+و\\s+نیم").containsMatchIn(text)) {
            if (total > 86_400L - 1800L) return null
            total += 1800
            found = true
        } else if (!halfHourAlreadyParsed &&
            Regex("دقیقه\\s+و\\s+نیم").containsMatchIn(text)
        ) {
            if (total > 86_400L - 30L) return null
            total += 30
            found = true
        }
        if (!found) {
            val amount = Regex("\\d+").find(text)?.value?.toLongOrNull()
                ?: numbers.entries.firstOrNull { (word, _) ->
                    Regex("(?<![\\p{L}])" + Regex.escape(word) + "(?![\\p{L}])").containsMatchIn(text)
                }?.value?.toLong()
                ?: return null
            total = amount * 60L
        }
        return total.takeIf { it in 1L..86_400L }?.toInt()
    }
}

/** Recognizes common formal and colloquial Persian questions about today's date and current time. */
object PersianDateTimeIntent {
    private val dateQuestions = listOf(
        "امروز چندمه", "چندمه امروز", "امروز چندم", "امروز چندم ماهه",
        "امروز چندم ماه است", "تاریخ امروز", "تاریخ امروز چیه", "تاریخ امروز رو بگو",
        "تاریخ شمسی امروز", "امروز چه تاریخیه", "امروز چه تاریخی است",
        "امروز چه تاریخی داریم", "امروز تاریخ چنده", "امروز تاریخ چندمه",
        "امروز چه روزیه", "امروز چه روزی", "امروز چند شنبه", "امروز چندشنبه",
        "امروز روز چنده", "امروز چه روزی از هفته است", "امروز چه روزی هست",
        "امروز چه روزی از ماهه", "روز هفته امروز"
    )
    private val timeQuestions = listOf(
        "ساعت چنده", "ساعت چند است", "ساعت چند هست", "ساعت چند شده",
        "چه ساعتی شده", "ساعت فعلی", "ساعت الان چنده", "الان ساعت چنده",
        "الان ساعت چند هست", "الان چه ساعتیه", "الان ساعت چند", "الان چند است",
        "ساعت الان", "وقت چنده", "زمان الان چیه", "زمان الان چنده",
        "الان زمان چنده", "ساعت به چنده", "ساعت رو بگو", "ساعت را بگو",
        "الان ساعت رو بگو", "الان ساعت را بگو"
    )

    fun isDateQuestion(input: String): Boolean =
        dateQuestions.any { PersianIntentEngine.containsPhrase(input, it) }

    fun isTimeQuestion(input: String): Boolean =
        timeQuestions.any { PersianIntentEngine.containsPhrase(input, it) }
}

