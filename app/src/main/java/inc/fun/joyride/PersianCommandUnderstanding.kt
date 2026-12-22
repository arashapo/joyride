package inc.`fun`.joyride

/**
 * Converts varied Persian wording into a small, typed intent before any
 * device action is considered. It never executes actions and never trusts
 * model-generated text.
 */
object PersianCommandUnderstanding {
    enum class Kind { ACTION, QUESTION, SEARCH, APP_LAUNCH, NEGATED, AMBIGUOUS, UNKNOWN }
    enum class Operation { ENABLE, DISABLE, OPEN, INCREASE, DECREASE, SET, PLAY, PAUSE, NEXT, PREVIOUS, READ, LIST, CANCEL, ASK, UNSPECIFIED }

    enum class Target(val canonical: String, val phrases: List<String>) {
        WIFI("وای فای", listOf("وای فای", "وایفای", "wifi", "wi fi", "وایرلس", "اینترنت بی سیم", "شبکه بی سیم", "شبکه اینترنت بی سیم", "دیتای وای فای")),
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
        MUSIC("موسیقی", listOf("آهنگ", "موسیقی", "موزیک", "ترانه", "آهنگ بعدی", "آهنگ قبلی")),
        READ_TEXT("خواندن متن صفحه", listOf("متن رو بخون", "متن را بخوان", "متن صفحه رو بخون", "متن صفحه را بخوان", "این صفحه رو بخون", "صفحه رو بخون", "محتوای صفحه رو بخون", "متن این صفحه رو بخون", "متن این صفحه رو برام بخون", "این متن رو بخون", "متن رو برام بخون", "بلند بخون")),
        MAPS("نقشه", listOf("نقشه", "مسیریاب", "مسیریابی", "مسیر به", "مپ", "گوگل مپس")),
        ALARM("آلارم", listOf("آلارم", "زنگ بیدارباش", "زنگ هشدار", "ساعت زنگ دار")),
        PHONE("تلفن", listOf("تلفن", "تماس", "شماره گیر", "شماره گیری", "تماس تلفنی", "شماره بگیر", "شماره رو بگیر", "شماره گیری کن", "تماس برقرار کن", "زنگ بزن", "زنگ بزنم", "زنگ بزنید", "زنگ بزن به", "تماس بگیر", "تماس بگیرم", "تماس بگیرید", "بهش زنگ بزن")),
        MESSAGES("پیامک", listOf("پیامک", "اس ام اس", "sms", "پیام ها", "پیام بده", "پیام بدهم", "پیام بدهید", "پیامک بده", "پیامک بدهم", "پیام بفرست", "پیام بفرستم", "پیام بفرستید", "پیامک بفرست", "پیامک بفرستم", "اس ام اس بده", "اس ام اس بفرست", "متن پیام")),
        EMAIL("ایمیل", listOf("ایمیل", "ایمیل بزن", "ایمیل بفرست", "نامه الکترونیکی", "ایمیل جدید")),
        CALENDAR("تقویم", listOf("تقویم", "رویداد", "قرار ملاقات", "جلسه")),
        REMINDER("یادآوری", listOf("یادآوری", "یادم بنداز", "یادآوری کن", "یادم باشه", "یادت باشه", "یادآورم کن", "یادآور شو")),
        CONTACTS("مخاطبین", listOf("مخاطبین", "مخاطب", "دفترچه تلفن", "شماره تلفن", "شماره تماس", "اطلاعات مخاطب", "اطلاعات تماس")),
        FILES("فایل ها", listOf("فایل ها", "فایل های من", "مدیریت فایل", "فایل من")),
        TIMER("تایمر", listOf("تایمر", "زمان سنج", "شمارش معکوس")),
        SETTINGS("تنظیمات", listOf("تنظیمات", "ستینگ", "settings")),
        NOTIFICATIONS("اعلان‌ها", listOf("اعلان‌ها", "اعلان ها", "اعلان های", "اعلان", "نوتیفیکیشن", "notification settings")),
        DISPLAY("نمایشگر", listOf("نمایشگر", "صفحه نمایش", "تنظیمات صفحه", "display settings")),
        SOUND("صدا", listOf("تنظیمات صدا", "صدای زنگ", "صدای اعلان", "sound settings")),
        STORAGE("حافظه", listOf("حافظه گوشی", "فضای ذخیره سازی", "فضای ذخیره‌سازی", "استوریج", "storage settings")),
        SECURITY("امنیت", listOf("امنیت گوشی", "امنیت دستگاه", "قفل صفحه", "تنظیمات امنیت", "security settings")),
        ACCOUNTS("حساب‌ها", listOf("حساب‌ها", "حساب ها", "حساب های", "اکانت‌ها", "اکانت ها", "اکانت های", "مدیریت حساب", "accounts settings")),
        DATA_USAGE("مصرف اینترنت", listOf("مصرف اینترنت", "مصرف داده", "دیتای مصرفی", "data usage"))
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
    private val readPhrases = listOf("بخون", "بخوان", "برام بخون", "برام بخوان", "اعلان ها رو بخون", "اعلان ها را بخوان")
    private val openPhrases = listOf("باز کن", "بازش کن", "باز کنی", "بازش کنی", "اجرا کن", "نشون بده", "برو به",
        "واردش شو", "برو داخلش", "برنامه رو بیار بالا", "صفحه اش رو باز کن")

