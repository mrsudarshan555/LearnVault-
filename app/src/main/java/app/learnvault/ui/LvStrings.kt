package app.learnvault.ui

import app.learnvault.data.ItemsRepo
import app.learnvault.data.Repo

/**
 * The few strings the old page translated on Home (tracking sheet TK/TKT and widget card WT).
 * Everything else in Step 3 is literal English in index.html and stays exactly that.
 */
object LvStrings {
    private val TKT_HI = mapOf(
        "What should we track?" to "क्या गिनना है?",
        "Choose what LearnVault counts while it listens. You can change this later." to "चुनिए कि LearnVault सुनते समय क्या गिने। इसे बाद में बदल सकते हैं।",
        "All videos & all reels/shorts" to "सारे वीडियो और सारी रील्स/शॉर्ट्स",
        "Only videos" to "सिर्फ़ वीडियो",
        "Only reels & shorts" to "सिर्फ़ रील्स और शॉर्ट्स",
        "Pick at least one" to "कम से कम एक चुनिए",
        "Start" to "शुरू करें",
        "Reel counter" to "रील काउंटर",
        "On" to "चालू",
        "Turn on" to "चालू करें"
    )
    private val TKT_HG = mapOf(
        "What should we track?" to "Kya ginna hai?",
        "Choose what LearnVault counts while it listens. You can change this later." to "Chuniye ki LearnVault sunte waqt kya gine. Ise baad me badal sakte hain.",
        "All videos & all reels/shorts" to "Saare videos aur saari reels/shorts",
        "Only videos" to "Sirf videos",
        "Only reels & shorts" to "Sirf reels aur shorts",
        "Pick at least one" to "Kam se kam ek chuniye",
        "Start" to "Shuru karein",
        "Reel counter" to "Reel counter",
        "On" to "On",
        "Turn on" to "Turn on"
    )

    fun t(s: String): String {
        val lang = try { Repo.state.value.lang } catch (e: Throwable) { "Auto" }
        return when (lang) {
            "Hindi" -> TKT_HI[s] ?: s
            "Hinglish" -> TKT_HG[s] ?: s
            else -> s
        }
    }

    class Wt(
        val title: String, val sub: String, val add: String, val how: String,
        val close: String, val head: String, val steps: List<String>, val pin: String
    )

    private val WT_EN = Wt(
        "Add the LearnVault widget",
        "Start or stop tracking and see today’s count right from your home screen.",
        "Add to home screen", "How?", "Close", "Add the widget",
        listOf(
            "Press and hold an empty spot on your home screen.",
            "Tap <b>Widgets</b>.",
            "Find <b>LearnVault</b>.",
            "Drag the widget onto your home screen."
        ),
        "Your phone will ask you to confirm."
    )
    private val WT_HI = Wt(
        "LearnVault विजेट जोड़ें",
        "होम स्क्रीन से ही ट्रैकिंग शुरू या बंद करें और आज की गिनती देखें।",
        "होम स्क्रीन पर जोड़ें", "कैसे?", "बंद करें", "विजेट जोड़ें",
        listOf(
            "होम स्क्रीन पर किसी ख़ाली जगह को दबाकर रखें।",
            "<b>विजेट</b> पर टैप करें।",
            "<b>LearnVault</b> ढूँढें।",
            "विजेट को होम स्क्रीन पर खींचकर छोड़ दें।"
        ),
        "आपका फ़ोन पूछेगा, उसे मंज़ूर करें।"
    )
    private val WT_HG = Wt(
        "LearnVault widget jodiye",
        "Home screen se hi tracking start ya stop kijiye aur aaj ki ginti dekhiye.",
        "Home screen par jodiye", "Kaise?", "Band karo", "Widget jodiye",
        listOf(
            "Home screen ki khali jagah ko dabakar rakhiye.",
            "<b>Widgets</b> par tap kijiye.",
            "<b>LearnVault</b> dhoondhiye.",
            "Widget ko home screen par kheench kar chhod dijiye."
        ),
        "Aapka phone confirm karne ko poochhega."
    )

    fun widget(): Wt {
        val lang = try { Repo.state.value.lang } catch (e: Throwable) { "Auto" }
        // the old WT used lc(), so Auto follows the system: English here unless the chosen app language is Hindi/Hinglish
        return when (lang) {
            "Hindi" -> WT_HI
            "Hinglish" -> WT_HG
            else -> WT_EN
        }
    }

    fun appCtx(): android.content.Context? = ItemsRepo.context()
}
