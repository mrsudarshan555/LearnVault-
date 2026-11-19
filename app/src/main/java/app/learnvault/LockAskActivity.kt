package app.learnvault

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The screen that shows over the lock screen while a phone lock is on (like an alarm does): no unlock needed.
 * The learner types or says who to call, the AI finds the contact and the call starts. It can do nothing else.
 * Closes by itself when the lock ends.
 */
class LockAskActivity : Activity() {
    companion object {
        @Volatile var showing = false
    }

    private val h = Handler(Looper.getMainLooper())
    private lateinit var input: EditText
    private lateinit var status: TextView
    private lateinit var list: LinearLayout
    private lateinit var askBtn: TextView
    private lateinit var micBtn: TextView
    private var recognizer: SpeechRecognizer? = null
    private var busy = false

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    // header / main views that are hidden while the dial pad or the contact list is open
    private val hdr = ArrayList<View>()
    private lateinit var callRow: LinearLayout
    private var mode = 0                      // 0 = ask the AI, 1 = dial pad, 2 = contacts
    private val typed = StringBuilder()
    private var numView: TextView? = null
    private var pendingNum: String? = null
    private var pendingName: String = ""

    private fun pill(label: String, bg: Int, fg: Int, stroke: Int, onClick: () -> Unit) = TextView(this).apply {
        text = label; textSize = 17f; setTextColor(fg); typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
        background = GradientDrawable().apply { cornerRadius = dp(28).toFloat(); setColor(bg); if (stroke != 0) setStroke(dp(1), stroke) }
        layoutParams = LinearLayout.LayoutParams(0, dp(56), 1f).apply { setMargins(dp(4), dp(10), dp(4), 0) }
        setOnClickListener { onClick() }
    }