    /** Direct communication must be confirmed separately from intent recognition. */
    fun requiresExplicitConfirmation(result: Result): Boolean =
        result.kind == Kind.ACTION && result.target in setOf(Target.PHONE, Target.MESSAGES)

    fun isCompatibleAction(result: Result): Boolean {
        if (result.kind != Kind.ACTION) return false
        val target = result.target ?: return false
        return when (target) {
            Target.VOLUME -> result.operation in setOf(
                Operation.INCREASE, Operation.DECREASE, Operation.SET,
                Operation.OPEN, Operation.UNSPECIFIED
            )
            // Speaker routing is attempted only inside a recognized in-call UI window.
            Target.SPEAKERPHONE -> result.operation in setOf(
                Operation.ENABLE, Operation.DISABLE, Operation.UNSPECIFIED
            )
            Target.BRIGHTNESS -> result.operation in setOf(
                Operation.INCREASE, Operation.DECREASE, Operation.OPEN, Operation.UNSPECIFIED
            )
            Target.ALARM -> result.operation in setOf(
                Operation.OPEN, Operation.SET, Operation.UNSPECIFIED
            )
            Target.CAMERA, Target.READ_TEXT, Target.MAPS, Target.PHONE,
            Target.MESSAGES, Target.EMAIL, Target.FILES -> result.operation in setOf(
                Operation.OPEN, Operation.UNSPECIFIED
            )
            Target.CONTACTS -> result.operation in setOf(
                Operation.OPEN, Operation.READ, Operation.UNSPECIFIED
            )
            Target.CALENDAR -> result.operation in setOf(Operation.OPEN, Operation.SET, Operation.UNSPECIFIED)
            Target.REMINDER -> result.operation in setOf(
                Operation.OPEN, Operation.SET, Operation.LIST, Operation.CANCEL, Operation.UNSPECIFIED
            )
            Target.MUSIC -> result.operation in setOf(Operation.OPEN, Operation.PLAY, Operation.PAUSE, Operation.NEXT, Operation.PREVIOUS, Operation.UNSPECIFIED)
            Target.TIMER -> result.operation in setOf(
                Operation.OPEN, Operation.SET, Operation.UNSPECIFIED
            )
            Target.WIFI, Target.BLUETOOTH, Target.AIRPLANE, Target.LOCATION,
            Target.BATTERY, Target.HOTSPOT -> result.operation in setOf(
                Operation.ENABLE, Operation.DISABLE, Operation.OPEN, Operation.UNSPECIFIED
            )
            Target.NOTIFICATIONS -> result.operation in setOf(
                Operation.OPEN, Operation.READ, Operation.UNSPECIFIED
            )
            Target.LANGUAGE, Target.DATE_TIME, Target.ACCESSIBILITY,
            Target.APPS, Target.PRIVACY, Target.SETTINGS,
            Target.DISPLAY, Target.SOUND, Target.STORAGE, Target.SECURITY,
            Target.ACCOUNTS, Target.DATA_USAGE -> result.operation in setOf(
                Operation.OPEN, Operation.UNSPECIFIED
            )
            else -> false
        }
    }

    fun isExplicitEmailCommand(input: String): Boolean {
        val text = PersianIntentEngine.canonicalize(input)
        return listOf("ایمیل بزن", "ایمیل بفرست", "نامه الکترونیکی بفرست", "ایمیل جدید").any {
            PersianIntentEngine.containsPhrase(text, it)
        } && !PersianIntentEngine.isInformationRequest(text) &&
            !PersianIntentEngine.isExplicitlyNegated(text)
    }
    fun isExplicitMessageCommand(input: String): Boolean {
        val text = PersianIntentEngine.canonicalize(input)
        val head = explicitMessageCommandHead(text) ?: return false
        val phoneHead = explicitPhoneCommandHead(text)
        if (phoneHead != null && phoneHead.length < head.length) return false
        return !PersianIntentEngine.isInformationRequest(head) &&
            !PersianIntentEngine.isExplicitlyNegated(head) &&
            !hasReminderPrefix(head)
    }

