package inc.`fun`.joyride

import android.icu.util.PersianCalendar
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

    fun currentDateTimeReport(nowMillis: Long = System.currentTimeMillis()): String {
        val zone = TimeZone.getDefault()
        val persian = PersianCalendar(zone, Locale("fa", "IR")).apply {
            timeInMillis = nowMillis
        }
        val weekday = weekdays[(persian.get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)]
        val day = persian.get(Calendar.DAY_OF_MONTH)
        val month = persianMonths[persian.get(Calendar.MONTH).coerceIn(0, 11)]
        val year = persian.get(Calendar.YEAR)
        val hour = persian.get(Calendar.HOUR_OF_DAY)
        val minute = persian.get(Calendar.MINUTE)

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
            "امروز $weekday، $day $month $year هجری شمسی است. " +
                "تاریخ میلادی: $gregorian. ساعت دستگاه: $time. " +
                "منطقه زمانی دستگاه: $zoneName ($offset)."
            ).toPersianDigits()
    }

    private fun String.toPersianDigits(): String {
        val digits = charArrayOf('۰','۱','۲','۳','۴','۵','۶','۷','۸','۹')
        return map { char -> if (char in '0'..'9') digits[char - '0'] else char }.joinToString("")
    }
}
