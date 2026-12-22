package inc.`fun`.joyride

/**
 * Conservative multi-step planner. It only decomposes explicitly sequenced
 * commands that map to existing allowlisted handlers; each step needs a tap.
 */
object AssistantCommandPlanner {
    private val separators = Regex("""\s+(?:و\s+بعد(?:ش)?(?!\s+از\s+تماس)|و\s+سپس|بعد\s+از\s+(?:اون|آن)|بعد(?:ش)?(?!\s+از\s+تماس)|سپس)\s+""")

    fun hasExplicitSequence(raw: String): Boolean {
        val isPostCallKeypadCommand =
            PersianCommandUnderstanding.isExplicitPhoneCommand(raw) &&
                PersianIntentEngine.extractPostCallDtmf(raw) != null
        return !isPostCallKeypadCommand && separators.containsMatchIn(raw)
    }

    fun createPlan(raw: String): List<String>? {
        val steps = raw.split(separators).map { it.trim().trim(',', '،', ';', '؛', '.') }.filter { it.isNotBlank() }
        if (steps.size !in 2..20) return null
        if (steps.any { PersianIntentEngine.isExplicitlyNegated(it) }) return null
        if (steps.any { !isSupportedStep(it) }) return null
        return steps
    }

    private fun isSupportedStep(raw: String): Boolean {
        val q = PersianIntentEngine.canonicalize(raw)
        // Keep calls and SMS out of plans even when the local parser cannot
        // classify their wording; the direct-command detectors are broader.
        if (PersianCommandUnderstanding.isExplicitPhoneCommand(raw) ||
            PersianCommandUnderstanding.isExplicitMessageCommand(raw)
        ) return false
        // Calls and SMS have their own recipient/confirmation state machines.
        // Nesting them inside a plan would let a generic plan "yes" bypass or
        // consume the separate confirmation, so require those actions standalone.
        val understood = PersianCommandUnderstanding.understand(raw)
        if (understood.kind == PersianCommandUnderstanding.Kind.ACTION &&
            understood.target in setOf(
                PersianCommandUnderstanding.Target.PHONE,
                PersianCommandUnderstanding.Target.MESSAGES
            )
        ) return false
        // Destructive reminder cancellation always gets its own spoken confirmation.
        if (understood.kind == PersianCommandUnderstanding.Kind.ACTION &&
            understood.target == PersianCommandUnderstanding.Target.REMINDER &&
            understood.operation == PersianCommandUnderstanding.Operation.CANCEL
        ) return false
        val isExplicitAction = PersianIntentEngine.isAppLaunchRequest(q) ||
            (understood.kind == PersianCommandUnderstanding.Kind.SEARCH ||
                (understood.kind == PersianCommandUnderstanding.Kind.ACTION &&
                    understood.operation != PersianCommandUnderstanding.Operation.UNSPECIFIED &&
                    PersianCommandUnderstanding.isCompatibleAction(understood))) ||
            listOf("عکس بگیر", "پخش کن", "تماس بگیر", "زنگ بزن", "پیام بده", "پیامک بده")
                .any { PersianIntentEngine.containsPhrase(q, it) }
        if (!isExplicitAction) return false
        return PersianIntentEngine.isAppLaunchRequest(q) ||
            listOf(
                "وای فای", "وایفای", "wifi", "حالت پرواز", "موقعیت مکانی",
                "لوکیشن", "باتری", "ذخیره انرژی", "هات اسپات", "نقطه اتصال",
                "زبان گوشی", "زبان دستگاه", "تاریخ", "ساعت گوشی",
                "دسترسی پذیری", "مدیریت برنامه", "حریم خصوصی", "بلوتوث",
                "تنظیمات", "دوربین", "عکس بگیر", "آلارم", "زنگ بیدارباش",
                "آهنگ", "موسیقی", "موزیک", "نقشه", "مسیر", "جستجو",
                "سرچ", "گوگل", "صدای بیشتر", "صدا رو زیاد", "صدای کمتر",
                "صدا رو کم", "روشنایی", "نور صفحه", "تلفن", "تماس", "شماره گیر",
                "پیامک", "اس ام اس", "تقویم", "مخاطبین", "دفترچه تلفن",
                "مدیریت فایل", "فایل های من", "تایمر", "زمان سنج",
                "رویداد", "جلسه", "یادآوری", "یادم بنداز", "یادآوری کن"
            ).any { PersianIntentEngine.matchesAny(q, it) }
    }
}
