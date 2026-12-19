package inc.`fun`.joyride

import java.util.Locale

/** Normalizes Persian/Arabic speech transcripts before intent matching. */
object PersianTextNormalizer {
    fun normalize(input: String): String {
        return input.lowercase(Locale.ROOT)
            .replace('ي', 'ی').replace('ى', 'ی').replace('ك', 'ک')
            .replace('ۀ', 'ه').replace('ة', 'ه')
            .replace(Regex("[أإآٱ]"), "ا")
            .replace('ؤ', 'و').replace('ئ', 'ی')
            .replace(Regex("[\\u064B-\\u065F\\u0670ـ]"), "")
            .replace(Regex("[۰-۹]")) { (it.value[0] - '۰').toString() }
            .replace(Regex("[٠-٩]")) { (it.value[0] - '٠').toString() }
            .replace(Regex("[\\u200c\\u200f\\u202a-\\u202e]"), " ")
            .replace(Regex("[،؛؟!,.]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
