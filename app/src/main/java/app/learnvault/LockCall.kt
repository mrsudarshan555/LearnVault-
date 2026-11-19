package app.learnvault

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.provider.ContactsContract
import androidx.core.content.ContextCompat

/**
 * The lock-screen helper: the learner tells the AI "call Mummy" and the AI places the call, without unlocking the phone.
 * It can do exactly one thing: place a phone call. It cannot open an app, unlock or change the lock.
 * Names are matched in the learner's own contacts, on the phone. Only the sentence typed or spoken goes to Gemini, never the contacts.
 */
object LockCall {
    class Hit(val name: String, val number: String)

    sealed class Plan {
        /** One person (or a typed number) to call. */
        class Call(val hit: Hit) : Plan()
        /** More than one contact matched: the learner picks. */
        class Choose(val hits: List<Hit>) : Plan()
        /** Nothing to call: show this text. */
        class Say(val text: String) : Plan()
    }

    fun hasPerms(ctx: Context): Boolean =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    private fun isWordCh(c: Char): Boolean {
        if (Character.isLetterOrDigit(c)) return true
        val t = Character.getType(c)
        return t == Character.NON_SPACING_MARK.toInt() || t == Character.COMBINING_SPACING_MARK.toInt()   // Hindi vowel signs
    }

    private fun norm(s: String): String {
        val sb = StringBuilder()
        for (ch in s.lowercase()) if (isWordCh(ch)) sb.append(ch)
        return sb.toString()
    }

    private val CALL_WORDS = setOf("call", "phone", "dial", "ring", "please", "pls", "kar", "karo", "kr", "krdo", "kardo", "lagao", "laga", "lagado", "lagana",
        "do", "de", "dena", "ko", "mujhe", "mereko", "ek", "urgent", "jaldi", "zaroori", "jaruri", "now", "me", "to", "a", "the", "on", "pe",
        "फोन", "फ़ोन", "कॉल", "करो", "कर", "लगाओ", "लगा", "दो", "दे", "को", "मुझे", "मेरे", "एक", "ज़रूरी", "जरूरी", "जल्दी", "प्लीज", "से", "बात")

    private fun looksLikeCall(words: List<String>): Boolean =
        words.any { it in setOf("call", "phone", "dial", "ring", "फोन", "फ़ोन", "कॉल", "बात", "लगाओ", "lagao", "laga") }

