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
            "میخام" to "می خواهم", "نمیخام" to "نمی خواهم",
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
        val text = " " + canonicalize(input) + " "
        val target = " " + canonicalize(phrase) + " "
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

    fun matchedActionGroups(input: String): List<String> = synonymGroups.mapNotNull { group ->
        group.firstOrNull { containsPhrase(input, it) }?.let { canonicalize(group.first()) }
    }.distinct()

    fun hasMultipleActionTargets(input: String): Boolean = matchedActionGroups(input).size > 1

    fun isExplicitlyNegated(normalizedText: String): Boolean {
        val text = canonicalize(normalizedText)
        return negations.any { containsPhrase(text, it) }
    }

    fun extractSearchQuery(normalizedText: String): String {
        val text = canonicalize(normalizedText)
        val markers = listOf("جستجو کن", "جست و جو کن", "سرچ کن", "گوگل کن", "جستجو", "جست و جو", "سرچ", "گوگل", "پیدا کن", "بگرد")
        val markerMatch = markers.mapNotNull { candidate ->
            text.indexOf(candidate).takeIf { it >= 0 }?.let { it to candidate }
        }.minWithOrNull(compareBy<Pair<Int, String>> { it.first }.thenByDescending { it.second.length })
            ?: return ""
        val markerIndex = markerMatch.first
        val marker = markerMatch.second
        val before = text.substring(0, markerIndex).trim()
        val after = text.substring(markerIndex + marker.length).trim()
        var query = if (after.isNotBlank()) after else before
        listOf("درباره ", "در مورد ", "برای ", "تو اینترنت ", "در اینترنت ", "توی اینترنت ").forEach { prefix ->
            if (query.startsWith(prefix)) query = query.removePrefix(prefix).trim()
        }
        listOf(" درباره", " در مورد", " برای", " تو اینترنت", " در اینترنت", " توی اینترنت").forEach { suffix ->
            if (query.endsWith(suffix)) query = query.removeSuffix(suffix).trim()
        }
        return query
    }

    fun normalizePhoneNumber(raw: String): String =
        raw.filterIndexed { index, char -> char.isDigit() || (char == '+' && index == 0) }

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

    /** Only copies text after an explicit message-body marker; never guesses what to send. */
    fun extractExplicitMessageBody(input: String): String {
        // Preserve the user's exact message text; do not canonicalize the body.
        val raw = input.trim()
        val actionMarkers = listOf("پیامک بده", "پیام بده")
        val actionMatch = actionMarkers.mapNotNull { candidate ->
            raw.indexOf(candidate).takeIf { it >= 0 }?.let { it to candidate }
        }.minByOrNull { it.first }
        val explicitMarkers = listOf("متن پیامک", "متن پیام", "با متن")
        val explicitMatch = explicitMarkers.mapNotNull { candidate ->
            raw.indexOf(candidate).takeIf { it >= 0 }?.let { it to candidate }
        }.minByOrNull { it.first }
        val standaloneText = raw.indexOf("متن").takeIf {
            it >= 0 && (actionMatch == null || it < actionMatch.first)
        }?.let { it to "متن" }
        val marker = when {
            explicitMatch != null && (actionMatch == null || explicitMatch.first > actionMatch.first) -> explicitMatch.second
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
