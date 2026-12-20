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
        WIFI("وای فای", listOf("وای فای", "وایفای", "wifi", "wi fi", "وایرلس", "اینترنت بی سیم", "شبکه بی سیم", "شبکه اینترنت بی سیم", "دیتای وای فای", "شبکه وای فای", "شبکه وایرلس", "وای فای خونه", "وای فای خانه", "نت وای فای", "نت خونه", "اینترنت خونه", "مودم", "شبکه خانگی")),
        MOBILE_DATA("داده همراه", listOf("دیتای سیم کارت", "دیتا سیم کارت", "داده سیم کارت", "اینترنت سیم کارت", "داده همراه", "دیتای همراه", "دیتای موبایل", "دیتا موبایل", "اینترنت موبایل", "اینترنت همراه", "داده موبایل", "mobile data", "cellular data", "نت گوشی", "اینترنت گوشی", "دیتای گوشی", "دیتا گوشی", "نت سیم کارت", "اینترنت سیمکارتی", "دیتای همراه گوشی", "اینترنت سیمکارتی", "نت همراه", "اینترنت خط", "اینترنت خطم", "نت موبایل", "نت خط", "دیتای خط", "اینترنت سیمکارتم", "اینترنت موبایلم", "دیتا", "دیتای من")),
        BLUETOOTH("بلوتوث", listOf("بلوتوث", "bluetooth", "دندونه آبی", "بلوتوث گوشی", "بلوتوس", "بلوتوثی")),
        AIRPLANE("حالت پرواز", listOf("حالت پرواز", "پرواز", "مود پرواز", "حالت هواپیما")),
        LOCATION("موقعیت مکانی", listOf("موقعیت مکانی", "لوکیشن", "مکان گوشی", "جای من", "مکان یابی", "مکان یاب", "جی پی اس", "gps", "موقعیت گوشی", "مکان دستگاه", "ردیابی مکان", "مکانم", "موقعیت من", "ردیاب مکان")),
        BATTERY("باتری", listOf("باتری", "شارژ", "ذخیره انرژی", "ذخیره باتری", "سیو باتری", "حالت کم مصرف", "صرفه جویی باتری", "مصرف باتری", "ذخیره نیرو", "حالت ذخیره نیرو", "درصد شارژ", "شارژ گوشی")),
        HOTSPOT("هات اسپات", listOf("هات اسپات", "هات‌اسپات", "نقطه اتصال", "اشتراک اینترنت", "اینترنت اشتراکی", "اشتراک گذاری اینترنت", "هات اسپات گوشی", "اشتراک گذاری نت", "اینترنت دادن", "وای فای همراه")),
        LANGUAGE("زبان گوشی", listOf("زبان گوشی", "زبان دستگاه", "زبان موبایل", "زبان تلفن")),
        DATE_TIME("تاریخ", listOf("تاریخ", "ساعت گوشی", "زمان گوشی", "تاریخ و زمان", "تاریخ و ساعت")),
        ACCESSIBILITY("دسترسی پذیری", listOf("دسترسی پذیری", "دسترسی‌پذیری", "امکانات دسترسی", "قابلیت های دسترسی")),
        APPS("مدیریت برنامه", listOf("برنامه های نصب", "مدیریت برنامه", "اپلیکیشن ها", "برنامه های گوشی", "برنامه های نصب شده", "اپ های نصب شده", "لیست برنامه ها", "فهرست برنامه ها")),
        PRIVACY("حریم خصوصی", listOf("حریم خصوصی", "پرایوسی", "تنظیمات خصوصی", "امنیت و حریم خصوصی")),
        VOLUME("صدا", listOf("صدای بیشتر", "صدای کمتر", "صدا", "ولوم", "ولوم صدا", "بلندی صدا", "صدای گوشی", "صدای رسانه", "صداشو", "صداتو", "بلندی ولوم", "حجم صدا", "صدای موزیک", "صدای آهنگ", "صدای پخش", "صدای فیلم", "صدای ویدیو", "صدای رسانه ها", "ولوم رسانه")),
        SPEAKERPHONE("بلندگوی تماس", listOf("بلندگو", "بلندگوی تماس", "اسپیکر تماس", "اسپیکر", "حالت بلندگو", "روی بلندگو", "بلندگوی گوشی", "speakerphone")),
        BRIGHTNESS("روشنایی", listOf("روشنایی", "نور صفحه", "نور نمایشگر", "نور گوشی", "نور صفحه نمایش", "روشنایی صفحه", "نور ال سی دی", "نور ال سی دی گوشی", "نور صفحه گوشی", "نور نمایشگر", "نور ال سی دی", "نور صفحه نمایش")),
        CAMERA("دوربین", listOf("دوربین", "کمرا", "camera", "دوربین گوشی", "اپ دوربین", "برنامه عکاسی")),
        MUSIC("موسیقی", listOf("آهنگ", "موسیقی", "موزیک", "ترانه", "پلیر موسیقی", "پخش کننده موسیقی", "برنامه آهنگ", "اهنگ", "موزیک پلیر", "پخش آهنگ")),
        MAPS("نقشه", listOf("نقشه", "مسیریاب", "مپ", "گوگل مپس", "نقشه گوگل", "مسیریابی", "برنامه مسیر یابی")),
        ALARM("آلارم", listOf("آلارم", "زنگ بیدارباش", "زنگ هشدار", "ساعت زنگ دار", "زنگ ساعت", "بیدارباش", "هشدار ساعت", "زنگ صبح", "بیدارم کن", "منو بیدار کن")),
        PHONE("تلفن", listOf("تلفن", "تماس", "شماره گیر", "شماره گیری", "تماس تلفنی", "زنگ بزن", "زنگ بزن به", "تماس بگیر", "بهش زنگ بزن", "تلفن گوشی", "برنامه تماس", "شماره‌گیر")),
        MESSAGES("پیامک", listOf("پیامک", "پیامک ها", "اس ام اس", "اس ام اس ها", "sms", "پیام متنی", "پیام ها", "پیام بده", "پیام بفرست", "پیامک بفرست", "اس ام اس بفرست", "متن پیام", "پیام های متنی", "صندوق پیامک")),
        CALENDAR("تقویم", listOf("تقویم", "رویداد", "قرار ملاقات", "برنامه روزانه", "تقویم گوشی", "یادآور قرار")),
        CONTACTS("مخاطبین", listOf("مخاطبین", "مخاطبا", "مخاطب", "کانتکت", "کانتکت ها", "دفترچه تلفن", "شماره های ذخیره شده", "لیست مخاطبین", "دفتر تلفن")),
        FILES("فایل ها", listOf("فایل ها", "فایل های من", "فایلای من", "فایلای گوشی", "مدیریت فایل", "فایل من", "فایل منیجر", "مدیر فایل", "پوشه ها", "اسناد و فایل ها")),
        TIMER("تایمر", listOf("تایمر", "زمان سنج", "شمارش معکوس", "کرنومتر", "زمان‌سنج", "شمارشگر", "کرنومتر گوشی")),
        SETTINGS("تنظیمات", listOf("تنظیمات", "ستینگ", "settings", "تنظیمات گوشی", "تنظیمات موبایل", "تنظیمات دستگاه"))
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
        "روشن کن", "روشن کنی", "روشنش کن", "روشن بشه", "روشن شه", "روشنش کنه", "بزن روشنش کن", "روشنش نگه دار", "روشن بمون", "روشن نگهش دار", "فعال نگهش دار", "بذار کار کنه",
        "فعال کن", "فعال کنی", "فعال بشه", "فعال کنش", "راه اندازی کن", "به کار بنداز", "وصل کن", "وصل کنی", "اتصال بده", "متصلش کن", "ارتباط برقرار کن",
        "وصل شو", "متصل شو", "وصلش کن", "راه بنداز", "راهش بنداز",
        "بزن روشن شه", "بذار روشن بشه", "بذار روشن بمونه",
        "لطفا روشنش کن", "لطفاً فعالش کن", "روشنش نگه دار", "روشن باقی بمونه", "روشنش بذار", "روشن نگهش دار", "روشن بمونه", "بذار روشن باشه", "فعال باقی بمونه",
        "اتصالش رو برقرار کن", "دوباره وصلش کن", "فعال نگه دار", "روشنش کن دیگه",
        "روشنش کن لطفاً", "روشن کن لطفا", "بذار روی اسپیکر", "بذار روی بلندگو", "روی اسپیکر بذار", "روی بلندگو بذار", "از بلندگو پخش کن", "ببر روی بلندگو"
    )
    private val disablePhrases = listOf(
        "خاموش کن", "خاموش کنی", "خاموشش کن", "خاموش بشه", "خاموش شه", "خاموشش کن دیگه", "از مدار خارج کن", "از دسترس خارج کن",
        "خاموشش کنه", "غیرفعال کن", "غیرفعال کنی", "غیرفعال بشه",
        "قطع کن", "قطع کنی", "قطعش کن", "قطع شه", "اتصال رو قطع کن", "ارتباط رو قطع کن", "ببند", "ببندی",
        "از کار بنداز", "بذار خاموش بشه", "نذار روشن بمونه",
        "لطفا خاموشش کن", "غیرفعالش کن", "اتصالش رو قطع کن", "دیگه روشن نباشه",
        "خاموش باقی بمونه", "خاموشش نگه دار", "خاموشش بذار", "بذار خاموش باشه", "غیرفعال باقی بمونه"
    )
    private val increasePhrases = listOf("زیاد کن", "زیادتر کن", "بیشتر کن", "صدای بیشتر", "صدا بیشتر", "صدا را زیاد", "ولوم را زیاد", "نور بیشتر", "نور را زیاد", "بیشترش کن", "ببر بالا", "ببرش بالا", "بکش بالا", "ببرش ته", "تا ته زیاد کن", "یه کم ببر بالا",
        "ببر تا آخر", "بلندتر کن", "صداشو ببر بالا", "افزایش بده", "تا آخر زیاد کن", "بذار آخر",
        "یه مقدار بیشترش کن", "کمی زیادترش کن", "بالاترش ببر", "بذار روی بیشترین حالت", "یه ذره زیاد کن", "تا ته ببر بالا", "بیشترینش کن")
    private val decreasePhrases = listOf("کم کن", "کمتر کن", "صدای کمتر", "صدا کمتر", "صدا را کم", "ولوم را کم", "نور کمتر", "نور را کم", "کمترش کن", "بیار پایین", "بیارش پایین", "بکش پایین", "یه کم بیار پایین", "آهسته تر کن", "ساکت تر کن",
        "صداشو کم کن", "آروم تر کن", "آروم‌تر کن", "آروم کن", "کاهش بده", "تا آخر کم کن",
        "یه مقدار کمترش کن", "کمی پایین‌تر بیارش", "بذار روی کمترین حالت", "کمترش کن لطفا", "یه ذره کم کن", "تا ته بیار پایین", "کمترینش کن")
    private val setPhrases = listOf("تنظیم کن", "تنظیمش کن", "بذار", "قرار بده", "ثبت کن")
    private val openPhrases = listOf("باز کن", "بازش کن", "باز کنی", "بازش کنی", "اجرا کن", "اجرا کنی", "اجراش کنی", "بیارش بالا", "بیاورش بالا", "بیار بالا", "بیاور بالا", "نشون بده", "نمایش بده", "نشونم بده", "بیار جلو", "برو تو", "برو توی", "برو داخل", "برو به",
        "واردش شو", "برو داخلش", "برنامه رو بیار بالا", "صفحه اش رو باز کن", "باز کنم", "باز کنید", "باز نمایید", "باز بفرمایید", "نشون بدی", "اجرا کنم", "اجرا کنید",
        "برو توش", "ببرم تو", "ببر داخل", "برو سراغ", "بیا تو", "بیار بالا برام", "بازش کن لطفا", "بازش کن لطفاً", "میشه باز کنی", "میشه اجرا کنی")

    /** Unknown and ambiguous natural speech need semantic-model fallback. */
    internal fun shouldConsultLocalModel(kind: Kind): Boolean =
        kind == Kind.UNKNOWN || kind == Kind.AMBIGUOUS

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


    /** Broadly recognizes natural Persian questions about the current date or time. */
    /** Recognizes colloquial statements that ask the assistant to confirm today's ordinal date. */
    private fun isTodayOrdinalStatement(text: String): Boolean {
        if (!PersianIntentEngine.containsPhrase(text, "امروز")) return false
        val ordinalVariants = (1..31).flatMap { day ->
            val ordinal = PersianIntentEngine.canonicalize(DeviceDateTime.persianOrdinalDay(day))
            listOf(
                ordinal,
                ordinal.replace("و", "و "),
                ordinal.replace(" و", "و "),
                ordinal.replace(" و", "و"),
                ordinal.replace(" ", "")
            )
        }
        val hasOrdinal = ordinalVariants.any { PersianIntentEngine.containsPhrase(text, it) } ||
            Regex("""امروز\s+\d{1,2}(?:\s*(?:ام|م))?(?=\s|$)""").containsMatchIn(text)
        val hasStatement = listOf("هست", "است", "هستش", "می باشد", "درسته", "درست است")
            .any { PersianIntentEngine.containsPhrase(text, it) }
        return hasOrdinal && hasStatement
    }

    fun isDateTimeQuestion(input: String): Boolean {
        val text = PersianIntentEngine.canonicalize(input)
            .trim().trimEnd('؟', '?', '.', '!')
        if (text.isBlank()) return false

        // Do not mistake requests to change settings, create alarms, or ask about
        // somebody else's birthday/history for questions about the current date.
        val actionOrHistoricalContext = listOf(
            "تنظیمات", "تنظیم کن", "تغییر بده", "عوض کن", "باز کن",
            "زنگ بگذار", "آلارم", "هشدار", "یادآور", "قرار ملاقات",
            "تولد", "متولد", "سالگرد", "تاریخ انقضا"
        )
        if (actionOrHistoricalContext.any { PersianIntentEngine.containsPhrase(text, it) }) {
            return false
        }

        val currentContext = listOf(
            "امروز", "الان", "اکنون", "حالا", "فعلی", "همین الان",
            "این روز", "این ماه", "سال جاری", "سال کنونی", "امسال", "گوشی", "موبایل", "دستگاه"
        ).any { PersianIntentEngine.containsPhrase(text, it) }
        val dateTerms = listOf(
            "تاریخ", "روز", "چندمه", "چندم ماه", "ماه", "سال",
            "شمسی", "میلادی", "امروز چند", "روز هفته"
        ).any { PersianIntentEngine.containsPhrase(text, it) }
        val timeTerms = listOf(
            "ساعت", "چه وقته", "وقت چنده", "زمان", "دقیقه",
            "الان چنده", "ساعت چنده", "چه ساعتی"
        ).any { PersianIntentEngine.containsPhrase(text, it) }

        val directQuestion = listOf(
            "تاریخ چنده", "تاریخ چیه", "تاریخ امروز", "امروز چندمه",
            "امروز چه روزیه", "چه روزیه", "امروز چه روزی", "امروز چند شنبه",
            "امروز چندشنبه", "چندمه", "چندم ماهه", "تاریخ چیه",
            "چه ماهی هستیم", "ماه چنده", "ماه چندمه",
            "سال چنده", "سال چندیم", "امسال چندیم", "چه سالیه", "چه سالی هستیم", "روز و ماه و سال", "امروز چندم ماهیم",
            "الان ساعت", "ساعت چنده", "چه ساعتیه", "وقت چنده",
            "امروز به میلادی", "امروز به شمسی"
        ).any { PersianIntentEngine.containsPhrase(text, it) }

        return directQuestion || isTodayOrdinalStatement(text) || (currentContext && (dateTerms || timeTerms))
    }

    /** Detects weekday requests, including common spoken variants. */
    fun isWeekdayQuestion(input: String): Boolean {
        val text = PersianIntentEngine.canonicalize(input)
        return listOf(
            "چندشنبه", "چند شنبه", "روز هفته", "چه روزی از هفته",
            "اسم روز", "نام روز هفته", "امروز چه روزیه از هفته"
        ).any { PersianIntentEngine.containsPhrase(text, it) }
    }

    /** Detects the numeric day within the current month. */
    fun isDayOfMonthQuestion(input: String): Boolean {
        val text = PersianIntentEngine.canonicalize(input)
        if (isWeekdayQuestion(text)) return false
        return listOf(
            "امروز چه روزیه", "امروز چه روزی است", "امروز چندمه",
            "امروز چندم", "امروز روز چندمه", "امروز روز چنده",
            "امروز چندم ماهه", "الان چندمه", "چندمه", "چه روزیه",
            "روز ماه چنده",
            "تاریخ امروز چندمه", "چندم ماهیم", "امروز روز چندم"
        ).any { PersianIntentEngine.containsPhrase(text, it) } ||
            (PersianIntentEngine.containsPhrase(text, "امروز") &&
                (PersianIntentEngine.containsPhrase(text, "روز") ||
                    PersianIntentEngine.containsPhrase(text, "چندم"))) || isTodayOrdinalStatement(text)
    }

    /** Finds a target word that appears to be cut off; it never resolves it as a command. */
    private fun incompleteTargetCandidates(raw: String): List<Target> {
        var text = PersianIntentEngine.canonicalize(raw).trim().trimEnd('؟', '?', '.', '!')
        listOf("لطفا ", "لطفاً ", "خواهشا ", "خواهشاً ").forEach {
            if (text.startsWith(it)) text = text.removePrefix(it).trimStart()
        }
        if (text.length < 3) return emptyList()
        return Target.entries.filter { target ->
            target.phrases.any { phrase ->
                val candidate = PersianIntentEngine.canonicalize(phrase)
                candidate.startsWith(text) && candidate != text
            }
        }
    }

    /** Detects a clipped imperative such as «روشن کـ...», which must not reach the model as a guess. */
    private fun isIncompleteActionFragment(raw: String): Boolean {
        val text = PersianIntentEngine.canonicalize(raw).trim().trimEnd('؟', '?', '.', '!')
        if (text.length < 4) return false
        val actions = enablePhrases + disablePhrases + increasePhrases + decreasePhrases +
            setPhrases + openPhrases
        return actions.any { PersianIntentEngine.canonicalize(it).startsWith(text) }
    }

    /**
     * Persian state-preference phrasing is not always a refusal.
     * «روشن نباشه» requests DISABLE, while «خاموش نباشه» requests ENABLE.
     * «نمی‌خواهم خاموش شود» requests ENABLE; a prohibition against turning
     * something on remains a negation and must not trigger an action.
     */
    private fun requestedStateOperation(text: String): Operation? {
        val value = PersianIntentEngine.canonicalize(text)
        return when {
            Regex("""نمی خواهم.*(?:خاموش|غیرفعال|قطع).*(?:باشه|باشد|بشه|شه|شود|بمونه|بماند)""").containsMatchIn(value) ->
                Operation.ENABLE
            Regex("""نمی خواهم.*(?:وصل|متصل).*(?:باشه|باشد|بشه|شه|شود|بمونه|بماند)""").containsMatchIn(value) ->
                Operation.DISABLE
            Regex("""(?:وصل|متصل)\s+(?:نباشه|نباشد|نشه|نشود)""").containsMatchIn(value) ->
                Operation.DISABLE
            Regex("""(?:روشن|فعال)\s+(?:نباشه|نباشد|نشه|نشود)""").containsMatchIn(value) ->
                Operation.DISABLE
            Regex("""(?:خاموش|غیرفعال)\s+(?:نباشه|نباشد|نشه|نشود)""").containsMatchIn(value) ->
                Operation.ENABLE
            !value.startsWith("نمی خواهم ") &&
                Regex("""(?:خاموش|غیرفعال)\s+(?:باشه|باشد|بمونه|بماند|هست|است|بشه|شود)""").containsMatchIn(value) ->
                Operation.DISABLE
            !value.startsWith("نمی خواهم ") &&
                Regex("""(?:روشن|فعال)\s+(?:باشه|باشد|بمونه|بماند|هست|است|بشه|شود)""").containsMatchIn(value) ->
                Operation.ENABLE
            else -> null
        }
    }

    data class ConditionalClause(
        val condition: String,
        val whenTrue: String,
        val whenFalse: String? = null
    )

    /** Parses conditional clauses without executing either branch. */
    fun parseConditional(raw: String): ConditionalClause? {
        val text = PersianIntentEngine.canonicalize(raw)
        val prefix = Regex("""^(?:اگر|چنانچه|در صورتی که|به شرطی که)\s+""")
        if (!prefix.containsMatchIn(text)) return null
        val body = text.replaceFirst(prefix, "").trim()
        val branches = body.split(
            Regex("""\s+(?:وگرنه|در غیر این صورت|و در غیر این صورت)\s+"""),
            limit = 2
        )
        val main = branches.firstOrNull().orEmpty()
        val alternate = branches.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
        val explicit = Regex("""^(.+?)\s+(?:آن وقت|ان وقت|اون وقت|در این صورت|آنگاه|انگاه)\s+(.+)$""").find(main)
        val comma = Regex("""^(.+?)[،؛;]\s*(.+)$""").find(main)
        // PersianTextNormalizer removes comma punctuation. Recover the
        // condition/action boundary from common state predicates when that
        // punctuation was the only separator.
        val status = Regex(
            """^(.+?(?:روشن|خاموش|وصل|قطع|کم|زیاد|فعال|غیرفعال)\\s+(?:بود|بوده|است|هست|نیست|نبود|نباشد|نباشه))\\s+(.+)$"""
        ).find(main)
        val condition = (explicit?.groupValues?.get(1) ?: comma?.groupValues?.get(1)
            ?: status?.groupValues?.get(1))?.trim() ?: return null
        val whenTrue = (explicit?.groupValues?.get(2) ?: comma?.groupValues?.get(2)
            ?: status?.groupValues?.get(2))?.trim() ?: return null
        if (condition.isBlank() || whenTrue.isBlank()) return null
        return ConditionalClause(condition, whenTrue, alternate)
    }

    fun isCancelFollowUp(raw: String): Boolean {
        val text = PersianIntentEngine.canonicalize(raw)
        return listOf(
            "لغو کن", "لغوش کن", "اون رو لغو کن", "اونو لغو کن",
            "همون رو لغو کن", "قبلی رو لغو کن", "بی خیالش شو", "بیخیالش شو", "بی خیال شو", "منصرف شدم"
        ).any { PersianIntentEngine.containsPhrase(text, it) }
    }

    fun isNextFollowUp(raw: String): Boolean {
        val text = PersianIntentEngine.canonicalize(raw)
        return listOf("بعدش", "بعدی", "مرحله بعد", "ادامه بده", "برو بعدی", "بعد رو انجام بده")
            .any { PersianIntentEngine.containsPhrase(text, it) }
    }

    fun isCorrection(raw: String): Boolean {
        val text = PersianIntentEngine.canonicalize(raw)
        return Regex("""^(?:نه\s*)?(?:منظورم(?:\s+این(?:ه| است| بود)\s+که)?|اصلاح\s*می\s*کنم|اصلاحش\s*می\s*کنم)""").containsMatchIn(text)
    }

    /** Explicit requests to read the currently visible app/page. */
    fun isSendLastReadTextRequest(raw: String): Boolean {
        val text = PersianIntentEngine.canonicalize(raw)
        val refersToReadText = listOf(
            "همین متن", "این متن", "همون متن", "اون متن", "متنی که خواندی",
            "متنی که خوندی", "متنی که در مرورگر خواندی", "متنی که از صفحه خواندی",
            "متن خوانده شده", "متن صفحه", "چیزی که خوندی"
        ).any { PersianIntentEngine.containsPhrase(text, it) }
        val asksToSend = listOf(
            "بفرست", "ارسال کن", "پیامک کن", "اس ام اس کن",
            "پیام بده", "ارسالش کن", "بفرستش"
        ).any { PersianIntentEngine.containsPhrase(text, it) }
        return refersToReadText && asksToSend
    }

    fun isReadScreenRequest(raw: String): Boolean {
        val text = PersianIntentEngine.canonicalize(raw)
        val pageTerms = listOf(
            "صفحه فعلی", "صفحه فعلی رو", "صفحه ای که الان توش هستم",
            "صفحه ای که الان داخلش هستم", "همین صفحه", "این صفحه",
            "صفحه مرورگر", "صفحه browser", "صفحه چت", "صفحه گفتگو",
            "متن صفحه", "محتوای صفحه", "صفحه فیلی"
        )
        val readTerms = listOf("بخون", "بخوان", "برام بخون", "برای من بخون", "رو بخون", "را بخوان", "متنش رو بخون")
        return pageTerms.any { PersianIntentEngine.containsPhrase(text, it) } &&
            (readTerms.any { PersianIntentEngine.containsPhrase(text, it) } ||
                pageTerms.any { it == text || text == it + " رو" || text == it + " را" })
    }

    fun understand(raw: String, previousTarget: Target? = null, previousAppName: String? = null): Result {
        val normalizedInput = PersianIntentEngine.canonicalize(raw)
        val correctionPrefix = Regex("""^(?:نه[, ]*)?(?:منظورم(?: اینه که| این است که| این بود که)?|اصلاح می کنم که|اصلاحش می کنم که)\s*""")
        val corrected = normalizedInput.replaceFirst(correctionPrefix, "").trim()
        if (corrected.isNotBlank() && corrected != normalizedInput) {
            return understand(corrected, previousTarget, previousAppName).copy(normalizedCommand = corrected)
        }
        val text = normalizedInput
        if (text.isBlank()) return Result(Kind.UNKNOWN)

        val actionMarkers = enablePhrases + disablePhrases + increasePhrases +
            decreasePhrases + setPhrases + openPhrases
        val containsActionVerb = actionMarkers.any { PersianIntentEngine.containsPhrase(text, it) } ||
            Regex("""(?:^|\s)وارد\s+.+\s+شو(?:$|\s)""").containsMatchIn(text)
        // A polite/question-shaped command ("می‌شه وای‌فای رو خاموش کنی؟")
        // remains an action request; only genuine information questions are QUESTION.
        if (PersianIntentEngine.isInformationRequest(text) && !containsActionVerb) {
            return Result(Kind.QUESTION, normalizedCommand = text, confidence = 0.96f)
        }
        // Negative observations are reports, not refusals or device commands.
        // Leave them for semantic interpretation instead of treating every
        // occurrence of "نمی..." as a request not to act.
        val problemReportPhrases = listOf(
            "نمی شنوم", "نمی شنوه", "نمی بینم", "کار نمی کند", "کار نمی کنه",
            "کار نمیکنه", "وصل نیست", "وصل نمی شود", "وصل نمیشه", "روشن نیست",
            "خاموش نیست", "باز نمی شود", "باز نمیشه", "بالا نمیاد", "بالا نمی آید",
            "عمل نمی کند", "عمل نمی کنه", "مشکل دارم", "خراب شده", "قطع شده"
        )
        if (problemReportPhrases.any { PersianIntentEngine.containsPhrase(text, it) }) {
            return Result(
                Kind.UNKNOWN,
                normalizedCommand = text,
                clarification = "این جمله شبیه گزارش وضعیت یا مشکل است، نه فرمان تغییر تنظیمات."
            )
        }
        val politeIfPrefix = listOf(
            "اگر ممکنه ", "اگر ممکن است ", "اگر می شود ", "اگر امکان دارد ",
            "اگر امکانش هست ", "اگر امکان داره ", "اگر لطف کنید ", "لطفا اگر ", "لطفاً اگر ", "لطفا چنانچه ", "لطفاً چنانچه "
        ).any { text.startsWith(it) }
        if (!politeIfPrefix && listOf(
                "اگر ", "چنانچه ", "هر وقت ", "در صورتی که ", "به شرطی که ", "وگرنه", "در غیر این صورت", "اون موقع"
            ).any { PersianIntentEngine.containsPhrase(text, it) }) {
            return Result(
                Kind.AMBIGUOUS,
                normalizedCommand = text,
                clarification = "درخواست شما شرطی است؛ هنوز اجرای شرط و مسیر جایگزین پشتیبانی نمی‌شود. لطفاً فرمان را بدون شرط بیان کنید."
            )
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
            "اینترنت بی سیم", "شبکه بی سیم", "اینترنت خونه", "نت خونه", "مودم", "شبکه خانگی", "اینترنت گوشی", "نت گوشی", "نت همراه", "اینترنت خط", "اینترنت خطم", "نت سیم کارت", "دیتای گوشی", "دیتا گوشی", "اینترنت اشتراکی", "هات اسپات", "اشتراک اینترنت", "نقطه اتصال",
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
        val specificMatches = relevantMatches.filter { candidate ->
            relevantMatches.none { other ->
                other.first != candidate.first &&
                    other.second.length > candidate.second.length &&
                    other.second.contains(candidate.second)
            }
        }
        val matchedTargets = specificMatches.map { it.first }.distinct()
        val hasPreviousReference = listOf(
            "همون", "همان", "اونو", "اون را", "اون رو", "همونو", "همون را",
            "قبلی", "قبلی را", "قبلی رو", "قبلیش", "همون قبلی", "اون یکی", "همون مورد"
        ).any { PersianIntentEngine.containsPhrase(commandText, it) }
        if (matchedTargets.isEmpty() && previousAppName != null && hasPreviousReference &&
            openPhrases.any { PersianIntentEngine.containsPhrase(commandText, it) }
        ) {
            return Result(
                Kind.APP_LAUNCH,
                normalizedCommand = "برنامه $previousAppName را باز کن",
                confidence = 0.84f
            )
        }
        if (matchedTargets.isEmpty() && previousTarget != null &&
            listOf(
                "همون", "همان", "اونو", "اون را", "اون رو", "همونو", "همون را",
                "قبلی", "قبلی را", "قبلی رو", "قبلیش", "همون قبلی", "اون یکی", "همون مورد"
            ).any {
                PersianIntentEngine.containsPhrase(commandText, it)
            }
        ) {
            val followUpOperation = when {
                requestedState != null -> requestedState
                Regex("""(?:خاموش|غیرفعال)$""").containsMatchIn(commandText) -> Operation.DISABLE
                Regex("""(?:روشن|فعال)$""").containsMatchIn(commandText) -> Operation.ENABLE
                (previousTarget == Target.VOLUME || previousTarget == Target.BRIGHTNESS) &&
                    listOf("بیشتر", "بلندتر", "بالا", "زیادتر").any { PersianIntentEngine.containsPhrase(commandText, it) } -> Operation.INCREASE
                (previousTarget == Target.VOLUME || previousTarget == Target.BRIGHTNESS) &&
                    listOf("کمتر", "پایین", "آروم تر", "آهسته تر").any { PersianIntentEngine.containsPhrase(commandText, it) } -> Operation.DECREASE
                enablePhrases.any { PersianIntentEngine.containsPhrase(commandText, it) } -> Operation.ENABLE
                disablePhrases.any { PersianIntentEngine.containsPhrase(commandText, it) } -> Operation.DISABLE
                increasePhrases.any { PersianIntentEngine.containsPhrase(commandText, it) } -> Operation.INCREASE
                decreasePhrases.any { PersianIntentEngine.containsPhrase(commandText, it) } -> Operation.DECREASE
                setPhrases.any { PersianIntentEngine.containsPhrase(commandText, it) } -> Operation.SET
                openPhrases.any { PersianIntentEngine.containsPhrase(commandText, it) } -> Operation.OPEN
                else -> Operation.UNSPECIFIED
            }
            if (followUpOperation != Operation.UNSPECIFIED) {
                val contextual = Result(
                    Kind.ACTION,
                    previousTarget,
                    followUpOperation,
                    commandText,
                    confidence = 0.82f
                )
                if (isCompatibleAction(contextual)) return contextual
                return Result(
                    Kind.AMBIGUOUS,
                    normalizedCommand = text,
                    clarification = "منظورتان مورد قبلی است؛ اما این عملیات برای آن پشتیبانی نمی‌شود."
                )
            }
        }
        if (matchedTargets.isEmpty() && hasPreviousReference &&
            previousTarget == null && previousAppName == null
        ) {
            return Result(
                Kind.AMBIGUOUS,
                normalizedCommand = text,
                clarification = "به مورد قبلی اشاره می‌کنید، اما مورد قبلی در دسترس نیست؛ لطفاً نام آن را بگویید."
            )
        }
        if (matchedTargets.size > 1) {
            return Result(
                Kind.AMBIGUOUS,
                normalizedCommand = text,
                clarification = "در جمله چند موضوع مختلف وجود دارد؛ منظورتان کدام‌یک است؟"
            )
        }
        val target = matchedTargets.singleOrNull() ?: run {
            val partialTargets = incompleteTargetCandidates(commandText)
            if (partialTargets.isNotEmpty()) {
                val choices = partialTargets.map { it.canonical }.distinct().joinToString(" یا ")
                return Result(
                    Kind.AMBIGUOUS,
                    normalizedCommand = text,
                    clarification = "نام هدف ناقص شنیده شد؛ منظورتان $choices است؟ لطفاً کامل بگویید."
                )
            }
            if (isIncompleteActionFragment(commandText) ||
                (enablePhrases + disablePhrases + increasePhrases + decreasePhrases + setPhrases + openPhrases)
                    .any { PersianIntentEngine.containsPhrase(commandText, it) }
            ) {
                return Result(
                    Kind.AMBIGUOUS,
                    normalizedCommand = text,
                    clarification = "فرمان ناقص است؛ لطفاً مشخص کنید چه چیزی را و دقیقاً چه کاری انجام بدهم."
                )
            }
            return if (PersianIntentEngine.isAppLaunchRequest(text)) {
                Result(Kind.APP_LAUNCH, normalizedCommand = text, confidence = 0.90f)
            } else Result(Kind.UNKNOWN, normalizedCommand = text)
        }
        val operation = requestedState ?: when {
            enablePhrases.any { PersianIntentEngine.containsPhrase(commandText, it) } -> Operation.ENABLE
            disablePhrases.any { PersianIntentEngine.containsPhrase(commandText, it) } -> Operation.DISABLE
            increasePhrases.any { PersianIntentEngine.containsPhrase(commandText, it) } -> Operation.INCREASE
            decreasePhrases.any { PersianIntentEngine.containsPhrase(commandText, it) } -> Operation.DECREASE
            target in setOf(Target.VOLUME, Target.BRIGHTNESS) &&
                PersianCommandParameters.parseVolumePercent(commandText) != null -> Operation.SET
            target == Target.TIMER && PersianCommandParameters.parseTimerSeconds(commandText) != null -> Operation.SET
            target == Target.ALARM && PersianCommandParameters.parseAlarmTime(commandText) != null -> Operation.SET
            setPhrases.any { PersianIntentEngine.containsPhrase(commandText, it) } -> Operation.SET
            openPhrases.any { PersianIntentEngine.containsPhrase(commandText, it) } ||
                Regex("""(?:^| )وارد .+ شو$""").containsMatchIn(commandText) -> Operation.OPEN
            else -> Operation.UNSPECIFIED
        }
        if (operation == Operation.UNSPECIFIED) {
            return Result(
                Kind.AMBIGUOUS,
                target = target,
                normalizedCommand = text,
                clarification = "موضوع «${target.canonical}» را متوجه شدم، اما فرمان کامل نیست؛ می‌خواهید آن را باز کنم، روشن/خاموش کنم یا کار دیگری انجام بدهم؟"
            )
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
