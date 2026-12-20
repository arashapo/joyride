package inc.`fun`.joyride

import java.time.Instant
import java.time.LocalDate
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Reads only the device's current clock and calendar; it does not request permissions or change settings. */
object DeviceDateTime {
    private val weekdays = listOf(
        "یکشنبه", "دوشنبه", "سه‌شنبه", "چهارشنبه",
        "پنجشنبه", "جمعه", "شنبه"
    )
    private val persianMonths = listOf(
        "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
        "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند"
    )
    private val jalaliBreaks = intArrayOf(
        -61, 9, 38, 199, 426, 686, 756, 818, 1111, 1181,
        1210, 1635, 2060, 2097, 2192, 2262, 2324, 2394,
        2456, 3178
    )

    fun answerForQuestion(input: String, nowMillis: Long = System.currentTimeMillis()): String {
        val zone = TimeZone.getDefault()
        val localDate = Instant.ofEpochMilli(nowMillis).atZone(zone.toZoneId()).toLocalDate()
        val jalali = toJalali(localDate)
        val weekday = weekdays[Calendar.getInstance(zone).apply { timeInMillis = nowMillis }
            .get(Calendar.DAY_OF_WEEK) - 1]

        return when {
            PersianCommandUnderstanding.isWeekdayQuestion(input) ->
                "امروز $weekday است.".toPersianDigits()
            PersianCommandUnderstanding.isDayOfMonthQuestion(input) ->
                "امروز ${persianOrdinalDay(jalali.day)} ${persianMonths[jalali.month - 1]} است.".toPersianDigits()
            else -> currentDateTimeReport(nowMillis)
        }
    }

    fun persianOrdinalDay(day: Int): String {
        val ordinals = listOf(
            "", "یکم", "دوم", "سوم", "چهارم", "پنجم", "ششم", "هفتم", "هشتم", "نهم",
            "دهم", "یازدهم", "دوازدهم", "سیزدهم", "چهاردهم", "پانزدهم", "شانزدهم",
            "هفدهم", "هجدهم", "نوزدهم", "بیستم", "بیست‌ویکم", "بیست‌ودوم",
            "بیست‌وسوم", "بیست‌وچهارم", "بیست‌وپنجم", "بیست‌وششم", "بیست‌وهفتم",
            "بیست‌وهشتم", "بیست‌ونهم", "سی‌ام", "سی‌ویکم"
        )
        require(day in 1..31) { "Persian calendar day must be between 1 and 31" }
        return ordinals[day]
    }

    fun currentDateTimeReport(nowMillis: Long = System.currentTimeMillis()): String {
        val zone = TimeZone.getDefault()
        val localDate = Instant.ofEpochMilli(nowMillis).atZone(zone.toZoneId()).toLocalDate()
        val jalali = toJalali(localDate)
        val calendar = Calendar.getInstance(zone).apply { timeInMillis = nowMillis }
        val weekday = weekdays[calendar.get(Calendar.DAY_OF_WEEK) - 1]
        val hour = calendar.get(Calendar.HOUR_OF_DAY)
        val minute = calendar.get(Calendar.MINUTE)

        val gregorian = SimpleDateFormat("yyyy/MM/dd", Locale.US).format(Date(nowMillis))
        val time = "%02d:%02d".format(Locale.US, hour, minute)
        val offsetMinutes = zone.getOffset(nowMillis) / 60000
        val sign = if (offsetMinutes >= 0) "+" else "-"
        val absoluteOffset = kotlin.math.abs(offsetMinutes)
        val offset = "UTC$sign%02d:%02d".format(
            Locale.US, absoluteOffset / 60, absoluteOffset % 60
        )
        val zoneName = zone.id

        return (
            "امروز $weekday، ${jalali.day} ${persianMonths[jalali.month - 1]} ${jalali.year} هجری شمسی است. " +
                "تاریخ میلادی: $gregorian. ساعت دستگاه: $time. " +
                "منطقه زمانی دستگاه: $zoneName ($offset)."
            ).toPersianDigits()
    }

    private data class JalaliDate(val year: Int, val month: Int, val day: Int)

    private fun toJalali(date: LocalDate): JalaliDate {
        var jy = date.year - 621
        var start = jalaliNewYearStart(jy)
        if (date.isBefore(start)) {
            jy--
            start = jalaliNewYearStart(jy)
        }
        val dayOfYear = (date.toEpochDay() - start.toEpochDay()).toInt() + 1
        val month: Int
        val day: Int
        if (dayOfYear <= 186) {
            month = (dayOfYear - 1) / 31 + 1
            day = (dayOfYear - 1) % 31 + 1
        } else {
            month = (dayOfYear - 187) / 30 + 7
            day = (dayOfYear - 187) % 30 + 1
        }
        return JalaliDate(jy, month, day)
    }

    private fun jalaliNewYearStart(jy: Int): LocalDate {
        val gy = jy + 621
        var leapJ = -14
        var jp = jalaliBreaks[0]
        var jump = 0
        for (i in 1 until jalaliBreaks.size) {
            val jm = jalaliBreaks[i]
            jump = jm - jp
            if (jy < jm) break
            leapJ += Math.floorDiv(jump, 33) * 8 + Math.floorDiv(Math.floorMod(jump, 33), 4)
            jp = jm
        }
        val n = jy - jp
        leapJ += Math.floorDiv(n, 33) * 8 + Math.floorDiv(Math.floorMod(n, 33) + 3, 4)
        if (Math.floorMod(jump, 33) == 4 && jump - n == 4) leapJ++
        val leapG = Math.floorDiv(gy, 4) -
            Math.floorDiv((Math.floorDiv(gy, 100) + 1) * 3, 4) - 150
        val march = 20 + leapJ - leapG
        return LocalDate.of(gy, 3, march)
    }

    private fun String.toPersianDigits(): String {
        val digits = charArrayOf('۰','۱','۲','۳','۴','۵','۶','۷','۸','۹')
        return map { char -> if (char in '0'..'9') digits[char - '0'] else char }.joinToString("")
    }
}
