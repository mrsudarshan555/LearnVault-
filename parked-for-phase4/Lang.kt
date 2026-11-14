package com.learnvault.app

import android.content.Context

/** Language the notes, PDF, article or summary are WRITTEN in. (Not the speech-recognition language; that is Prefs.lang.) */
object Langs {
    /** code, name shown to the user, name given to the AI. "auto" = same language as the video. */
    data class L(val code: String, val label: String, val ai: String)
    val all = listOf(
        L("auto", "Same as video", ""),
        L("en", "English", "English"),
        L("hi", "हिन्दी", "Hindi (Devanagari script)"),
        L("hinglish", "Hinglish", "Hinglish (Hindi written in the English/Roman alphabet, casual like WhatsApp)"),
        L("bn", "বাংলা", "Bengali"), L("mr", "मराठी", "Marathi"), L("gu", "ગુજરાતી", "Gujarati"),
        L("ta", "தமிழ்", "Tamil"), L("te", "తెలుగు", "Telugu"), L("kn", "ಕನ್ನಡ", "Kannada"),
        L("ml", "മലയാളം", "Malayalam"), L("pa", "ਪੰਜਾਬੀ", "Punjabi (Gurmukhi)"), L("ur", "اردو", "Urdu"),
        L("es", "Español", "Spanish"), L("fr", "Français", "French"), L("ar", "العربية", "Arabic")
    )
    fun get(code: String) = all.firstOrNull { it.code == code } ?: all[0]
    fun current(c: Context) = get(Prefs.str(c, "outlang", "auto"))
    fun set(c: Context, code: String) = Prefs.setStr(c, "outlang", code)
}

/** Fixed words used inside exported files (headings, labels). English, Hindi and Hinglish are translated; other languages fall back to English. */
object Words {
    private val en = mapOf(
        "score" to "Learning score", "noscore" to "No learning score yet", "goal" to "Goal", "notes" to "My notes", "pending" to "Summary is still being written.",
        "video" to "video", "videos" to "videos", "useful" to "Useful", "okay" to "Okay", "useless" to "Useless", "unsorted" to "Unsorted", "waiting" to "Waiting for AI",
        "page" to "Page", "of" to "of", "reels" to "Reels & Shorts", "long" to "Videos", "topic" to "Video")
    private val hi = mapOf(
        "score" to "सीखने का स्कोर", "noscore" to "अभी कोई स्कोर नहीं", "goal" to "लक्ष्य", "notes" to "मेरे नोट्स", "pending" to "सारांश अभी लिखा जा रहा है।",
        "video" to "वीडियो", "videos" to "वीडियो", "useful" to "काम का", "okay" to "ठीक-ठाक", "useless" to "बेकार", "unsorted" to "बिना छँटा", "waiting" to "AI का इंतज़ार",
        "page" to "पेज", "of" to "/", "reels" to "रील्स और शॉर्ट्स", "long" to "वीडियो", "topic" to "वीडियो")
    private val hg = mapOf(
        "score" to "Learning score", "noscore" to "Abhi koi score nahi", "goal" to "Goal", "notes" to "Mere notes", "pending" to "Summary abhi likhi ja rahi hai.",
        "video" to "video", "videos" to "videos", "useful" to "Kaam ka", "okay" to "Theek-thaak", "useless" to "Bekaar", "unsorted" to "Unsorted", "waiting" to "AI ka wait",
        "page" to "Page", "of" to "of", "reels" to "Reels & Shorts", "long" to "Videos", "topic" to "Video")
    fun t(c: Context, k: String): String = t(Langs.current(c).code, k)
    fun t(code: String, k: String): String = (when (code) { "hi" -> hi; "hinglish" -> hg; else -> en })[k] ?: en[k] ?: k
    fun tag(code: String, tag: String, done: Boolean) = t(code, if (!done) "waiting" else when (tag) { "useful", "okay", "useless" -> tag; else -> "unsorted" })
    fun count(code: String, n: Int) = "$n " + t(code, if (n == 1) "video" else "videos")
}
