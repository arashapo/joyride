package inc.`fun`.joyride

/** Parses bounded numeric and spoken Persian command parameters. */
object PersianCommandParameters {
    private val numbers = mapOf(
        "صفر" to 0, "یک" to 1, "اول" to 1, "دو" to 2, "سه" to 3,
        "چهار" to 4, "پنج" to 5, "شش" to 6, "هفت" to 7, "هشت" to 8,
        "نه" to 9, "ده" to 10, "یازده" to 11, "دوازده" to 12,
        "سیزده" to 13, "چهارده" to 14, "پانزده" to 15, "شانزده" to 16,
        "هفده" to 17, "هجده" to 18, "نوزده" to 19, "بیست" to 20,
        "سی" to 30, "چهل" to 40, "پنجاه" to 50, "شصت" to 60,
        "هفتاد" to 70, "هشتاد" to 80, "نود" to 90,
        "صد" to 100, "دویست" to 200, "سیصد" to 300, "چهارصد" to 400,
        "پانصد" to 500, "ششصد" to 600, "هفتصد" to 700,
        "هشتصد" to 800, "نهصد" to 900
    )

    private fun numberValue(value: String): Long? {
        value.toLongOrNull()?.let { return it }
        numbers[value]?.toLong()?.let { return it }
        val parts = value.split(Regex("\\s+و\\s+")).map { it.trim() }
        if (parts.size !in 2..3 || parts.any { it.isEmpty() }) return null
        val values = parts.map { numbers[it] ?: return null }
        return when {
            values.size == 2 && values[0] in 100..900 && values[0] % 100 == 0 && values[1] in 1..99 -> (values[0] + values[1]).toLong()
            values.size == 2 && values[0] in 20..90 && values[0] % 10 == 0 && values[1] in 1..9 -> (values[0] + values[1]).toLong()
            values.size == 3 && values[0] in 100..900 && values[0] % 100 == 0 && values[1] in 20..90 && values[1] % 10 == 0 && values[2] in 1..9 -> (values[0] + values[1] + values[2]).toLong()
            else -> null
        }
    }

