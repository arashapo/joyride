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
        "نمیخوام انجام بدی", "نمی خواهم انجام بدی", "نمیخوام که", "نمی خوام", "نمیخواد", "نباشه", "نشه", "نکن دیگه", "انجامش نده", "انجامش نکن", "دست نزن", "بیخیال", "بی خیال", "لازم نیست", "احتیاجی نیست"
    )

    private val synonymGroups = listOf(
        listOf("وای فای", "وایفای", "wifi", "wi fi", "شبکه بی سیم", "اینترنت بی سیم", "وایرلس", "شبکه وای فای", "نت وای فای", "نت خونه", "اینترنت خونه", "مودم", "شبکه خانگی"),
        listOf("داده همراه", "دیتای همراه", "دیتا موبایل", "اینترنت موبایل", "نت گوشی", "نت سیم کارت", "اینترنت سیم کارت", "دیتای گوشی", "اینترنت خط"),
        listOf("فایل منیجر", "مدیر فایل", "مدیریت فایل", "فایل های من", "فایلای من"),
        listOf("مخاطبین", "مخاطبا", "دفترچه تلفن", "دفتر تلفن", "شماره های ذخیره شده"),
        listOf("پیامک", "اس ام اس", "اس‌ام‌اس", "sms", "پیام متنی", "پیام ها"),
        listOf("روشنایی", "نور صفحه", "نور ال سی دی", "نور نمایشگر", "نور صفحه گوشی", "نور گوشیم"),
        listOf("صدا", "ولوم", "حجم صدا", "صدای رسانه", "صدای موزیک", "صدای گوشی"),
        listOf("تایمر", "زمان سنج", "شمارش معکوس", "کرنومتر"),
        listOf("تقویم", "رویداد", "قرار ملاقات", "برنامه روزانه"),
        listOf("موقعیت مکانی", "لوکیشن", "جی پی اس", "مکان یاب", "موقعیت گوشی"),
        listOf("بلوتوث", "bluetooth", "دندونه آبی", "بلوتوس", "بلوتوثی"),
        listOf("دوربین", "camera", "کمرا"),
        listOf("تنظیمات", "ستینگ", "settings"),
        listOf("جستجو", "جست و جو", "سرچ", "گوگل کن", "پیدا کن", "بگرد"),
        listOf("موقعیت مکانی", "لوکیشن", "مکان گوشی", "جای من", "مکان یابی", "مکان یاب", "جی پی اس", "gps", "موقعیت گوشی", "مکانم", "موقعیت من", "ردیاب مکان"),
        listOf("صدای بیشتر", "صدا رو زیاد", "صدا را زیاد", "بلندتر کن", "ولوم رو ببر بالا", "صدای گوشی", "صدای رسانه", "ولوم"),
        listOf("صدای کمتر", "صدا رو کم", "صدا را کم", "آرومتر کن", "ولوم رو بیار پایین", "یواش کن", "آرومش کن", "صدای پخش رو کم کن"),
        listOf("آهنگ", "موسیقی", "موزیک", "ترانه", "پلیر موسیقی", "پخش کننده موسیقی", "اهنگ", "موزیک پلیر", "پخش آهنگ"),
        listOf("نقشه", "مسیریاب", "مپ", "نشان", "گوگل مپس", "نقشه گوگل", "مسیریابی", "مسیریاب من", "راه یاب"),
        listOf("آلارم", "زنگ بیدارباش", "زنگ هشدار", "ساعت زنگ دار", "زنگ صبح", "بیدارم کن", "منو بیدار کن"),
        listOf("حالت پرواز", "airplane mode", "مود هواپیما", "گوشی رو پرواز"),
        listOf("باتری", "شارژ", "battery", "درصد شارژ", "شارژ گوشی", "حالت ذخیره نیرو", "ذخیره نیرو"),
        listOf("هات اسپات", "نقطه اتصال", "hotspot", "اشتراک گذاری نت", "اینترنت دادن", "وای فای همراه"),
        listOf("زبان گوشی", "زبان دستگاه"),
        listOf("تاریخ", "ساعت گوشی"),
        listOf("دسترسی پذیری", "accessibility"),
        listOf("برنامه های نصب", "مدیریت برنامه"),
        listOf("حریم خصوصی", "پرایوسی", "privacy"),
        listOf("روشنایی", "نور صفحه", "نور نمایشگر", "نور ال سی دی", "نور صفحه نمایش"),
    )

    fun canonicalize(input: String): String {
        var text = PersianTextNormalizer.normalize(input)
        // Common spoken/written Persian variants.
        val wordVariants = mapOf(
            "رو" to "را", "واسه" to "برای", "برا" to "برای", "اگه" to "اگر", "یه" to "یک", "یه‌" to "یک ",
            "میخوام" to "می خواهم", "می خوام" to "می خواهم",
            "نمیخوام" to "نمی خواهم", "نمیخام" to "نمی خواهم",
            "نمیخوام که" to "نمی خواهم که", "نمی خوام که" to "نمی خواهم که",
            "میخای" to "می خواهی", "می خوای" to "می خواهی",
            "میخوای" to "می خواهی", "میخواد" to "می خواهد",
            "میخام" to "می خواهم", "نمیخام" to "نمی خواهم",
            "میشه" to "می شود", "نمیشه" to "نمی شود",
            "می تونی" to "می توانی", "میتونی" to "می توانی",
            "میتونم" to "می توانم", "نمیتونم" to "نمی توانم",
            "چخبره" to "چه خبر است", "چطوره" to "چطور است",
            "خاموشش" to "خاموش", "روشنش" to "روشن", "فعالَش" to "فعال",
            "قطعش" to "قطع", "وصلش" to "وصل", "زیادترش" to "زیادتر",
            "کمترش" to "کمتر", "بندازش" to "بنداز", "بازش" to "باز",
            "خاموشش کن" to "خاموش کن", "روشنش کن" to "روشن کن",
            "فعال‌ش کن" to "فعال کن", "غیرفعالش کن" to "غیرفعال کن",
            "میخوام" to "می خواهم", "میخام" to "می خواهم",
            "میخای" to "می خواهی", "میخوای" to "می خواهی",
            "نمیشه" to "نمی شود", "نمی شه" to "نمی شود",
            "میتونی" to "می توانی", "میتونید" to "می توانید",
            "می تونی" to "می توانی", "می تونید" to "می توانید",
            "میخای" to "می خواهی", "می خوای" to "می خواهی",
            "میخواد" to "می خواهد", "می خوان" to "می خواهند",
            "میخوام که" to "می خواهم که", "نمیخوام که" to "نمی خواهم که",
            "واسه‌م" to "برای من", "برام" to "برای من", "واسم" to "برای من",
            "یه خورده" to "کمی", "یه ذره" to "کمی", "یکم" to "کمی",
            "الانش" to "الان", "همین الانش" to "همین الان",
            "بذار" to "قرار بده", "بزار" to "قرار بده", "بکنش" to "کن",
            "کنش" to "کن", "بدهش" to "بده", "بگو بهم" to "بگو",
            "بهم بگو" to "بگو", "نشونم بده" to "نمایش بده",
            "بی زحمت" to "لطفا", "زحمت بکش" to "لطفا",
            "خاموشش کن" to "خاموش کن", "روشنش کن" to "روشن کن",
            "فعال‌ش کن" to "فعال کن", "غیرفعالش کن" to "غیرفعال کن"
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
        // Speech transcripts frequently omit spaces and use colloquial verb spellings.
        val spokenForms = listOf(
            Regex("""(?<!\S)می\s*خوام(?!\S)""") to "می خواهم",
            Regex("""(?<!\S)نمی\s*خوام(?!\S)""") to "نمی خواهم",
            Regex("""(?<!\S)می\s*تونه(?!\S)""") to "می تواند",
            Regex("""(?<!\S)میتونه(?!\S)""") to "می تواند",
            Regex("""(?<!\S)نمیتونه(?!\S)""") to "نمی تواند",
            Regex("""(?<!\S)نمی\s*تونه(?!\S)""") to "نمی تواند",
            Regex("""(?<!\S)می\s*شه(?!\S)""") to "می شود",
            Regex("""(?<!\S)نمی\s*شه(?!\S)""") to "نمی شود",
            Regex("""(?<!\S)می\s*تونم(?!\S)""") to "می توانم",
            Regex("""(?<!\S)نمی\s*تونم(?!\S)""") to "نمی توانم",
            Regex("""(?<!\S)می\s*تونیم(?!\S)""") to "می توانیم",
            Regex("""(?<!\S)نمی\s*تونیم(?!\S)""") to "نمی توانیم"
        )
        spokenForms.forEach { (pattern, replacement) -> text = pattern.replace(text, replacement) }
        text = text.replace(Regex("""\s+"""), " ").trim()
        // Normalize attached colloquial verb suffixes after diacritics are removed.
        text = text.replace(
            Regex("(?<!\\S)(فعال|روشن|خاموش|قطع|وصل)ش?(?=\\s|$)"),
            "$1"
        )
        // Speech recognizers often attach the Persian object marker to the target.
        val attachedObjectTargets = listOf(
            "وای فای", "وایفای", "اینترنت", "اینترنت گوشی", "نت", "نت گوشی", "بلوتوث", "بلوتوس", "دیتا", "نور گوشی", "فایل", "صدا", "صداتو", "صداشو",
            "ولوم", "نور صفحه", "نور گوشی", "روشنایی", "موقعیت مکانی", "هات اسپات", "دیتای گوشی", "دیتا موبایل",
            "حالت پرواز", "دوربین", "آلارم", "تقویم", "تایمر", "نقشه", "پیامک", "باتری", "موزیک", "موسیقی", "گالری", "ماشین حساب", "مرورگر", "مخاطب", "فایل منیجر", "گالری", "عکس", "تصویر", "ماشین حساب", "مرورگر",
            "وضعیت باتری", "حافظه", "فضای خالی", "اینترنت همراه", "اینترنت موبایل", "نت موبایل", "داده همراه"
        )
        attachedObjectTargets.forEach { target ->
            val normalizedTarget = PersianTextNormalizer.normalize(target)
            val replacement = if (target == "آلارم") "آلارم را" else "$1 را"
            text = text.replace(
                Regex("(${java.util.regex.Pattern.quote(normalizedTarget)})(?:شون|مون|تون|رو|مو|و|م|ت|ش)(?=\\s|$)"),
                replacement
            )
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
        "کی", "کجا", "کدوم", "کدام", "چند", "چقدر", "آیا", "امکان داره",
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
        // Match the command marker but keep the user's original query spelling (e.g. «آب»).
        val text = normalizedText.trim().replace('\u200c', ' ')
        val markerRegex = Regex("""(?<!\S)(?:جستجو(?:\s+کن)?|جست\s+و\s+جو(?:\s+کن)?|سرچ(?:\s+کن)?|گوگل(?:\s+کن)?|پیدا\s+کن|بگرد)(?!\S)""")
        val marker = markerRegex.find(text) ?: return ""
        val before = text.substring(0, marker.range.first).trim()
        val after = text.substring(marker.range.last + 1).trim()
        var query = if (after.isNotBlank()) after else before
        query = query.replace(Regex("""^(?:درباره|در مورد|برای|تو اینترنت|در اینترنت|توی اینترنت)\s+"""), "")
        query = query.replace(Regex("""\s+(?:درباره|در مورد|برای|تو اینترنت|در اینترنت|توی اینترنت)$"""), "")
        return query.trim()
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
            "باز کن", "بازش کن", "باز کنی", "بازش کنی",
            "اجرا کن", "اجرا کنی", "اجراش کنی", "راه بنداز", "راهش بنداز",
            "بیار بالا", "برو تو", "برو توی", "برو داخل", "بزن باز شه",
            "باز کنی لطفا", "باز کنی لطفاً", "باز کنم", "باز کنید", "باز نمایید", "باز بفرمایید", "اجرا کنم", "اجرا کنید", "بازش کنی لطفا", "بازش کنی لطفاً"
        ).any { marker ->
            text.startsWith("$marker ") || text.endsWith(" $marker")
        } || (text.startsWith("وارد ") && text.endsWith(" شو"))
    }
}
