package inc.`fun`.joyride

/**
 * Converts varied Persian wording into a small, typed intent before any
 * device action is considered. It never executes actions and never trusts
 * model-generated text.
 */
object PersianCommandUnderstanding {
    enum class Kind { ACTION, QUESTION, SEARCH, APP_LAUNCH, NEGATED, AMBIGUOUS, UNKNOWN }
    enum class Operation { ENABLE, DISABLE, OPEN, INCREASE, DECREASE, SET, ASK, UNSPECIFIED }

    enum class Target(val canonical: String, val phrases: List<String>) {
        WIFI("وای فای", listOf("وای فای", "وایفای", "wifi", "wi fi", "وایرلس", "اینترنت بی سیم", "شبکه بی سیم", "شبکه اینترنت بی سیم", "دیتای وای فای")),
        MOBILE_DATA("داده همراه", listOf("دیتای سیم کارت", "دیتا سیم کارت", "داده سیم کارت", "اینترنت سیم کارت", "داده همراه", "دیتای همراه", "دیتای موبایل", "دیتا موبایل", "اینترنت موبایل", "اینترنت همراه", "داده موبایل", "mobile data", "cellular data")),
        BLUETOOTH("بلوتوث", listOf("بلوتوث", "bluetooth", "دندونه آبی")),
        AIRPLANE("حالت پرواز", listOf("حالت پرواز", "پرواز")),
        LOCATION("موقعیت مکانی", listOf("موقعیت مکانی", "لوکیشن", "مکان گوشی", "جای من", "مکان یابی", "جی پی اس", "gps")),
        BATTERY("باتری", listOf("باتری", "شارژ", "ذخیره انرژی")),
        HOTSPOT("هات اسپات", listOf("هات اسپات", "نقطه اتصال", "اشتراک اینترنت")),
        LANGUAGE("زبان گوشی", listOf("زبان گوشی", "زبان دستگاه")),
        DATE_TIME("تاریخ", listOf("تاریخ", "ساعت گوشی")),
        ACCESSIBILITY("دسترسی پذیری", listOf("دسترسی پذیری", "دسترسی‌پذیری")),
        APPS("مدیریت برنامه", listOf("برنامه های نصب", "مدیریت برنامه", "اپلیکیشن ها")),
        PRIVACY("حریم خصوصی", listOf("حریم خصوصی", "پرایوسی")),
        VOLUME("صدا", listOf("صدای بیشتر", "صدای کمتر", "صدا", "ولوم", "بلندی صدا", "صدای گوشی", "صدای رسانه", "صداشو", "صداتو")),
        SPEAKERPHONE("بلندگوی تماس", listOf("بلندگو", "بلندگوی تماس", "اسپیکر تماس", "اسپیکر", "حالت بلندگو", "روی بلندگو", "بلندگوی گوشی", "speakerphone")),
        BRIGHTNESS("روشنایی", listOf("روشنایی", "نور صفحه", "نور نمایشگر")),
        CAMERA("دوربین", listOf("دوربین", "کمرا", "camera")),
        MUSIC("موسیقی", listOf("آهنگ", "موسیقی", "موزیک", "ترانه")),
        MAPS("نقشه", listOf("نقشه", "مسیریاب", "مپ", "گوگل مپس")),
        ALARM("آلارم", listOf("آلارم", "زنگ بیدارباش", "زنگ هشدار", "ساعت زنگ دار")),
        PHONE("تلفن", listOf("تلفن", "تماس", "شماره گیر", "شماره گیری", "تماس تلفنی", "زنگ بزن", "زنگ بزن به", "تماس بگیر", "بهش زنگ بزن")),
        MESSAGES("پیامک", listOf("پیامک", "اس ام اس", "sms", "پیام ها", "پیام بده", "پیام بفرست", "پیامک بفرست", "اس ام اس بفرست", "متن پیام")),
        CALENDAR("تقویم", listOf("تقویم", "رویداد", "قرار ملاقات")),
        CONTACTS("مخاطبین", listOf("مخاطبین", "مخاطب", "دفترچه تلفن")),
        FILES("فایل ها", listOf("فایل ها", "فایل های من", "مدیریت فایل", "فایل من")),
        TIMER("تایمر", listOf("تایمر", "زمان سنج", "شمارش معکوس")),
        SETTINGS("تنظیمات", listOf("تنظیمات", "ستینگ", "settings"))
    }