    /** Regex fragment for bounded Persian number words, including hundreds. */
    private fun spokenNumberPattern(): String {
        val atoms = numbers.keys.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }
        return "(?:$atoms)(?:\\s+و\\s+(?:$atoms)){0,2}"
    }

    private fun hasPeriod(text: String, period: String): Boolean =
        PersianIntentEngine.containsPhrase(text, period)

    /** Parses a spoken alarm clock time; the caller must resolve AM/PM when needed. */
    fun parseAlarmTime(input: String): Pair<Int, Int>? {
        val text = PersianTextNormalizer.normalize(input)
        // Do not mistake ordinal words such as «اول» in «اول صفحه آلارم را باز کن»
        // for an alarm time. A clock cue, numeric clock separator, or half-hour cue is required.
        val hasClockCue = Regex("""(?:ساعت|\d{1,2}:\d{2}|\sو\sنیم|صبح|ظهر|عصر|شب)""").containsMatchIn(text)
        if (!hasClockCue) return null
        val spokenNumber = spokenNumberPattern()
        val halfHourPattern = Regex(
            """(?<![\p{L}\d])(?:ساعت\s*)?(\d{1,2}|$spokenNumber)\s+و\s+نیم(?![\p{L}\d])"""
        )
        val halfHourMatch = halfHourPattern.find(text)
        if (halfHourMatch != null) {
            val halfHour = numberValue(halfHourMatch.groupValues[1])?.toInt() ?: return null
            if (halfHour !in 0..23) return null
            return halfHour to 30
        }
        val pattern = Regex(
            """(?<![\p{L}\d])(?:ساعت\s*)?(\d{1,2}|$spokenNumber)(?::(\d{1,2}))?(?![\p{L}\d])"""
        )
        val match = pattern.find(text) ?: return null
        val hour = numberValue(match.groupValues[1])?.toInt() ?: return null
        val minute = match.groupValues[2].takeIf { it.isNotBlank() }?.toIntOrNull() ?: 0
        if (hour !in 0..23 || minute !in 0..59) return null
        return hour to minute
    }

    /**
     * Resolves a spoken 12-hour alarm hour without guessing AM/PM.
     * Explicit afternoon/evening hours are converted to 24-hour time.
     */
    fun resolveAlarmHour(hour: Int, input: String): Int? {
        if (hour !in 0..23) return null
        val text = PersianTextNormalizer.normalize(input)
        val isMorning = PersianCommandParameters.hasPeriod(text, "صبح")
        val isNight = PersianCommandParameters.hasPeriod(text, "شب")
        val isAfternoon = PersianCommandParameters.hasPeriod(text, "عصر")
        val isNoon = PersianCommandParameters.hasPeriod(text, "ظهر")
        val periodCount = listOf(isMorning, isNight, isAfternoon, isNoon).count { it }
        if (periodCount > 1) return null
        if (hour in 1..12 && periodCount == 0) return null

        // Reject contradictory combinations instead of silently preserving an
        // impossible 24-hour value (for example, 19:00 in the morning).
        if (hour in 13..23 && isMorning) return null
        if (hour in 13..18 && isNight) return null
        if (hour in 14..23 && isNoon) return null
        if (hour == 0 && periodCount > 0) return null

        return when {
            hour == 12 && (isMorning || isNight) -> 0
            hour in 1..11 && (isNight || isAfternoon || isNoon) -> hour + 12
            else -> hour
        }
    }

    /** Parses an explicit Persian volume percentage from digits or spoken numbers. */
    fun parseVolumePercent(input: String): Int? {
        val text = PersianTextNormalizer.normalize(input)
        val spokenNumber = spokenNumberPattern()
        val match = Regex(
            "(?<![\\p{L}\\d])(\\d{1,3}|$spokenNumber)\\s*(?:درصد|٪|%)"
        ).find(text) ?: return null
        val value = numberValue(match.groupValues[1])?.toInt() ?: return null
        return value.takeIf { it in 0..100 }
    }

    fun parseTimerSeconds(input: String): Int? {
        val text = PersianTextNormalizer.normalize(input)
        if (text.isBlank()) return null
        val spokenNumber = spokenNumberPattern()
        val numberAtom = "(?:\\d+|نیم|${numbers.keys.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }})"
        val durationPattern = Regex("($numberAtom(?:\\s+و\\s+$numberAtom){0,2})\\s*(ساعت|دقیقه|ثانیه)")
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
            // A bare ordinal such as «اول» in «اول صفحه تایمر را باز کن»
            // is not a duration. Implicit minutes are accepted only when a
            // number is explicitly attached to the timer request.
            val timerNumber = Regex(
                """(?:تایمر|زمان\s+سنج|شمارش\s+معکوس)\s+(?:(?:را|رو)\s+)?(?:روی\s+)?(\d+|$spokenNumber)(?![\p{L}])"""
            ).find(text)?.groupValues?.get(1) ?: return null
            val amount = numberValue(timerNumber)?.toLong() ?: return null
            total = amount * 60L
        }
        return total.takeIf { it in 1L..86_400L }?.toInt()
    }


    data class Extracted(
        val appName: String? = null,
        val recipient: String? = null,
        val number: String? = null,
        val numericValue: Int? = null,
        val percent: Int? = null,
        val alarmTime: Pair<Int, Int>? = null,
        val timerSeconds: Int? = null,
        val destination: String? = null,
        val condition: String? = null,
        val orderedSteps: List<String> = emptyList()
    )

    /** Parses a standalone numeric value, including common spoken Persian numbers. */
    fun parseSpokenNumber(input: String): Int? {
        val text = PersianTextNormalizer.normalize(input)
        Regex("""(?<![\p{L}\d])(\d{1,6})(?![\p{L}\d])""").find(text)?.value?.toIntOrNull()?.let { return it }
        val match = Regex("""(?<![\p{L}])(${spokenNumberPattern()})(?![\p{L}])""").find(text) ?: return null
        return numberValue(match.groupValues[1])?.takeIf { it <= Int.MAX_VALUE }?.toInt()
    }

    /** Extracts an app label from explicit launch wording, not arbitrary nouns. */
    fun extractAppName(input: String): String? {
        var text = PersianIntentEngine.canonicalize(input)
        if (!PersianIntentEngine.isAppLaunchRequest(text)) return null
        val parsedDeviceCommand = PersianCommandUnderstanding.understand(text)
        if (parsedDeviceCommand.kind == PersianCommandUnderstanding.Kind.ACTION &&
            parsedDeviceCommand.target != null
        ) return null
        if (listOf("همون", "همان", "اونو", "همونو", "قبلی", "اون یکی").any {
                PersianIntentEngine.containsPhrase(text, it)
            }) return null
        val prefixes = listOf(
            "لطفاً ", "لطفا ", "می شود ", "می خواهم ", "می توانی ",
            "میتوانی ", "خواهشمندم ", "برام ", "برای من "
        )
        var changed = true
        while (changed) {
            changed = false
            prefixes.firstOrNull { text.startsWith(it) }?.let {
                text = text.removePrefix(it).trimStart()
                changed = true
            }
        }
        listOf("برنامه ", "اپلیکیشن ", "اپ ").firstOrNull { text.startsWith(it) }?.let {
            text = text.removePrefix(it)
        }
        if (text.startsWith("برو توی ")) text = text.removePrefix("برو توی ")
        else if (text.startsWith("برو تو ")) text = text.removePrefix("برو تو ")
        else if (text.startsWith("برو داخل ")) text = text.removePrefix("برو داخل ")
        else if (text.startsWith("وارد ") && text.endsWith(" شو")) {
            text = text.removePrefix("وارد ").removeSuffix(" شو")
        }
        val suffixes = listOf(
            " را برای من باز کن", " را برام باز کن", " را برای من باز کنی", " را برام باز کنی", " را باز کن", " را بازش کن",
            " را باز کنی", " را باز کنید", " را باز نمایید", " را اجرا کن",
            " را اجرا کنید", " را اجرا کنم", " را بیار بالا", " را بیاور بالا",
            " را نمایش بده", " را نشون بده", " باز کن", " باز کنی", " باز کنید",
            " اجرا کن", " اجرا کنید", " بیار بالا", " بیاور بالا", " نشون بده",
            " نمایش بده", " لطفا", " لطفاً"
        )
        suffixes.firstOrNull { text.endsWith(it) }?.let { text = text.removeSuffix(it) }
        text = text.replace(Regex("""\s+(?:لطفا|لطفاً)$"""), "")
            .removeSuffix(" را").removeSuffix(" رو").trim()
        return text.takeIf { it.isNotBlank() && it.length <= 80 }
    }

    /** Parses a numbered spoken choice such as «دومی» without guessing. */
    fun parseContactChoiceIndex(input: String): Int? {
        val text = PersianIntentEngine.canonicalize(input)
        val choices = listOf(
            listOf("اولی", "اول", "شماره یک", "شماره ۱", "گزینه اول"),
            listOf("دومی", "دوم", "شماره دو", "شماره ۲", "گزینه دوم"),
            listOf("سومی", "سوم", "شماره سه", "شماره ۳", "گزینه سوم"),
            listOf("چهارمی", "چهارم", "شماره چهار", "شماره ۴", "گزینه چهارم"),
            listOf("پنجمی", "پنجم", "شماره پنج", "شماره ۵", "گزینه پنجم")
        )
        return choices.indexOfFirst { variants ->
            variants.any { PersianIntentEngine.containsPhrase(text, it) }
        }.takeIf { it >= 0 }
    }

    /** Returns only message text explicitly enclosed in quotation marks. */
    fun extractQuotedMessageBody(input: String): String? {
        val patterns = listOf(
            Regex("""«([^»]+)»"""),
            Regex("""“([^”]+)”"""),
            Regex("""\"([^"]+)\""""),
            Regex("""'([^']+)'""")
        )
        return patterns.firstNotNullOfOrNull { pattern ->
            pattern.find(input)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
        }
    }

    /**
     * Extracts a message body from speech-like Persian, even when ASR omitted
     * quotation marks. The recipient and send verb delimit the body; ambiguous
     * or unbounded text is rejected rather than guessed.
     */
    /** Extracts structured command parameters from the original Persian utterance. */
    fun extract(input: String): Extracted {
        val text = PersianIntentEngine.canonicalize(input)
        val app = extractAppName(input)
        val isMapsRequest = listOf("مسیریاب", "مسیریابی", "نقشه", "گوگل مپس", "نقشه گوگل").any {
            PersianIntentEngine.containsPhrase(text, it)
        }
        val destination = Regex("""(?:به\s+(?:مقصد|سمت|طرف)\s+|مسیر\s+(?:به\s+)?|(?:تا|به)\s+)((?:[^،؛;.!?]+?))(?=\s+(?:باز کن|بازش کن|اجرا کن|اجراش کن|را\s+(?:روی|در)\s+نقشه)|[،؛;.!?]|$)""")
            .takeIf { isMapsRequest }
            ?.find(text)?.groupValues?.get(1)?.trim()
            ?.takeIf { it.isNotBlank() && it.length <= 100 }
        val recipient = Regex("""(?:برای|به)\s+(.+?)(?=\s+(?:پیامک?|اس\s+ام\s+اس|ارسال|بفرست|بفرما|زنگ|تماس|متن)|$)""")
            .find(text)?.groupValues?.get(1)?.trim()
            ?.takeIf { it.isNotBlank() && it.split(Regex("\\s+")).size <= 3 && destination == null }
        val number = PersianIntentEngine.extractPhoneNumber(input)
        val percent = parseVolumePercent(text)
        val alarm = parseAlarmTime(text)
        val resolvedAlarm = alarm?.let { time ->
            resolveAlarmHour(time.first, text)?.let { it to time.second }
        }
        val timer = if (listOf("تایمر", "زمان سنج", "شمارش معکوس").any {
                PersianIntentEngine.containsPhrase(text, it)
            }) parseTimerSeconds(text) else null
        val numeric = parseSpokenNumber(text)
        val condition = PersianCommandUnderstanding.parseConditional(input)?.condition
            ?: Regex("""(?:اگر|چنانچه|در صورتی که|به شرطی که)\s+(.+?)(?=\s+(?:آن وقت|اون وقت|ان وقت|آنگاه|انگاه)\s+|$)""")
                .find(text)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotBlank() }
        val ordered = AssistantCommandPlanner.createPlan(input).orEmpty()
        return Extracted(app, recipient, number, numeric, percent, resolvedAlarm, timer, destination, condition, ordered)
    }

    /**
     * Returns only a bounded, explicitly marked message body. Unmarked speech
     * is not guessed to be message content.
     */
    fun extractMessageBody(input: String): String? {
        extractQuotedMessageBody(input)?.let { return it.takeIf { body -> body.length <= 500 } }
        val raw = input.trim()
        val marker = Regex("""(?:متن(?:\s+پیامک?)?|با\s+متن)\s*[:،]?\s*""")
            .find(raw) ?: return null
        // Unquoted speech is accepted only when both a recipient and a send
        // verb provide a clear end boundary. Never include delivery wording.
        val boundary = Regex("""\s+(?:(?:رو|را)\s+)?(?:برای|به)\s+.+?\s+(?:پیامک?\s+)?(?:ارسال|بفرست|بفرما|بفرمایید|بفرستید)(?:\s+کن|ید)?\s*$""")
            .find(raw) ?: return null
        if (boundary.range.first < marker.range.last + 1) return null
        return raw.substring(marker.range.last + 1, boundary.range.first)
            .trim()
            .removeSuffix(" رو")
            .removeSuffix(" را")
            .trim()
            .takeIf { it.isNotBlank() && it.length <= 500 }
    }
}
