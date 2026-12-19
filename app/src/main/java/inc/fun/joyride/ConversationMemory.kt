package inc.`fun`.joyride

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Small, bounded, on-device conversation history. No network access. */
class ConversationMemory(context: Context) {
    private val prefs = context.getSharedPreferences("assistant_memory", Context.MODE_PRIVATE)
    private val key = "recent_turns"

    @Synchronized
    fun add(role: String, text: String) {
        if (text.isBlank()) return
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

    private fun read(): JSONArray = runCatching {
        JSONArray(prefs.getString(key, "[]") ?: "[]")
    }.getOrDefault(JSONArray())
}