    private fun tv(t: String, size: Float, color: String, bold: Boolean = false, top: Int = 0) = TextView(this).apply {
        text = t; textSize = size; setTextColor(Color.parseColor(color)); gravity = Gravity.CENTER
        if (bold) typeface = Typeface.DEFAULT_BOLD
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(top) }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        else @Suppress("DEPRECATION") window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val until = try { JSONObject(StudyLock.status(this).toString()).optLong("active_until", 0L) } catch (e: Throwable) { 0L }
        val sub = if (until > System.currentTimeMillis()) "Locked until " + SimpleDateFormat("d MMM, HH:mm", Locale.US).format(Date(until)) else "The phone lock is on"

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(Color.parseColor("#0F1418")); setPadding(dp(22), dp(48), dp(22), dp(24))
        }
        fun addHdr(v: View) { hdr.add(v); root.addView(v) }
        addHdr(tv("\uD83D\uDD12", 44f, "#FFFFFF"))
        addHdr(tv("Phone is locked", 28f, "#FFFFFF", true, 6))
        addHdr(tv(sub, 15f, "#9AA5B1", false, 4))
        addHdr(tv("Need to call someone urgently? Dial a number, pick a contact, or tell the AI who to call. It can only place phone calls, nothing else.", 15f, "#D5DBE1", false, 22))

        input = EditText(this).apply {
            hint = "Example: call Mummy"; setHintTextColor(Color.parseColor("#6B7782")); setTextColor(Color.WHITE); textSize = 18f
            inputType = InputType.TYPE_CLASS_TEXT; imeOptions = EditorInfo.IME_ACTION_SEND; maxLines = 2
            background = GradientDrawable().apply { cornerRadius = dp(16).toFloat(); setColor(Color.parseColor("#1B232B")); setStroke(dp(1), Color.parseColor("#2C3742")) }
            setPadding(dp(16), dp(14), dp(16), dp(14))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(16) }
            setOnEditorActionListener { _, id, _ -> if (id == EditorInfo.IME_ACTION_SEND) { ask(); true } else false }
        }
        root.addView(input)
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) { if (mode == 2) showContacts() }
        })

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        callRow = row
        micBtn = pill("\uD83C\uDF99 Speak", Color.parseColor("#1B232B"), Color.WHITE, Color.parseColor("#2C3742")) { listen() }
        askBtn = pill("Call", Color.parseColor("#2E9E5B"), Color.WHITE, 0) { ask() }
        row.addView(micBtn); row.addView(askBtn)
        root.addView(row)

        val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row2.addView(pill("\u2328 Dial pad", Color.parseColor("#1B232B"), Color.WHITE, Color.parseColor("#2C3742")) { if (mode == 1) showMain() else showPad() })
        row2.addView(pill("\uD83D\uDC64 Contacts", Color.parseColor("#1B232B"), Color.WHITE, Color.parseColor("#2C3742")) { if (mode == 2) showMain() else showContacts() })
        root.addView(row2)

        status = tv("", 15f, "#F2C94C", false, 16)
        root.addView(status)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(ScrollView(this).apply { addView(list) }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        if (!LockCall.hasPerms(this)) status.text = "Calls and contacts are not allowed yet. Tap Dial or Contacts and allow them when asked."
        root.addView(tv("Emergency call: press Home, then use Emergency on the lock screen.", 12.5f, "#7C8896", false, 10))
        root.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(pill("Back to lock screen", Color.TRANSPARENT, Color.parseColor("#C5CDD6"), Color.parseColor("#2C3742")) { finish() })
        })
        setContentView(root)
        tickEnd()
    }

    /** Closes by itself when the lock is over. */
    private fun tickEnd() {
        h.postDelayed({
            if (!StudyLock.activeNow(this)) finish() else tickEnd()
        }, 1500)
    }

    override fun onResume() { super.onResume(); showing = true }
    override fun onPause() { showing = false; super.onPause() }
    override fun onDestroy() {
        showing = false
        h.removeCallbacksAndMessages(null)
        try { recognizer?.destroy() } catch (e: Throwable) { }
        super.onDestroy()
    }

    private fun say(t: String) { status.text = t }

    private fun ask() {
        if (busy) return
        val t = input.text.toString().trim()
        if (t.isEmpty()) { say("Type or say who to call."); return }
        busy = true; list.removeAllViews(); say("Thinking...")
        Thread {
            val plan = try { LockCall.interpret(this, t) } catch (e: Throwable) { LockCall.Plan.Say("Something went wrong. Type the phone number instead.") }
            runOnUiThread { busy = false; show(plan) }
        }.start()
    }

    private fun show(p: LockCall.Plan) {
        when (p) {
            is LockCall.Plan.Say -> say(p.text)
            is LockCall.Plan.Call -> place(p.hit)
            is LockCall.Plan.Choose -> {
                say("Which one?")
                for (hit in p.hits) list.addView(TextView(this).apply {
                    text = hit.name + "\n" + hit.number; textSize = 17f; setTextColor(Color.WHITE)
                    background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setColor(Color.parseColor("#1B232B")) }
                    setPadding(dp(16), dp(12), dp(16), dp(12))
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) }
                    setOnClickListener { place(hit) }
                })
            }
        }
    }

    private fun hasCall() = ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
    private fun hasContacts() = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    private fun setHeader(show: Boolean) { for (v in hdr) v.visibility = if (show) View.VISIBLE else View.GONE }

    private fun showMain() {
        mode = 0; list.removeAllViews(); say("")
        setHeader(true); input.visibility = View.VISIBLE; callRow.visibility = View.VISIBLE
    }

    private fun key(label: String, bg: Int, fg: Int, onClick: () -> Unit) = pill(label, bg, fg, 0, onClick).apply {
        textSize = 24f
        layoutParams = LinearLayout.LayoutParams(0, dp(58), 1f).apply { setMargins(dp(4), dp(8), dp(4), 0) }
    }

    /** Dial pad: type a number, press Dial (the green button at the bottom). */
    private fun showPad() {
        mode = 1; list.removeAllViews(); say("")
        setHeader(false); input.visibility = View.GONE; callRow.visibility = View.GONE
        val nv = TextView(this).apply {
            text = typed.toString(); textSize = 32f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, dp(6)); minHeight = dp(56)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        numView = nv; list.addView(nv)
        val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "*", "0", "#")
        val dark = Color.parseColor("#1B232B")
        for (r in 0 until 4) {
            val rowL = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (c in 0 until 3) { val k = keys[r * 3 + c]; rowL.addView(key(k, dark, Color.WHITE) { typed.append(k); nv.text = typed.toString() }) }
            list.addView(rowL)
        }
        val bottom = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val del = key("\u232B", dark, Color.WHITE) { if (typed.isNotEmpty()) typed.setLength(typed.length - 1); nv.text = typed.toString() }
        del.setOnLongClickListener { typed.setLength(0); nv.text = ""; true }
        bottom.addView(del)
        bottom.addView(key("\uD83D\uDCDE Dial", Color.parseColor("#2E9E5B"), Color.WHITE) { dialTyped() }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(58), 2f).apply { setMargins(dp(4), dp(8), dp(4), 0) }
        })
        list.addView(bottom)
    }

    private fun dialTyped() {
        val n = typed.toString()
        if (n.isEmpty()) { say("Type a number first."); return }
        placeNumber(n, n)
    }

    /** Contact list A to Z. The box above works as a search while this is open. */
    private fun showContacts() {
        mode = 2
        setHeader(false); callRow.visibility = View.GONE; input.visibility = View.VISIBLE
        input.hint = "Search name or number"
        if (!hasContacts()) {
            list.removeAllViews()
            say("Allow contacts to see your list.")
            pendingNum = null
            try { androidx.core.app.ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CALL_PHONE, Manifest.permission.READ_CONTACTS), 78) } catch (e: Throwable) { }
            return
        }
        val f = input.text.toString().trim()
        say(""); list.removeAllViews()
        val hits = try { LockCall.allContacts(this, f) } catch (e: Throwable) { emptyList() }
        if (hits.isEmpty()) { say(if (f.isEmpty()) "No contacts with a phone number." else "No contact matches."); return }
        for (hit in hits) list.addView(TextView(this).apply {
            text = hit.name + "\n" + hit.number; textSize = 17f; setTextColor(Color.WHITE)
            background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setColor(Color.parseColor("#1B232B")) }
            setPadding(dp(16), dp(12), dp(16), dp(12))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) }
            setOnClickListener { place(hit) }
        })
    }

    private fun placeNumber(name: String, number: String) {
        if (!hasCall()) {
            pendingNum = number; pendingName = name
            say("Allow phone calls when asked, then the call goes through.")
            try { androidx.core.app.ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CALL_PHONE, Manifest.permission.READ_CONTACTS), 78) } catch (e: Throwable) { }
            return
        }
        say("Calling " + name + "...")
        val err = LockCall.dial(this, number)
        if (err != null) say(err) else h.postDelayed({ finish() }, 1500)
    }

    private fun place(hit: LockCall.Hit) {
        list.removeAllViews()
        placeNumber(hit.name, hit.number)
    }

    // ---------- speaking ----------
    private fun listen() {
        if (busy) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            try { requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 77) } catch (e: Throwable) { say("Microphone is not allowed. Type instead.") }
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) { say("This phone has no speech service. Type instead."); return }
        try {
            recognizer?.destroy()
            val r = SpeechRecognizer.createSpeechRecognizer(this)
            recognizer = r
            r.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(p: Bundle?) { say("Listening...") }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(v: Float) {}
                override fun onBufferReceived(b: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onError(e: Int) { say(if (e == SpeechRecognizer.ERROR_NO_MATCH || e == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) "I did not hear anything. Try again or type." else "Speaking did not work. Type instead.") }
                override fun onResults(b: Bundle?) {
                    val t = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (t.isNullOrBlank()) say("I did not hear anything. Try again or type.") else { input.setText(t); ask() }
                }
                override fun onPartialResults(b: Bundle?) {
                    val t = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (!t.isNullOrBlank()) input.setText(t)
                }
                override fun onEvent(t: Int, b: Bundle?) {}
            })
            val lang = if (Store(this).speechLang == "hi") "hi-IN" else "en-IN"
            r.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true))
        } catch (e: Throwable) { say("Speaking did not work. Type instead.") }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 78) {
            val n = pendingNum; pendingNum = null
            if (hasCall() && n != null) placeNumber(pendingName, n)
            else if (mode == 2) showContacts()
            else if (!hasCall()) say("Phone calls are not allowed. Allow them in the phone Settings > Apps > LearnVault > Permissions.")
            return
        }
        if (requestCode == 77 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) listen()
        else if (requestCode == 77) say("Microphone is not allowed. Type instead.")
    }
}