    data class Result(
        val kind: Kind,
        val target: Target? = null,
        val operation: Operation = Operation.UNSPECIFIED,
        val normalizedCommand: String = "",
        val confidence: Float = 0f,
        val clarification: String? = null
    )

    private val enablePhrases = listOf(
        "روشن کن", "روشن کنی", "روشنش کن", "روشن بشه", "روشن شه", "روشنش کنه",
        "فعال کن", "فعال کنی", "فعال بشه", "فعال کنش", "وصل کن", "وصل کنی",
        "وصل شو", "متصل شو", "وصلش کن", "راه بنداز", "راهش بنداز",
        "بزن روشن شه", "بذار روشن بشه", "بذار روشن بمونه",
        "لطفا روشنش کن", "لطفاً فعالش کن", "روشنش نگه دار", "روشن باقی بمونه",
        "اتصالش رو برقرار کن", "دوباره وصلش کن", "فعال نگه دار", "روشنش کن دیگه",
        "روشنش کن لطفاً", "روشن کن لطفا", "بذار روی اسپیکر", "بذار روی بلندگو", "روی اسپیکر بذار", "روی بلندگو بذار", "از بلندگو پخش کن", "ببر روی بلندگو"
    )
    private val disablePhrases = listOf(
        "خاموش کن", "خاموش کنی", "خاموشش کن", "خاموش بشه", "خاموش شه",
        "خاموشش کنه", "غیرفعال کن", "غیرفعال کنی", "غیرفعال بشه",
        "قطع کن", "قطع کنی", "قطعش کن", "قطع شه", "ببند", "ببندی",
        "از کار بنداز", "بذار خاموش بشه", "نذار روشن بمونه",
        "لطفا خاموشش کن", "غیرفعالش کن", "اتصالش رو قطع کن", "دیگه روشن نباشه",
        "خاموش باقی بمونه", "خاموشش نگه دار"
    )
    private val increasePhrases = listOf("زیاد کن", "زیادتر کن", "بیشتر کن", "بیشترش کن", "ببر بالا", "ببرش بالا",
        "ببر تا آخر", "بلندتر کن", "صداشو ببر بالا", "افزایش بده", "تا آخر زیاد کن", "بذار آخر",
        "یه مقدار بیشترش کن", "کمی زیادترش کن", "بالاترش ببر", "بذار روی بیشترین حالت")
    private val decreasePhrases = listOf("کم کن", "کمتر کن", "کمترش کن", "بیار پایین", "بیارش پایین",
        "صداشو کم کن", "آروم تر کن", "آروم‌تر کن", "آروم کن", "کاهش بده", "تا آخر کم کن",
        "یه مقدار کمترش کن", "کمی پایین‌تر بیارش", "بذار روی کمترین حالت", "کمترش کن لطفا")
    private val setPhrases = listOf("تنظیم کن", "تنظیمش کن", "بذار", "قرار بده", "ثبت کن")
    private val openPhrases = listOf("باز کن", "بازش کن", "باز کنی", "بازش کنی", "اجرا کن", "اجرا کنی", "اجراش کنی", "نشون بده", "برو به",
        "واردش شو", "برو داخلش", "برنامه رو بیار بالا", "صفحه اش رو باز کن")

