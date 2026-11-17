package app.learnvault

import java.util.Locale

/** The helper's name in the learner's language ("Saathi" = companion / friend). Used in prompts, toasts and notifications. */
object SaathiName {
    private val M = mapOf(
        "English" to "Buddy", "Hindi" to "साथी", "Hinglish" to "Saathi", "Marathi" to "सोबती", "Bengali" to "সাথী",
        "Tamil" to "துணை", "Telugu" to "నేస్తం", "Gujarati" to "સાથી", "Kannada" to "ಗೆಳೆಯ", "Malayalam" to "കൂട്ടുകാരൻ",
        "Punjabi" to "ਸਾਥੀ", "Urdu" to "ساتھی", "Odia" to "ସାଥୀ", "Assamese" to "লগৰী", "Nepali" to "साथी",
        "Spanish" to "Compañero", "French" to "Compagnon", "German" to "Begleiter", "Portuguese" to "Companheiro",
        "Italian" to "Compagno", "Dutch" to "Maatje", "Russian" to "Друг", "Ukrainian" to "Друг", "Polish" to "Towarzysz",
        "Turkish" to "Arkadaş", "Arabic" to "رفيق", "Persian" to "همراه", "Hebrew" to "חבר", "Chinese" to "伙伴",
        "Japanese" to "相棒", "Korean" to "친구", "Indonesian" to "Teman", "Malay" to "Teman", "Filipino" to "Kasama",
        "Vietnamese" to "Bạn đồng hành", "Thai" to "เพื่อน", "Greek" to "Φίλος", "Swedish" to "Kompis", "Swahili" to "Rafiki"
    )
    private val CODES = mapOf(
        "en" to "English", "hi" to "Hindi", "mr" to "Marathi", "bn" to "Bengali", "ta" to "Tamil", "te" to "Telugu",
        "gu" to "Gujarati", "kn" to "Kannada", "ml" to "Malayalam", "pa" to "Punjabi", "ur" to "Urdu", "or" to "Odia",
        "as" to "Assamese", "ne" to "Nepali", "es" to "Spanish", "fr" to "French", "de" to "German", "pt" to "Portuguese",
        "it" to "Italian", "nl" to "Dutch", "ru" to "Russian", "uk" to "Ukrainian", "pl" to "Polish", "tr" to "Turkish",
        "ar" to "Arabic", "fa" to "Persian", "he" to "Hebrew", "iw" to "Hebrew", "zh" to "Chinese", "ja" to "Japanese",
        "ko" to "Korean", "id" to "Indonesian", "in" to "Indonesian", "ms" to "Malay", "fil" to "Filipino", "tl" to "Filipino",
        "vi" to "Vietnamese", "th" to "Thai", "el" to "Greek", "sv" to "Swedish", "sw" to "Swahili"
    )

    /** [lang] = the language name from the app's list ("Auto" = the phone's language). */
    fun of(lang: String): String {
        var l = lang
        if (l.isBlank() || l == "Auto") l = CODES[Locale.getDefault().language] ?: "English"
        return M[l] ?: "Buddy"
    }
}
