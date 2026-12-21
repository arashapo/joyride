package inc.`fun`.joyride

import android.Manifest
import android.app.Activity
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
    private val requestPickMusic = 510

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
        root.addView(TextView(this).apply {
            text = "برای خواندن متنِ قابل‌مشاهدهٔ برنامه‌ها و کمک به اجرای بعضی فرمان‌های گوشی، باید سرویس دسترسی Joyride را خودتان در تنظیمات اندروید روشن کنید. این مجوز فقط پس از تأیید شما فعال می‌شود."
            textSize = 14f
            setTextColor(0xFFE0E7F2.toInt())
            gravity = Gravity.CENTER
            setPadding(4, 18, 4, 10)
        })
        root.addView(status)
        addAction(root, "فعال‌سازی میکروفون", ::requestMicrophone)
        addAction(root, "فعال‌سازی شنیدن پیوسته پس از اولین لمس", ::toggleContinuousListening)
        addAction(root, "اجازه دسترسی به مخاطبین برای تماس و پیام", ::requestContacts)
        addAction(root, "اجازه برقراری تماس مستقیم", ::requestCalls)
        addAction(root, "اجازه ارسال پیامک", ::requestSms)
        addAction(root, "انتخاب یک آهنگ برای پخش خودکار", ::pickMusicFile)
        addAction(root, "اجازه دسترسی به همه آهنگ‌های ذخیره‌شده", ::requestAudioFiles)
        addAction(root, "اجازه کنترل پخش موسیقی", {
            openSettings(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        })
        addAction(root, "فعال‌سازی Accessibility برای Joyride", ::requestAccessibility)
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
        addAction(root, "بازکردن تنظیمات گوشی برای شروع خودکار", { openSettings(Intent(Settings.ACTION_SETTINGS)) })
        addAction(root, "بازگشت", { finish() })
        setContentView(root)
        refreshStatus()
    }

    private fun addAction(root: LinearLayout, label: String, action: () -> Unit) {
        root.addView(Button(this).apply { text = label; setOnClickListener { action() } })
    }

    private fun toggleContinuousListening() {
        val preferences = getSharedPreferences("assistant_bubble_settings", MODE_PRIVATE)
        val enabled = !preferences.getBoolean("continuous_listening", false)
        preferences.edit().putBoolean("continuous_listening", enabled).apply()
        refreshStatus()
        status.text = if (enabled) {
            "شنیدن پیوسته فعال شد؛ تا وقتی خاموشش نکنید، پس از هر فرمان دوباره گوش می‌دهم."
        } else {
            "شنیدن پیوسته خاموش شد؛ برای هر فرمان باید گوی را لمس کنید."
        }
        if (enabled) {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                AssistantBubbleService.requestListening(this)
            } else {
                status.text = "شنیدن پیوسته فعال شد؛ ابتدا اجازه میکروفون را بدهید تا گوش‌دادن شروع شود."
            }
        } else {
            val stopIntent = Intent(this, AssistantBubbleService::class.java)
                .setAction(AssistantBubbleService.ACTION_STOP_LISTENING)
            runCatching {
                if (Build.VERSION.SDK_INT >= 26) startForegroundService(stopIntent)
                else startService(stopIntent)
            }
        }
    }

    private fun requestMicrophone() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 501)
        } else refreshStatus()
    }

    private fun requestContacts() {
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), 503)
        } else refreshStatus()
    }

    private fun requestCalls() {
        if (checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.CALL_PHONE), 504)
        } else refreshStatus()
    }

    private fun requestSms() {
        if (checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.SEND_SMS), 505)
        } else refreshStatus()
    }

    private fun pickMusicFile() {
        val picker = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "audio/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        runCatching { startActivityForResult(picker, requestPickMusic) }
            .onFailure { status.text = "انتخاب‌گر آهنگ در این دستگاه در دسترس نیست." }
    }

    @Deprecated("Deprecated in Android API; retained for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != requestPickMusic || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        runCatching {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
            getSharedPreferences("assistant_music", MODE_PRIVATE)
                .edit().putString("selected_uri", uri.toString()).apply()
            status.text = "آهنگ انتخاب شد؛ از این پس با فرمان «آهنگ بزار» پخش می‌شود."
        }.onFailure {
            status.text = "ذخیره دسترسی این آهنگ ممکن نشد؛ دوباره آن را انتخاب کنید."
        }
    }

    private fun requestAudioFiles() {
        if (checkSelfPermission(Manifest.permission.READ_MEDIA_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.READ_MEDIA_AUDIO), 506)
        } else refreshStatus()
    }

    private fun requestNotifications() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 502)
        else refreshStatus()
    }

    private fun requestAccessibility() {
        if (isAccessibilityEnabled()) {
            status.text = "دسترسی Accessibility فعال است؛ خواندن متن صفحه در دسترس است."
            return
        }
        status.text = "در صفحهٔ بازشده، بخش «برنامه‌های نصب‌شده» یا «سرویس‌های نصب‌شده» را باز کنید، Joyride را انتخاب و کلید آن را روشن کنید؛ سپس پیام تأیید اندروید را بپذیرید و به برنامه برگردید."
        val detailsIntent = Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS").apply {
            putExtra("android.intent.extra.COMPONENT_NAME", android.content.ComponentName(
                this@AssistantPermissionActivity,
                ScreenTextAccessibilityService::class.java
            ).flattenToString())
        }
        val opened = runCatching { startActivity(detailsIntent) }.isSuccess
        if (!opened) openSettings(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    private fun isAccessibilityEnabled(): Boolean {
        val expected = android.content.ComponentName(
            this,
            ScreenTextAccessibilityService::class.java
        )
        return Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty().split(':').any { entry ->
            android.content.ComponentName.unflattenFromString(entry) == expected
        }
    }

    private fun openSettings(intent: Intent) {
        runCatching { startActivity(intent) }
            .onFailure { status.text = "این صفحه تنظیمات در نسخه اندروید شما موجود نیست." }
    }

    private fun refreshStatus() {
        val mic = if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) "فعال" else "نیازمند اجازه"
        val continuous = if (getSharedPreferences("assistant_bubble_settings", MODE_PRIVATE)
            .getBoolean("continuous_listening", false)) "فعال" else "خاموش"
        val contacts = if (checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) "فعال" else "نیازمند اجازه"
        val selectedMusic = getSharedPreferences("assistant_music", MODE_PRIVATE)
            .getString("selected_uri", null)?.let { "آهنگ انتخاب شده" } ?: "هنوز انتخاب نشده"
        val audioFiles = if (checkSelfPermission(Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED) "دسترسی کامل فعال" else "انتخاب یک فایل کافی است"
        val calls = if (checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) "فعال" else "نیازمند اجازه"
        val sms = if (checkSelfPermission(Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED) "فعال" else "نیازمند اجازه"
        val overlay = if (Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this)) "فعال" else "نیازمند اجازه"
        val write = if (Build.VERSION.SDK_INT < 23 || Settings.System.canWrite(this)) "فعال" else "نیازمند اجازه"
        val screenReader = isAccessibilityEnabled()
        val mediaControl = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
            .orEmpty().contains(packageName, ignoreCase = true)
        val screenReaderLabel = if (screenReader) "فعال" else "نیازمند فعال‌سازی"
        val mediaControlLabel = if (mediaControl) "فعال" else "نیازمند فعال‌سازی"
        val notifications = if (Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) "فعال" else "خاموش"
        val battery = if (Build.VERSION.SDK_INT < 23 ||
            (getSystemService(POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(packageName)
        ) "بدون محدودیت باتری" else "ممکن است محدود شود"
        status.text = "میکروفون: $mic\nشنیدن پیوسته: $continuous\nمخاطبین: $contacts\nآهنگ‌های گوشی: $audioFiles ($selectedMusic)\nتماس مستقیم: $calls\nارسال پیامک: $sms\nخواندن صفحه: $screenReaderLabel\nکنترل رسانه: $mediaControlLabel\nحباب شناور: $overlay\nتغییر روشنایی: $write\nاعلان‌ها: $notifications\nباتری: $battery\n\nبرای شروع خودکار، مجوز BOOT_COMPLETED در برنامه اضافه شده است؛ در گوشی‌هایی که محدودیت سازنده دارند، شروع خودکار را از تنظیمات برنامه فعال کنید."
    }

    override fun onResume() {
        super.onResume()
        if (::status.isInitialized) refreshStatus()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refreshStatus()
        if (requestCode == 501 &&
            grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED &&
            getSharedPreferences("assistant_bubble_settings", MODE_PRIVATE)
                .getBoolean("continuous_listening", false)
        ) {
            AssistantBubbleService.requestListening(this)
        }
    }
}
