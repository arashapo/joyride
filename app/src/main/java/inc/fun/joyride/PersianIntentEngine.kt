package inc.`fun`.joyride

/**
 * Persian command-language helpers.
 *
 * This is a deterministic, offline phrase matcher rather than a general LLM.
 * It normalizes common colloquial forms and matches complete words/phrases,
 * avoiding accidental matches inside unrelated words.
 */
object PersianIntentEngine {
    private val negations = listOf(
        "نکن", "نکنه", "انجام نده", "باز نکن", "اجرا نکن", "فعال نکن",
        "غیرفعال نکن", "خاموش نکن", "روشن نکن", "حذف نکن", "پاک نکن",
        "تغییر نده", "نباید", "نمیخوام", "نمی خواهم", "نمی‌خواهم",
        "نمیخوام انجام بدی", "نمی خواهم انجام بدی", "نمیخوام که", "نمی خوام", "نمیخواد", "نباشه", "نشه", "لازم نیست", "احتیاجی نیست"
    )

    private val synonymGroups = listOf(
        listOf("وای فای", "وایفای", "wifi", "wi fi", "شبکه بی سیم", "اینترنت بی سیم", "وایرلس"),
        listOf("بلوتوث", "bluetooth", "دندونه آبی"),
        listOf("دوربین", "camera", "کمرا"),
        listOf("تنظیمات", "ستینگ", "settings"),
        listOf("جستجو", "جست و جو", "سرچ", "گوگل کن", "پیدا کن", "بگرد"),
        listOf("موقعیت مکانی", "لوکیشن", "مکان گوشی", "جای من", "مکان یابی", "جی پی اس", "gps"),
        listOf("صدای بیشتر", "صدا رو زیاد", "صدا را زیاد", "بلندتر کن", "ولوم رو ببر بالا", "صدای گوشی", "صدای رسانه", "ولوم"),
        listOf("صدای کمتر", "صدا رو کم", "صدا را کم", "آرومتر کن", "ولوم رو بیار پایین"),
        listOf("آهنگ", "موسیقی", "موزیک", "ترانه"),
        listOf("نقشه", "مسیریاب", "مپ", "نشان", "گوگل مپس"),
        listOf("آلارم", "زنگ بیدارباش", "زنگ هشدار", "ساعت زنگ دار"),
        listOf("حالت پرواز", "airplane mode"),
        listOf("باتری", "شارژ", "battery"),
        listOf("هات اسپات", "نقطه اتصال", "hotspot"),
        listOf("زبان گوشی", "زبان دستگاه"),
        listOf("تاریخ", "ساعت گوشی"),
        listOf("دسترسی پذیری", "accessibility"),
        listOf("برنامه های نصب", "مدیریت برنامه"),
        listOf("حریم خصوصی", "پرایوسی", "privacy"),
        listOf("روشنایی", "نور صفحه"),
    )