    fun isCompatibleAction(result: Result): Boolean {
        if (result.kind != Kind.ACTION) return false
        val target = result.target ?: return false
        return when (target) {
            Target.VOLUME -> result.operation in setOf(
                Operation.INCREASE, Operation.DECREASE, Operation.SET, Operation.OPEN, Operation.UNSPECIFIED
            )
            // The app can explain how to use the in-call UI, but cannot route call audio itself.
            Target.SPEAKERPHONE -> false
            Target.BRIGHTNESS -> result.operation in setOf(
                Operation.INCREASE, Operation.DECREASE, Operation.SET, Operation.OPEN, Operation.UNSPECIFIED
            )
            Target.ALARM -> result.operation in setOf(
                Operation.OPEN, Operation.SET, Operation.UNSPECIFIED
            )
            Target.CAMERA, Target.MUSIC, Target.MAPS, Target.PHONE,
            Target.MESSAGES, Target.CALENDAR, Target.CONTACTS, Target.FILES -> result.operation in setOf(
                Operation.OPEN, Operation.UNSPECIFIED
            )
            Target.TIMER -> result.operation in setOf(
                Operation.OPEN, Operation.SET, Operation.UNSPECIFIED
            )
            Target.WIFI, Target.MOBILE_DATA, Target.BLUETOOTH, Target.AIRPLANE, Target.LOCATION,
            Target.BATTERY, Target.HOTSPOT -> result.operation in setOf(
                Operation.ENABLE, Operation.DISABLE, Operation.OPEN, Operation.UNSPECIFIED
            )
            Target.LANGUAGE, Target.DATE_TIME, Target.ACCESSIBILITY,
            Target.APPS, Target.PRIVACY, Target.SETTINGS -> result.operation in setOf(
                Operation.OPEN, Operation.UNSPECIFIED
            )
            else -> false
        }
    }

    /** Honest feedback: protected Android toggles are changed by the user in Settings. */
    fun settingsActionMessage(target: Target, operation: Operation): String {
        val (page, option) = when (target) {
            Target.WIFI -> "تنظیمات اتصال" to "وای فای"
            Target.MOBILE_DATA -> "تنظیمات مصرف داده" to "داده همراه"
            Target.BLUETOOTH -> "تنظیمات بلوتوث" to "بلوتوث"
            Target.AIRPLANE -> "تنظیمات حالت پرواز" to "حالت پرواز"
            Target.LOCATION -> "تنظیمات موقعیت مکانی" to "موقعیت مکانی"
            Target.BATTERY -> "تنظیمات باتری" to "حالت ذخیره انرژی"
            Target.HOTSPOT -> "تنظیمات شبکه" to "نقطه اتصال"
            else -> return "تنظیمات باز شد."
        }
        if (operation == Operation.ENABLE || operation == Operation.DISABLE) {
            val requested = if (operation == Operation.ENABLE) "روشن" else "خاموش"
            return "$page باز شد؛ برای $requested کردن $option، گزینه آن را در همان صفحه خودتان تغییر دهید."
        }
        return "$page باز شد."
    }