    fun isExplicitPhoneCommand(input: String): Boolean {
        val text = PersianIntentEngine.canonicalize(input)
        val head = explicitPhoneCommandHead(text) ?: return false
        return !PersianIntentEngine.isInformationRequest(head) &&
            !PersianIntentEngine.isExplicitlyNegated(head) &&
            !hasReminderPrefix(head)
    }

    private fun hasReminderPrefix(text: String): Boolean =
        listOf("یادت باشه", "یادم بنداز", "یادآوری کن", "یادم باشه").any {
            PersianIntentEngine.containsPhrase(text, it)
        }

    private fun explicitPhoneCommandHead(text: String): String? {
        val markers = listOf("زنگ بزن", "تماس بگیر", "تماس برقرار کن", "شماره بگیر")
        val match = markers.mapNotNull { marker ->
            val index = text.indexOf(marker)
            if (index >= 0) index to (index + marker.length) else null
        }.minByOrNull { it.first } ?: return null
        return text.substring(0, match.second)
    }

    private fun explicitMessageCommandHead(text: String): String? {
        val markers = listOf(
            "پیام بده", "پیامک بده", "پیام بفرست", "پیامک بفرست",
            "اس ام اس بده", "اس ام اس بفرست"
        )
        val match = markers.mapNotNull { marker ->
            val index = text.indexOf(marker)
            if (index >= 0) index to (index + marker.length) else null
        }.minByOrNull { it.first } ?: return null
        return text.substring(0, match.second)
    }