    fun canonicalize(input: String): String {
        var text = PersianTextNormalizer.normalize(input)
        // Common spoken/written Persian variants.
        val wordVariants = mapOf(
            "رو" to "را", "واسه" to "برای", "برا" to "برای",
            "میخوام" to "می خواهم", "می خوام" to "می خواهم",
            "میخای" to "می خواهی", "می خوای" to "می خواهی",
            "میخوای" to "می خواهی", "میخواد" to "می خواهد",
            "میخام" to "می خواهم", "نمیخام" to "نمی خواهم", "نمیخوام" to "نمی خواهم",
            "میشه" to "می شود", "نمیشه" to "نمی شود",
            "می تونی" to "می توانی", "میتونی" to "می توانی",
            "میتونم" to "می توانم", "نمیتونم" to "نمی توانم",
            "چخبره" to "چه خبر است", "چطوره" to "چطور است",
            "خاموشش" to "خاموش", "روشنش" to "روشن", "فعالَش" to "فعال",
            "قطعش" to "قطع", "وصلش" to "وصل", "زیادترش" to "زیادتر",
            "کمترش" to "کمتر", "بندازش" to "بنداز", "بازش" to "باز"
        )
        listOf(
            "می خوام" to "می خواهم",
            "می خام" to "می خواهم",
            "می خای" to "می خواهی",
            "می خوای" to "می خواهی",
            "نمی خوام" to "نمی خواهم",
            "نمی خوای" to "نمی خواهی"
        ).forEach { (spoken, standard) -> text = text.replace(spoken, standard) }
        text = text.split(" ").joinToString(" ") { wordVariants[it] ?: it }.trim()
        // Normalize attached colloquial verb suffixes after diacritics are removed.
        text = text.replace(
            Regex("(?<!\\S)(فعال|روشن|خاموش|قطع|وصل)ش?(?=\\s|$)"),
            "$1"
        )
        // Speech recognizers often attach the Persian object marker to the target.
        val attachedObjectTargets = listOf(
            "وای فای", "وایفای", "اینترنت", "بلوتوث", "نت", "صدا", "صداتو", "صداشو",
            "ولوم", "نور صفحه", "روشنایی", "موقعیت مکانی", "هات اسپات",
            "حالت پرواز", "دوربین", "آلارم", "تقویم", "تایمر", "نقشه"
        )
        attachedObjectTargets.forEach { target ->
            text = text.replace(Regex("(${java.util.regex.Pattern.quote(target)})(?:رو|و)(?=\\s|$)"), "$1 را")
        }
        return text
    }

