package inc.`fun`.joyride

/**
 * Conservative multi-step planner. It only decomposes explicitly sequenced
 * commands that map to existing allowlisted handlers; each step needs a tap.
 */
object AssistantCommandPlanner {
    private val separators = Regex(
        """(?:\s*(?:،|,|؛|;)\s*|\s+)(?:(?:و\s+)?بعد\s+از\s+(?:اون|آن)|(?:و\s+)?پس\s+از\s+(?:اون|آن)|(?:و\s+)?در\s+ادامه|(?:و\s+)?سپس|(?:و\s+)?بعد(?:ش)?)\s+"""
    )

    fun createPlan(raw: String): List<String>? {
        if (listOf("اگر ", "چنانچه ", "در صورتی که ", "به شرطی که ", "وگرنه", "در غیر این صورت")
                .any { PersianIntentEngine.containsPhrase(raw, it) }) return null
        val steps = raw.split(separators)
            .map { it.trim().trim(',', '،', ';', '؛', '.') }
            .map { step ->
                step.replaceFirst(
                    Regex("""^(?:در\s+ابتدا|ابتدا|مرحله\s+اول|اولاً|اول)\s+"""),
                    ""
                ).trim()
            }
            .filter { it.isNotBlank() }
        if (steps.size !in 2..20) return null
        if (steps.any {
                PersianCommandUnderstanding.understand(it).kind ==
                    PersianCommandUnderstanding.Kind.NEGATED
            }) return null
        if (steps.any { !isSupportedStep(it) }) return null
        return steps
    }

    private fun isSupportedStep(raw: String): Boolean {
        val q = PersianIntentEngine.canonicalize(raw)
        val isExplicitAction = PersianIntentEngine.isAppLaunchRequest(q) ||
            (PersianCommandUnderstanding.understand(raw).let { result ->
                result.kind == PersianCommandUnderstanding.Kind.SEARCH ||
                    (result.kind == PersianCommandUnderstanding.Kind.ACTION &&
                        result.operation != PersianCommandUnderstanding.Operation.UNSPECIFIED &&
                        PersianCommandUnderstanding.isCompatibleAction(result))
            }) ||
            listOf("عکس بگیر", "پخش کن", "تماس بگیر", "زنگ بزن", "پیام بده", "پیامک بده")
                .any { PersianIntentEngine.containsPhrase(q, it) }
        if (!isExplicitAction) return false
        return PersianIntentEngine.isAppLaunchRequest(q) ||
            listOf(
                "وای فای", "وایفای", "wifi", "دیتای سیم کارت", "دیتا سیم کارت", "داده سیم کارت",
                "اینترنت سیم کارت", "داده همراه", "دیتای همراه", "دیتای موبایل",
                "دیتا موبایل", "اینترنت موبایل", "اینترنت همراه", "داده موبایل", "حالت پرواز", "موقعیت مکانی",
                "لوکیشن", "باتری", "ذخیره انرژی", "هات اسپات", "نقطه اتصال",
                "زبان گوشی", "زبان دستگاه", "تاریخ", "ساعت گوشی",
                "دسترسی پذیری", "مدیریت برنامه", "حریم خصوصی", "بلوتوث",
                "تنظیمات", "دوربین", "عکس بگیر", "آلارم", "زنگ بیدارباش",
                "آهنگ", "موسیقی", "موزیک", "نقشه", "مسیر", "جستجو",
                "سرچ", "گوگل", "صدای بیشتر", "صدا رو زیاد", "درصد", "صدای کمتر",
                "صدا رو کم", "روشنایی", "نور صفحه", "تلفن", "تماس", "شماره گیر",
                "پیامک", "اس ام اس", "تقویم", "مخاطبین", "دفترچه تلفن",
                "مدیریت فایل", "فایل های من", "تایمر", "زمان سنج"
            ).any { PersianIntentEngine.matchesAny(q, it) }
    }
}