    private fun actionCore(text: String): String {
        val actionMarkers = enablePhrases + disablePhrases + increasePhrases +
            decreasePhrases + setPhrases + readPhrases + openPhrases +
            listOf("ایمیل بزن", "ایمیل بفرست", "نامه الکترونیکی بفرست", "ایمیل جدید")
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

    fun understand(raw: String): Result {
        val text = PersianIntentEngine.canonicalize(raw)
        if (text.isBlank()) return Result(Kind.UNKNOWN)

        val messageHead = explicitMessageCommandHead(text)
        if (messageHead != null && isExplicitMessageCommand(text)) {
            return Result(
                Kind.ACTION,
                Target.MESSAGES,
                Operation.UNSPECIFIED,
                normalizedCommand = text,
                confidence = 0.96f
            )
        }

        val phoneHead = explicitPhoneCommandHead(text)
        if (phoneHead != null &&
            !PersianIntentEngine.isInformationRequest(phoneHead) &&
            !PersianIntentEngine.isExplicitlyNegated(phoneHead) &&
            !hasReminderPrefix(phoneHead)
        ) {
            return Result(
                Kind.ACTION,
                Target.PHONE,
                Operation.UNSPECIFIED,
                normalizedCommand = text,
                confidence = 0.96f
            )
        }

        if (PersianIntentEngine.isExplicitlyNegated(text)) {
            return Result(Kind.NEGATED, normalizedCommand = text, clarification = "این جمله شامل منع انجام فرمان است.")
        }
        val explicitSearchCommand = listOf("جستجو کن", "سرچ کن", "گوگل کن", "پیدا کن", "بگرد").any {
            PersianIntentEngine.containsPhrase(text, it)
        }
        val extractedSearchQuery = PersianIntentEngine.extractSearchQuery(text)
        if (explicitSearchCommand && extractedSearchQuery.isNotBlank()) {
            return Result(Kind.SEARCH, normalizedCommand = text, confidence = 0.92f)
        }
        // An explicit contact-number question is an actionable lookup, not a general question.
        if (PersianIntentEngine.extractContactLookupName(text) != null) {
            return Result(
                Kind.ACTION,
                Target.CONTACTS,
                Operation.READ,
                normalizedCommand = text,
                confidence = 0.96f
            )
        }
        if (PersianIntentEngine.isInformationRequest(text)) {
            return Result(Kind.QUESTION, normalizedCommand = text, confidence = 0.96f)
        }
        // Natural shorthand such as «جستجو درباره آب و هوا» omits «کن».
        // Require an actual query so a question like «جستجو چیه؟» stays a question.
        if (extractedSearchQuery.isNotBlank()) {
            return Result(Kind.SEARCH, normalizedCommand = text, confidence = 0.90f)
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
        val hasSpecificConnection = listOf("اینترنت بی سیم", "شبکه بی سیم", "هات اسپات", "اشتراک اینترنت", "نقطه اتصال")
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
        val hasReminderCommand = matches.any { it.first == Target.REMINDER }
        val relevantMatches = when {
            hasSpeakerRouting -> matches.filter { it.first != Target.PHONE && it.first != Target.VOLUME }
            // A reminder may contain a calendar-like subject ("جلسه فردا"); it is
            // reminder metadata, not a second calendar action.
            hasReminderCommand -> matches.filter {
                it.first !in setOf(Target.PHONE, Target.MESSAGES, Target.CALENDAR)
            }
            else -> matches
        }
        // Generic category words must not compete with a more specific settings target:
        // "تنظیمات بلوتوث" means the Bluetooth panel, not two separate targets.
        val hasSpecificSettingsTarget = relevantMatches.any {
            it.first in setOf(
                Target.WIFI, Target.BLUETOOTH, Target.AIRPLANE, Target.LOCATION,
                Target.BATTERY, Target.HOTSPOT, Target.LANGUAGE, Target.DATE_TIME,
                Target.ACCESSIBILITY, Target.APPS, Target.PRIVACY, Target.NOTIFICATIONS,
                Target.DISPLAY, Target.SOUND, Target.STORAGE, Target.SECURITY,
                Target.ACCOUNTS, Target.DATA_USAGE
            )
        }
        val isBrightnessAdjustment =
            increasePhrases.any { PersianIntentEngine.containsPhrase(commandText, it) } ||
                decreasePhrases.any { PersianIntentEngine.containsPhrase(commandText, it) }
        val refinedMatches = relevantMatches.filterNot { (target, phrase) ->
            (target == Target.SETTINGS && hasSpecificSettingsTarget) ||
                (target == Target.VOLUME && phrase == "صدا" &&
                    relevantMatches.any { it.first == Target.SOUND }) ||
                (target == Target.DISPLAY && isBrightnessAdjustment &&
                    relevantMatches.any { it.first == Target.BRIGHTNESS })
        }
        val matchedTargets = refinedMatches.map { it.first }.distinct()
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
        val operation = when {
            PersianIntentEngine.isDesiredDisabledState(commandText) -> Operation.DISABLE
            target == Target.MUSIC && listOf("مکث کن", "پاز کن", "متوقف کن", "توقف کن", "قطع پخش").any {
                PersianIntentEngine.containsPhrase(commandText, it)
            } -> Operation.PAUSE
            target == Target.MUSIC && listOf("آهنگ بعدی", "ترانه بعدی", "بعدی رو پخش کن", "برو بعدی").any {
                PersianIntentEngine.containsPhrase(commandText, it)
            } -> Operation.NEXT
            target == Target.MUSIC && listOf("آهنگ قبلی", "ترانه قبلی", "قبلی رو پخش کن", "برو قبلی").any {
                PersianIntentEngine.containsPhrase(commandText, it)
            } -> Operation.PREVIOUS
            target == Target.MUSIC && listOf("پخش کن", "پخش", "بذار", "بزار", "راه بنداز", "ادامه پخش", "ادامه بده").any {
                PersianIntentEngine.containsPhrase(commandText, it)
            } -> Operation.PLAY
            target == Target.EMAIL && listOf("ایمیل بزن", "ایمیل بفرست", "نامه الکترونیکی بفرست", "ایمیل جدید").any {
                PersianIntentEngine.containsPhrase(commandText, it)
            } -> Operation.OPEN
            target == Target.REMINDER && ReminderCommandParser.parse(commandText).action == ReminderCommandParser.Action.LIST -> Operation.LIST
            target == Target.REMINDER && ReminderCommandParser.parse(commandText).action in setOf(
                ReminderCommandParser.Action.CANCEL_ALL,
                ReminderCommandParser.Action.CANCEL_MATCHING,
                ReminderCommandParser.Action.CANCEL_NEEDS_TITLE
            ) -> Operation.CANCEL
            target == Target.REMINDER && listOf("یادم بنداز", "یادآوری کن", "یادم باشه", "یادت باشه", "یادآورم کن", "یادآور شو").any {
                PersianIntentEngine.containsPhrase(commandText, it)
            } -> Operation.SET
            target == Target.CONTACTS && listOf("چنده", "چیه", "چیست", "بگو", "بخوان", "بخون").any {
                PersianIntentEngine.containsPhrase(commandText, it)
            } -> Operation.READ
            target == Target.NOTIFICATIONS && readPhrases.any {
                PersianIntentEngine.containsPhrase(commandText, it)
            } -> Operation.READ
            enablePhrases.any { PersianIntentEngine.containsPhrase(commandText, it) } -> Operation.ENABLE
            disablePhrases.any { PersianIntentEngine.containsPhrase(commandText, it) } -> Operation.DISABLE
            increasePhrases.any { PersianIntentEngine.containsPhrase(commandText, it) } -> Operation.INCREASE
            decreasePhrases.any { PersianIntentEngine.containsPhrase(commandText, it) } -> Operation.DECREASE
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
    /** Honest feedback: protected Android toggles are changed by the user in Settings. */
    fun settingsActionMessage(target: Target, operation: Operation): String {
        val (page, option) = when (target) {
            Target.WIFI -> "تنظیمات اتصال" to "وای فای"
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


}