    fun containsPhrase(input: String, phrase: String): Boolean {
        fun comparable(value: String): String = canonicalize(value)
            .replace(Regex("""[،؛:,.!?؟…()\[\]{}«»"']"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        val text = " " + comparable(input) + " "
        val target = " " + comparable(phrase) + " "
        return text.contains(target)
    }

    fun matchesAny(input: String, vararg phrases: String): Boolean {
        val candidates = phrases.map { canonicalize(it) }.toSet()
        val expanded = synonymGroups.firstOrNull { group ->
            group.any { canonicalize(it) in candidates }
        }?.map { canonicalize(it) }.orEmpty()
        return (candidates + expanded).any { containsPhrase(input, it) }
    }


    private val informationMarkers = listOf(
        "چیست", "چیه", "یعنی چه", "یعنی چی", "توضیح بده", "توضیح بدهید",
        "چه کاربردی", "چرا", "چطور", "چطوری", "چجوری", "چه جوری", "چگونه",
        "چطور کار می کند", "چطوری کار می کند", "چجوری کار می کنه",
        "چطوری کار می کنه", "چکار کنم", "چیکار کنم", "میشه توضیح بدی",
        "می تونی توضیح بدی", "میتونی توضیح بدی", "فرقش", "تفاوت", "راهنمایی کن"
    )

    fun isInformationRequest(input: String): Boolean {
        val text = canonicalize(input)
        return informationMarkers.any { containsPhrase(text, it) }
    }

    /**
     * Persian state-negation is not always a refusal. «بلوتوث روشن نباشه» and
     * «نمی‌خوام وای‌فای روشن باشه» request the OFF state; they must not be
     * confused with «بلوتوث رو روشن نکن», which explicitly forbids an action.
     */
    fun matchedActionGroups(input: String): List<String> = synonymGroups.mapNotNull { group ->
        group.firstOrNull { containsPhrase(input, it) }?.let { canonicalize(group.first()) }
    }.distinct()

    fun hasMultipleActionTargets(input: String): Boolean = matchedActionGroups(input).size > 1

    fun isDesiredDisabledState(input: String): Boolean {
        val text = canonicalize(input)
        val targets = listOf(
            "وای فای", "وایفای", "اینترنت بی سیم", "بلوتوث", "حالت پرواز",
            "موقعیت مکانی", "لوکیشن", "هات اسپات", "نقطه اتصال",
            "باتری", "ذخیره انرژی", "حالت ذخیره انرژی",
            "بلندگو", "اسپیکر تماس", "اسپیکر",
            "صدای رسانه", "صدای گوشی", "روشنایی", "نور صفحه"
        )
        if (targets.none { containsPhrase(text, it) }) return false
        val offStatePhrases = listOf(
            "روشن نباشه", "روشن نباشد", "روشن نشه", "روشن نشود",
            "فعال نباشه", "فعال نباشد", "فعال نشه", "فعال نشود",
            "وصل نباشه", "وصل نباشد", "وصل نشه", "وصل نشود",
            "متصل نباشه", "متصل نباشد", "متصل نشه", "متصل نشود",
            "خاموش باشه", "خاموش باشد", "خاموش بمونه", "خاموش بماند",
            "قطع باشه", "قطع باشد", "قطع بمونه", "قطع بماند"
        )
        if (offStatePhrases.any { containsPhrase(text, it) }) return true
        val doesNotWantEnabled = listOf("نمی خواهم", "نمی خواهم که", "نمی خوام", "نمیخوام")
            .any { containsPhrase(text, it) }
        val notAllowedToTurnOn = listOf(
            "روشن باشه", "روشن باشد", "روشن بشه", "روشن شود", "روشن شه",
            "فعال باشه", "فعال باشد", "فعال بشه", "فعال شود",
            "وصل باشه", "وصل باشد", "وصل بشه", "وصل شود",
            "متصل باشه", "متصل باشد", "متصل بشه", "متصل شود"
        ).any { containsPhrase(text, it) }
        return doesNotWantEnabled && notAllowedToTurnOn
    }

    fun isExplicitlyNegated(normalizedText: String): Boolean {
        val text = canonicalize(normalizedText)
        if (isDesiredDisabledState(text)) return false
        return negations.any { containsPhrase(text, it) }
    }

    fun extractSearchQuery(normalizedText: String): String {
        // Match the command marker but keep the user's original query spelling (e.g. «آب»).
        val text = normalizedText.trim().replace('\u200c', ' ')
        val markerRegex = Regex("""(?<!\S)(?:جستجو(?:\s+کن)?|جست\s+و\s+جو(?:\s+کن)?|سرچ(?:\s+کن)?|گوگل(?:\s+کن)?|پیدا\s+کن|بگرد)(?!\S)""")
        val marker = markerRegex.find(text) ?: return ""
        val before = text.substring(0, marker.range.first).trim()
        val after = text.substring(marker.range.last + 1).trim()
        var query = if (after.isNotBlank()) after else before
        query = query.replace(Regex("""^(?:درباره|در مورد|برای|تو اینترنت|در اینترنت|توی اینترنت)\s+"""), "")
        query = query.replace(Regex("""^درباره\s+"""), "")
        query = query.replace(Regex("""\s+(?:درباره|در مورد|برای|تو اینترنت|در اینترنت|توی اینترنت)$"""), "")
        return query.trim()
    }

    /** Extracts only an explicitly requested post-call keypad sequence. */
    fun extractPostCallDtmf(input: String): String? {
        val text = PersianTextNormalizer.normalize(input).replace('\u200c', ' ')
        val pattern = Regex(
            """(?:بعد\s*(?:از\s*تماس|ش)?|سپس)\s*(?:اعداد|عددها?|کد)?\s*([0-9*#][0-9*#\s،,؛-]{0,30})\s*(?:را|رو)?\s*(?:وارد\s*کن|بزن|شماره\s*گیری\s*کن)"""
        )
        val rawDigits = pattern.find(text)?.groupValues?.getOrNull(1) ?: return null
        val digits = rawDigits.filter { it in '0'..'9' || it == '*' || it == '#' }
        return digits.takeIf { it.isNotEmpty() && it.length <= 16 }
    }

    fun normalizePhoneNumber(raw: String): String {
        val normalized = PersianTextNormalizer.normalize(raw)
        return normalized.filterIndexed { index, char ->
            char in '0'..'9' || (char == '+' && index == 0)
        }
    }

    fun extractPhoneNumber(input: String): String? {
        val normalized = PersianTextNormalizer.normalize(input)
        val match = Regex("""(?<![\w])\+?\d[\d\s()\-]{1,}\d(?![\w])""")
            .find(normalized)?.value ?: return null
        val number = normalizePhoneNumber(match)
        val digitCount = number.count { it.isDigit() }
        val explicitServiceNumberContext = listOf(
            "شماره", "تماس بگیر", "تماس بگیرم", "تماس بگیرید",
            "زنگ بزن", "زنگ بزنم", "زنگ بزنید", "تماس بزن"
        ).any { containsPhrase(normalized, it) }
        return number.takeIf {
            digitCount >= 6 || (digitCount in 3..5 && explicitServiceNumberContext)
        }
    }

    /** Extracts a stated map destination without guessing when the user only asks to open maps. */
    fun extractMapDestination(input: String): String {
        val text = canonicalize(input)
        val markers = listOf("مسیریابی به ", "مسیر به ", "نقشه به ", "نقشه ")
        val match = markers.mapNotNull { marker ->
            text.indexOf(marker).takeIf { it >= 0 }?.let { it to marker }
        }.minByOrNull { it.first }
        val destinationStart = match?.let { it.first + it.second.length }
            ?: text.lastIndexOf(" تا ").takeIf { it >= 0 }?.plus(4)
            ?: return ""
        var destination = text.substring(destinationStart).trim()
        listOf(
            " رو نشون بده", " را نشان بده", " نشون بده", " نشان بده",
            " نمایش بده", " بازش کن", " باز کن", " پیدا کن", " مسیریابی کن"
        ).forEach { suffix ->
            if (destination.endsWith(suffix)) destination = destination.removeSuffix(suffix).trim()
        }
        destination = destination.removeSuffix(" رو").removeSuffix(" را").trim()
        return destination.takeUnless { it == "رو" || it == "را" }.orEmpty()
    }

    /** Extracts an explicitly named contact from common Persian call/SMS phrasing. */
    fun extractContactName(input: String): String? {
        val text = canonicalize(input)
        val patterns = listOf(
            Regex("""(?:به|برای|با)\s+(.+?)\s+(?:زنگ\s+بزن(?:م|ی|ید)?|تماس\s+بگیر(?:م|ی|ید)?|پیام\s+بده(?:م|ید)?|پیامک\s+بده(?:م|ید)?|پیام\s+بفرست(?:م|ید)?|پیامک\s+بفرست(?:م|ید)?|اس\s+ام\s+اس\s+(?:بده|بفرست)(?:م|ید)?)(?=\s|$|[:،؛,])"""),
            Regex("""(?:زنگ\s+بزن(?:م|ی|ید)?|تماس\s+بگیر(?:م|ی|ید)?|پیام\s+بده(?:م|ید)?|پیامک\s+بده(?:م|ید)?|پیام\s+بفرست(?:م|ید)?|پیامک\s+بفرست(?:م|ید)?|اس\s+ام\s+اس\s+(?:بده|بفرست)(?:م|ید)?)\s+به\s+(.+)$""")
        )
        val name = patterns.firstNotNullOfOrNull { pattern ->
            pattern.find(text)?.groupValues?.getOrNull(1)?.trim()
        } ?: return null
        val cleaned = name
            .removePrefix("آقای ").removePrefix("اقای ")
            .removePrefix("خانم ").removePrefix("جناب ").removePrefix("دکتر ")
            .removeSuffix(" یه").removeSuffix(" یک")
            .removeSuffix(" جان").removeSuffix(" عزیز")
            .removeSuffix(" لطفا").removeSuffix(" لطفاً")
            .trim()
        return cleaned.takeIf {
            it.isNotBlank() && it.length <= 80 && it.any(Char::isLetter) &&
                !it.contains(Regex("""\d{3,}"""))
        }
    }

    /** Matches whole name tokens to avoid treating «محمدعلی» as «علی». */
    fun contactNameMatches(displayName: String, requestedName: String): Boolean {
        val displayTokens = canonicalize(displayName).split(' ').filter { it.isNotBlank() }
        val requestedTokens = canonicalize(requestedName).split(' ').filter { it.isNotBlank() }
        if (displayTokens.isEmpty() || requestedTokens.isEmpty()) return false
        if (requestedTokens.size > displayTokens.size) return false
        return displayTokens.windowed(requestedTokens.size).any { it == requestedTokens }
    }

    /** Extracts only an explicitly requested contact lookup name; it never guesses a recipient. */
    fun extractContactLookupName(input: String): String? {
        val text = canonicalize(input)
        val match = Regex(
            """(?:شماره(?: تلفن| تماس)?|اطلاعات(?: تماس)?(?: مخاطب)?|مخاطب)\s+(?:به نام\s+)?(.+?)\s+(?:چنده|چیه|چیست|رو بگو|را بگو|رو بخون|را بخوان|رو نشون بده|را نشان بده|بگو|بخوان|بخون)$"""
        ).find(text) ?: return null
        val name = match.groupValues.getOrNull(1).orEmpty()
            .removePrefix("آقای ").removePrefix("اقای ")
            .removePrefix("خانم ").removePrefix("جناب ").removePrefix("دکتر ")
            .removeSuffix(" رو").removeSuffix(" را").trim()
        return name.takeIf {
            it.isNotBlank() && it.length <= 80 && it.any(Char::isLetter) &&
                !it.contains(Regex("""\d{3,}"""))
        }
    }

    /** Only copies text after an explicit message-body marker; never guesses what to send. */
    fun extractExplicitMessageBody(input: String): String {
        // Preserve the user's exact message text; do not canonicalize the body.
        val raw = input.trim()
        val actionMarkers = listOf(
            "اس ام اس بفرستید", "اس ام اس بفرستم", "اس ام اس بفرست",
            "اس ام اس بدهید", "اس ام اس بدهم", "اس ام اس بده",
            "پیامک بفرستید", "پیامک بفرستم", "پیامک بفرست",
            "پیامک بدهید", "پیامک بدهم", "پیامک بده",
            "پیام بفرستید", "پیام بفرستم", "پیام بفرست",
            "پیام بدهید", "پیام بدهم", "پیام بده"
        )
        val actionMatch = actionMarkers.mapNotNull { candidate ->
            raw.indexOf(candidate).takeIf { it >= 0 }?.let { it to candidate }
        }.minByOrNull { it.first }
        val explicitMarkers = listOf("متن پیامک", "متن پیام", "با متن")
        val explicitMatch = explicitMarkers.mapNotNull { candidate ->
            raw.indexOf(candidate).takeIf { it >= 0 }?.let { it to candidate }
        }.minByOrNull { it.first }
        val actionEnd = actionMatch?.let { it.first + it.second.length } ?: -1
        val standaloneText = raw.indexOf("متن").takeIf {
            it >= 0 && (
                actionMatch == null || it < actionMatch.first ||
                    (it > actionEnd && raw.substring(actionEnd, it).isBlank())
                )
        }?.let { it to "متن" }
        val marker = when {
            explicitMatch != null && (actionMatch == null || explicitMatch.first > actionMatch.first) -> explicitMatch.second
            standaloneText != null && actionMatch != null && standaloneText.first > actionEnd -> standaloneText.second
            actionMatch != null -> actionMatch.second
            explicitMatch != null -> explicitMatch.second
            standaloneText != null -> standaloneText.second
            else -> return ""
        }
        val markerIndex = raw.indexOf(marker)
        return raw.substring(markerIndex + marker.length)
            .replace(Regex("^[\\s:،؛,.-]+"), "")
            .trim()
    }

    fun isAppLaunchRequest(normalizedText: String): Boolean {
        val text = canonicalize(normalizedText)
        return listOf(
            "باز کن", "اجرا کن", "راه بنداز", "بازش کن", "بیار بالا",
            "برو تو", "برو داخل", "بزن باز شه"
        ).any { marker ->
            text.startsWith("$marker ") || text.endsWith(" $marker")
        }
    }
}