    private fun actionCore(text: String): String {
        val actionMarkers = enablePhrases + disablePhrases + increasePhrases +
            decreasePhrases + setPhrases + openPhrases
        val actionRanges = actionMarkers.flatMap { marker ->
            val ranges = mutableListOf<Pair<Int, Int>>()
            var from = 0
            while (from < text.length) {
                val index = text.indexOf(marker, from)
                if (index < 0) break
                val end = index + marker.length
                val beforeOk = index == 0 || text[index - 1].isWhitespace()
                val afterOk = end == text.length || text[end].isWhitespace() ||
                    text[end] in "،,.;؛؟!?"
                if (beforeOk && afterOk) ranges += index to end
                from = end
            }
            ranges
        }.toMutableList()

        val enterStart = text.indexOf("وارد ")
        val enterEnd = if (enterStart >= 0) text.indexOf(" شو", enterStart) else -1
        if (enterEnd > enterStart) actionRanges += enterStart to (enterEnd + " شو".length)
        val actionRange = actionRanges.maxByOrNull { it.second } ?: return text

        val purposeMarkers = listOf(" برای ", " تا ", " که ", " چون ", " زیرا ", " به منظور ")
        val purposePositions = purposeMarkers.mapNotNull { marker ->
            text.indexOf(marker).takeIf { it >= 0 }?.let { it to marker }
        }

        // A purpose clause can appear before the verb ("موقعیت مکانی را برای نقشه روشن کن")
        // or after it ("وای فای را روشن کن تا اینترنت وصل شود"). In the first case,
        // keep the target and final action verb while dropping the explanatory target.
        val purposeBeforeVerb = purposePositions
            .filter { (index, _) -> index < actionRange.first }
            .firstOrNull { (index, _) ->
                val prefix = text.substring(0, index)
                Target.entries.any { target ->
                    target.phrases.any { PersianIntentEngine.containsPhrase(prefix, it) }
                }
            }
        if (purposeBeforeVerb != null) {
            return text.substring(0, purposeBeforeVerb.first).trim() + " " +
                text.substring(actionRange.first).trim()
        }

        val purposeAfterVerb = purposePositions
            .filter { (index, _) -> index >= actionRange.second }
            .minByOrNull { it.first } ?: return text
        val tail = text.substring(purposeAfterVerb.first + 1).trim()
        // "تا آخر" is part of a volume/brightness command, not an explanation.
        if (tail.startsWith("آخر ")) return text
        return text.substring(0, purposeAfterVerb.first).trim()
    }

    /**
     * Persian state-preference phrasing is not always a refusal.
     * «روشن نباشه» requests DISABLE, while «خاموش نباشه» requests ENABLE.
     * «نمی‌خواهم خاموش باشد» and «نمی‌خواهم روشن باشد» express the inverse state.
     */
    private fun requestedStateOperation(text: String): Operation? {
        val value = PersianIntentEngine.canonicalize(text)
        return when {
            Regex("""نمی خواهم.*(?:خاموش|غیرفعال).*(?:باشه|باشد|بشه|شه|شود|بمونه|بماند)""").containsMatchIn(value) ->
                Operation.ENABLE
            Regex("""نمی خواهم.*(?:روشن|فعال).*(?:باشه|باشد|بشه|شه|شود|بمونه|بماند)""").containsMatchIn(value) ->
                Operation.DISABLE
            Regex("""(?:روشن|فعال)\s+(?:نباشه|نباشد|نشه|نشود)""").containsMatchIn(value) ->
                Operation.DISABLE
            Regex("""(?:خاموش|غیرفعال)\s+(?:نباشه|نباشد|نشه|نشود)""").containsMatchIn(value) ->
                Operation.ENABLE
            Regex("""(?:خاموش|غیرفعال)\s+(?:باشه|باشد|بمونه|بماند)""").containsMatchIn(value) ->
                Operation.DISABLE
            Regex("""(?:روشن|فعال)\s+(?:باشه|باشد|بمونه|بماند)""").containsMatchIn(value) ->
                Operation.ENABLE
            else -> null
        }
    }