    /** Finds contacts whose name matches [q] (best matches first). Needs READ_CONTACTS. */
    fun findContacts(ctx: Context, q: String): List<Hit> {
        val want = norm(q)
        if (want.length < 2) return emptyList()
        val scored = ArrayList<Pair<Int, Hit>>()
        val seen = HashSet<String>()
        try {
            ctx.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
                null, null, null
            )?.use { c ->
                var n = 0
                while (c.moveToNext() && n < 6000) {
                    n++
                    val name = c.getString(0) ?: continue
                    val num = c.getString(1) ?: continue
                    val nn = norm(name)
                    val score = when {
                        nn == want -> 4
                        nn.startsWith(want) -> 3
                        want.length >= 3 && nn.contains(want) -> 2
                        nn.length >= 3 && want.contains(nn) -> 1
                        else -> 0
                    }
                    if (score == 0) continue
                    val digits = num.filter { it.isDigit() }
                    if (digits.isEmpty() || !seen.add(digits.takeLast(10))) continue
                    scored.add(Pair(score, Hit(name, num)))
                }
            }
        } catch (e: Throwable) { RLog.add("lock helper: contacts could not be read") }
        return scored.sortedByDescending { it.first }.take(5).map { it.second }
    }

    /** All contacts with a phone number, A to Z (for picking one by hand). [filter] narrows by name or digits. */
    fun allContacts(ctx: Context, filter: String = ""): List<Hit> {
        val out = ArrayList<Hit>()
        val seen = HashSet<String>()
        val f = norm(filter)
        val fd = filter.filter { it.isDigit() }
        try {
            ctx.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
                null, null, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " COLLATE NOCASE ASC"
            )?.use { c ->
                var n = 0
                while (c.moveToNext() && n < 6000 && out.size < 400) {
                    n++
                    val name = c.getString(0) ?: continue
                    val num = c.getString(1) ?: continue
                    val digits = num.filter { it.isDigit() }
                    if (digits.isEmpty() || !seen.add(digits.takeLast(10))) continue
                    if (f.isNotEmpty() && !norm(name).contains(f) && !(fd.length >= 2 && digits.contains(fd))) continue
                    out.add(Hit(name, num))
                }
            }
        } catch (e: Throwable) { RLog.add("lock helper: contacts could not be read") }
        return out
    }

    /** Several name spellings in a row (e.g. "mummy" and "मम्मी"): the best contacts of all of them. */
    private fun plan(ctx: Context, names: List<String>): Plan {
        val all = ArrayList<Hit>()
        val seen = HashSet<String>()
        for (nm in names) for (h in findContacts(ctx, nm)) if (seen.add(h.number.filter { it.isDigit() }.takeLast(10))) all.add(h)
        return when {
            all.isEmpty() -> Plan.Say("No contact found for \"" + names.firstOrNull().orEmpty() + "\". Type the phone number instead.")
            all.size == 1 -> Plan.Call(all[0])
            else -> Plan.Choose(all.take(5))
        }
    }

    private fun netOk(ctx: Context): Boolean = try {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val c = cm.getNetworkCapabilities(cm.activeNetwork)
        c != null && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    } catch (e: Throwable) { false }

    /**
     * Works out what the learner wants. Runs on a background thread, call it from one. A typed number is dialled as it is.
     * With the Gemini key and internet, Gemini understands "mummy ko call lagao"; without them, the call words are stripped and the rest is the name.
     */
    fun interpret(ctx: Context, text: String): Plan {
        val app = ctx.applicationContext
        val t = text.trim()
        if (t.isEmpty()) return Plan.Say("Tell me who to call, for example: call Mummy.")
        // a phone number in the sentence
        Regex("""\+?[0-9][0-9 \-]{2,}[0-9]""").find(t)?.let { m ->
            val num = m.value.filter { it.isDigit() || it == '+' }
            if (num.filter { it.isDigit() }.length >= 3) return Plan.Call(Hit(num, num))
        }
        val key = Store(app).key
        if (key.isNotBlank() && netOk(app)) {
            val r = try { Ai.callIntent(key, t) } catch (e: Throwable) { Ai.Result(null, "error") }
            val d = r.data
            if (d != null) {
                val act = d.optString("action", "")
                if (act == "call") {
                    val num = d.optString("number", "").filter { it.isDigit() || it == '+' }
                    if (num.filter { it.isDigit() }.length >= 3) return Plan.Call(Hit(num, num))
                    val arr = d.optJSONArray("names")
                    val names = ArrayList<String>()
                    if (arr != null) for (i in 0 until arr.length()) { val s = arr.optString(i).trim(); if (s.isNotEmpty()) names.add(s) }
                    if (names.isNotEmpty()) return plan(app, names)
                } else if (act == "none") {
                    val say = d.optString("say", "").trim()
                    return Plan.Say(say.ifEmpty { "While the lock is on, I can only place phone calls." })
                }
            }
        }
        // no key / no internet / unclear answer: strip the call words, what is left is the name
        val words = t.lowercase().split(Regex("""[^\p{L}\p{M}\p{N}]+""")).filter { it.isNotEmpty() }
        val rest = words.filter { it !in CALL_WORDS }
        if (!looksLikeCall(words) && rest.size > 3) return Plan.Say("While the lock is on, I can only place phone calls. Say or type: call Mummy.")
        if (rest.isEmpty()) return Plan.Say("Tell me who to call, for example: call Mummy.")
        return plan(app, listOf(rest.joinToString(" ")))
    }

    /** Places the call at once. Gives an error text, or null when the call was started. */
    fun dial(ctx: Context, number: String): String? {
        val app = ctx.applicationContext
        if (ContextCompat.checkSelfPermission(app, Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED)
            return "Calls are not allowed yet. Open LearnVault > Settings > Phone lock and tap Allow calls and contacts."
        return try {
            app.startActivity(Intent(Intent.ACTION_CALL, Uri.fromParts("tel", number, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            RLog.add("lock helper: calling")
            null
        } catch (e: SecurityException) { "Android did not allow the call." } catch (e: Throwable) { "The call could not be placed." }
    }
}
