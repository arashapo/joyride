package inc.`fun`.joyride

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Prevents private direct-communication content from entering conversational context.
 * Contact names, phone numbers and message bodies are not needed for ordinary follow-up intent.
 */
object ConversationPrivacyPolicy {
    fun shouldStore(role: String, text: String): Boolean {
        if (text.isBlank()) return false
        val normalized = PersianIntentEngine.canonicalize(text)
        val normalizedForPrivacy = PersianTextNormalizer.normalize(text)
        val sensitiveMarkers = listOf(
            "رمز عبور", "گذرواژه", "پسورد", "password", "پین کد", "کد تایید",
            "کد تأیید", "رمز یکبار مصرف", "رمز یک بار مصرف", "کد ملی",
            "شماره کارت", "cvv", "cvv2", "شماره شبا", "شماره حساب",
            "اطلاعات بانکی", "توکن ورود", "کلید خصوصی", "private key"
        )
        if (sensitiveMarkers.any { normalized.contains(PersianIntentEngine.canonicalize(it)) }) return false
        val containsPrivateAddress = Regex(
            """[A-Z0-9._%+-]+@[A-Z0-9.-]+\.[A-Z]{2,}""",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(text)
        val containsPhoneNumber = Regex(
            """(?<![\w])\+?\d[\d\s()\-]{5,}\d(?![\w])"""
        ).containsMatchIn(normalizedForPrivacy)
        if (role == "user" && (containsPrivateAddress || containsPhoneNumber)) return false
        if (role == "user" && (
                PersianCommandUnderstanding.isExplicitPhoneCommand(normalized) ||
                    PersianCommandUnderstanding.isExplicitMessageCommand(normalized) ||
                    PersianCommandUnderstanding.isExplicitEmailCommand(normalized) ||
                    PersianIntentEngine.extractContactLookupName(normalized) != null
                )
        ) return false
        if (role == "assistant" && (
                listOf(
                    "درخواست تماس با",
                    "این پیامک ارسال شود",
                    "درخواست ارسال پیامک ثبت شد",
                    "شماره ثبت شده برای",
                    "شماره ثبت‌شده برای",
                    "چند شماره ثبت شده است"
                ).any { normalized.contains(it) } ||
                    Regex("""(?<![\w])\+?\d[\d\s()\-]{5,}\d(?![\w])""").containsMatchIn(
                        PersianTextNormalizer.normalize(text)
                    ) ||
                    Regex("""[A-Z0-9._%+-]+@[A-Z0-9.-]+\.[A-Z]{2,}""", RegexOption.IGNORE_CASE)
                        .containsMatchIn(text)
                )
        ) return false
        return true
    }
}

/** Small, bounded, on-device conversation history. No network access. */
class ConversationMemory(context: Context) {
    private val prefs = context.getSharedPreferences("assistant_memory", Context.MODE_PRIVATE)
    private val key = "recent_turns"
    private val preferencesKey = "user_approved_preferences"
    private val preferenceConsentKey = "preference_memory_enabled"

    fun isPreferenceMemoryEnabled(): Boolean =
        prefs.getBoolean(preferenceConsentKey, false)

    fun setPreferenceMemoryEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(preferenceConsentKey, enabled).apply()
    }

    @Synchronized
    fun savePreference(value: String): Boolean {
        if (!isPreferenceMemoryEnabled() || value.isBlank()) return false
        val items = readPreferences()
        val normalized = PersianTextNormalizer.normalize(value).take(240)
        if ((0 until items.length()).any { items.optString(it) == normalized }) return true
        items.put(normalized)
        while (items.length() > 30) items.remove(0)
        prefs.edit().putString(preferencesKey, items.toString()).apply()
        return true
    }

    @Synchronized
    fun savedPreferences(): List<String> {
        val items = readPreferences()
        return (0 until items.length()).mapNotNull { items.optString(it).takeIf { value -> value.isNotBlank() } }
    }

    @Synchronized
    fun clearSavedPreferences() {
        prefs.edit().remove(preferencesKey).apply()
    }

    @Synchronized
    fun add(role: String, text: String) {
        if (!ConversationPrivacyPolicy.shouldStore(role, text)) return
        val turns = read()
        turns.put(JSONObject().put("role", role).put("text", text.take(1200))
            .put("time", System.currentTimeMillis()))
        while (turns.length() > 16) turns.remove(0)
        prefs.edit().putString(key, turns.toString()).apply()
    }

    @Synchronized
    fun recent(): List<Pair<String, String>> {
        val turns = read()
        return (0 until turns.length()).mapNotNull { index ->
            val item = turns.optJSONObject(index) ?: return@mapNotNull null
            val role = item.optString("role")
            val text = item.optString("text")
            if (role.isBlank() || text.isBlank()) null else role to text
        }
    }

    @Synchronized
    fun lastUserMessage(): String? = recent().lastOrNull { it.first == "user" }?.second

    @Synchronized
    fun lastAssistantMessage(): String? = recent().lastOrNull { it.first == "assistant" }?.second

    @Synchronized
    fun clear() {
        prefs.edit().remove(key).apply()
    }

    private fun readPreferences(): JSONArray = runCatching {
        JSONArray(prefs.getString(preferencesKey, "[]") ?: "[]")
    }.getOrDefault(JSONArray())

    private fun read(): JSONArray = runCatching {
        JSONArray(prefs.getString(key, "[]") ?: "[]")
    }.getOrDefault(JSONArray())
}