    fun understand(raw: String): Result {
        val text = PersianIntentEngine.canonicalize(raw)
        if (text.isBlank()) return Result(Kind.UNKNOWN)

        if (PersianIntentEngine.isInformationRequest(text)) {
            return Result(Kind.QUESTION, normalizedCommand = text, confidence = 0.96f)
        }
        val requestedState = requestedStateOperation(text)
        if (PersianIntentEngine.isExplicitlyNegated(text) && requestedState == null) {
            return Result(Kind.NEGATED, normalizedCommand = text, clarification = "این جمله شامل منع انجام فرمان است.")
        }
        if (listOf("جستجو", "سرچ", "گوگل کن", "پیدا کن", "بگرد").any { PersianIntentEngine.containsPhrase(text, it) }) {
            return Result(Kind.SEARCH, normalizedCommand = text, confidence = 0.92f)
        }

        // Ignore subordinate purpose/explanation clauses when selecting the action target.
        // Example: "موقعیت مکانی را روشن کن تا از نقشه استفاده کنم" is a LOCATION action,
        // not a conflicting LOCATION + MAPS command. Clauses before the action (e.g.
        // "برای ساعت هفت آلارم بذار") remain intact.
        val commandText = actionCore(text)
        val hasGenericInternet = listOf("اینترنت", "نت", "دیتای گوشی", "اینترنت گوشی", "دیتای سیم کارت")
            .any { PersianIntentEngine.containsPhrase(commandText, it) }
        val hasConnectivityOperation = (enablePhrases + disablePhrases).any {
            PersianIntentEngine.containsPhrase(commandText, it)
        }
        val hasSpecificConnection = listOf(
            "اینترنت بی سیم", "شبکه بی سیم", "هات اسپات", "اشتراک اینترنت", "نقطه اتصال",
            "دیتای سیم کارت", "دیتا سیم کارت", "داده سیم کارت", "اینترنت سیم کارت", "داده همراه",
            "دیتای همراه", "دیتای موبایل", "دیتا موبایل", "اینترنت موبایل", "اینترنت همراه", "داده موبایل"
        )
            .any { PersianIntentEngine.containsPhrase(commandText, it) }
        if (hasGenericInternet && hasConnectivityOperation && !hasSpecificConnection) {
            return Result(
                Kind.AMBIGUOUS,
                normalizedCommand = text,
                clarification = "منظورتان وای فای است یا اینترنت سیم کارت؟"
            )
        }
        val matches = Target.entries.flatMap { target ->
            target.phrases.filter { PersianIntentEngine.containsPhrase(commandText, it) }
                .map { target to it }
        }
        val hasSpeakerRouting = listOf("بلندگو", "اسپیکر", "speakerphone")
            .any { PersianIntentEngine.containsPhrase(commandText, it) }
        val relevantMatches = if (hasSpeakerRouting) {
            matches.filter { it.first != Target.PHONE && it.first != Target.VOLUME }
        } else matches
        val matchedTargets = relevantMatches.map { it.first }.distinct()
        if (matchedTargets.size > 1) {
            return Result(
                Kind.AMBIGUOUS,
                normalizedCommand = text,
                clarification = "در جمله چند موضوع مختلف وجود دارد؛ منظورتان کدام‌یک است؟"
            )
        }
        val target = matchedTargets.singleOrNull() ?: return if (PersianIntentEngine.isAppLaunchRequest(text)) {
            Result(Kind.APP_LAUNCH, normalizedCommand = text, confidence = 0.90f)
        } else Result(Kind.UNKNOWN, normalizedCommand = text)
        val operation = requestedState ?: when {
            enablePhrases.any { PersianIntentEngine.containsPhrase(commandText, it) } -> Operation.ENABLE
            disablePhrases.any { PersianIntentEngine.containsPhrase(commandText, it) } -> Operation.DISABLE
            increasePhrases.any { PersianIntentEngine.containsPhrase(commandText, it) } -> Operation.INCREASE
            decreasePhrases.any { PersianIntentEngine.containsPhrase(commandText, it) } -> Operation.DECREASE
            target in setOf(Target.VOLUME, Target.BRIGHTNESS) &&
                PersianCommandParameters.parseVolumePercent(commandText) != null -> Operation.SET
            setPhrases.any { PersianIntentEngine.containsPhrase(commandText, it) } -> Operation.SET
            openPhrases.any { PersianIntentEngine.containsPhrase(commandText, it) } ||
                Regex("""(?:^| )وارد .+ شو$""").containsMatchIn(commandText) -> Operation.OPEN
            else -> Operation.UNSPECIFIED
        }
        val matchedPhrase = matches.first { it.first == target }.second
        val canonical = text.replace(matchedPhrase, target.canonical)
        val confidence = when {
            operation != Operation.UNSPECIFIED -> 0.94f
            else -> 0.78f
        }
        return Result(Kind.ACTION, target, operation, canonical, confidence)
    }
}
