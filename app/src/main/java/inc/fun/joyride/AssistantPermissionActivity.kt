package inc.`fun`.joyride

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class AssistantPermissionActivity : Activity() {
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(28, 36, 28, 28)
            setBackgroundColor(0xFF101827.toInt())
        }
        val title = TextView(this).apply {
            text = "دسترسی‌های دستیار"
            textSize = 25f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
        }
        status = TextView(this).apply {
            textSize = 14f
            setTextColor(0xFFB8C4D8.toInt())
            setPadding(0, 18, 0, 18)
        }
        root.addView(title)
        root.addView(status)
        addAction(root, "فعال‌سازی میکروفون", ::requestMicrophone)
        addAction(root, "فعال‌سازی دسترسی دستیار به رابط برنامه‌ها", ::requestAccessibility)
        addAction(root, "اجازه نمایش حباب روی برنامه‌ها", {
            if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
                openSettings(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            } else refreshStatus()
        })
        addAction(root, "اجازه تغییر روشنایی صفحه", {
            if (Build.VERSION.SDK_INT >= 23 && !Settings.System.canWrite(this)) {
                openSettings(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName")))
            } else refreshStatus()
        })
        addAction(root, "فعال‌سازی اعلان‌های دستیار", ::requestNotifications)
        addAction(root, "تنظیم محدودیت باتری برای دستیار", {
            if (Build.VERSION.SDK_INT >= 23) openSettings(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            else refreshStatus()
        })
        addAction(root, "مدیریت شروع خودکار و اجرای پس‌زمینه", {
            openSettings(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
            )
        })
        addAction(root, "بازگشت", { finish() })
        setContentView(root)
        refreshStatus()
    }

    private fun addAction(root: LinearLayout, label: String, action: () -> Unit) {
        root.addView(Button(this).apply { text = label; setOnClickListener { action() } })
    }

    private fun isAccessibilityEnabled(): Boolean {
        val expected = ComponentName(this, AssistantAccessibilityService::class.java).flattenToString()
        val enabled = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty()
        return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
    }

    private fun requestAccessibility() {
        if (isAccessibilityEnabled()) {
            refreshStatus()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("دسترسی دسترس‌پذیری")
            .setMessage(
                "این دسترسی می‌تواند برای تعامل با رابط برنامه‌های دیگر و اجرای فرمان‌هایی که خودتان درخواست می‌کنید استفاده شود. " +
                    "به دلیل ماهیت این مجوز، سرویس از نظر فنی امکان مشاهده محتوای پنجره فعال را دارد؛ " +
                    "نسخه فعلی رویدادها یا محتوای صفحه را ذخیره یا ارسال نمی‌کند. فعال‌سازی فقط با انتخاب خودتان در تنظیمات اندروید انجام می‌شود."
            )
            .setNegativeButton("فعلاً نه", null)
            .setPositiveButton("رفتن به تنظیمات") { _, _ ->
                openSettings(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
            .show()
    }

    private fun requestMicrophone() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 501)
        } else refreshStatus()
    }

    private fun requestNotifications() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 502)
        else refreshStatus()
    }

    private fun openSettings(intent: Intent) {
        runCatching { startActivity(intent) }
            .onFailure { status.text = "این صفحه تنظیمات در نسخه اندروید شما موجود نیست." }
    }

    private fun refreshStatus() {
        val mic = if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) "فعال" else "نیازمند اجازه"
        val overlay = if (Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this)) "فعال" else "نیازمند اجازه"
        val write = if (Build.VERSION.SDK_INT < 23 || Settings.System.canWrite(this)) "فعال" else "نیازمند اجازه"
        val notifications = if (Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) "فعال" else "خاموش"
        val battery = if (Build.VERSION.SDK_INT < 23 ||
            (getSystemService(POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(packageName)
        ) "بدون محدودیت باتری" else "ممکن است محدود شود"
        val accessibility = if (isAccessibilityEnabled()) "فعال" else "نیازمند فعال‌سازی در تنظیمات"\n        status.text = "دسترس‌پذیری: $accessibility\nمیکروفون: $mic\nحباب شناور: $overlay\nتغییر روشنایی: $write\nاعلان‌ها: $notifications\nباتری: $battery\n\nمجوز دریافت رویداد راه‌اندازی در برنامه ثبت شده است. اندروید گزینه عمومی و یکسانی برای شروع خودکار در همه گوشی‌ها ندارد؛ اگر سازنده محدودیت جداگانه‌ای دارد، آن را از صفحه اطلاعات همین برنامه بررسی کنید. خاموش‌کردن اجباری برنامه می‌تواند شروع خودکار را متوقف کند."
    }

    override fun onResume() {
        super.onResume()
        if (::status.isInitialized) refreshStatus()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refreshStatus()
    }
}
