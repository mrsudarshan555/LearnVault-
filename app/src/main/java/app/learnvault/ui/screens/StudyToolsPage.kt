package app.learnvault.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.learnvault.ui.components.LvCard
import app.learnvault.ui.components.LvChip
import app.learnvault.ui.components.LvInput
import app.learnvault.ui.components.LvPill
import app.learnvault.ui.components.LvScreen
import app.learnvault.ui.components.LvSectionTitle
import app.learnvault.ui.components.LvTopBar
import app.learnvault.ui.components.lvClick
import app.learnvault.ui.components.toast
import app.learnvault.ui.theme.LvFonts
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * HTML PGS.tools (index.html 3466): "One task at a time", "Education cost calculator", "90-day career compass".
 * The old page kept this in S.tools; here it is one small JSON in the native prefs.
 */
private object StudyToolsStore {
    private const val PREFS = "lv_native"
    private const val KEY = "study_tools"
    private fun sp(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun read(c: Context): JSONObject = try { JSONObject(sp(c).getString(KEY, "{}") ?: "{}") } catch (e: Exception) { JSONObject() }
    fun write(c: Context, o: JSONObject) { sp(c).edit().putString(KEY, o.toString()).apply() }
}

private val COST_KEYS = listOf(
    Triple("fee", "Course fee per year (\u20B9)", 150000.0),
    Triple("hostel", "Hostel and food per year (\u20B9)", 80000.0),
    Triple("other", "Books, travel, other per year (\u20B9)", 40000.0),
    Triple("years", "Years of study", 4.0),
    Triple("loan", "Loan amount (\u20B9)", 800000.0),
    Triple("rate", "Loan interest % per year", 10.5),
    Triple("tenure", "Years to repay after study", 7.0)
)

private fun numText(d: Double): String = if (d % 1.0 == 0.0) d.toLong().toString() else d.toString()

private fun inr(n: Double): String {
    val f = NumberFormat.getInstance(Locale("en", "IN")); f.maximumFractionDigits = 0
    return "\u20B9" + f.format(n.roundToLong())
}

/** HTML emi(): monthly instalment. */
private fun emi(p: Double, rate: Double, yrs: Double): Double {
    val r = rate / 1200.0; val n = Math.round(yrs * 12).toInt()
    if (p <= 0 || n <= 0) return 0.0
    if (r == 0.0) return p / n
    val f = (1 + r).pow(n)
    return p * r * f / (f - 1)
}

private fun mmss(s: Long): String = (s / 60).toString().padStart(2, '0') + ":" + (s % 60).toString().padStart(2, '0')

@Composable
fun StudyToolsScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val c = LvTheme.colors
    val saved = remember { StudyToolsStore.read(ctx) }

    // ---- state (loaded once) ----
    val cost = remember {
        mutableStateMapOf<String, String>().also { m ->
            val o = saved.optJSONObject("cost")
            COST_KEYS.forEach { (k, _, def) -> m[k] = numText(if (o != null && o.has(k)) o.optDouble(k, def) else def) }
        }
    }
    val weekGoal = remember { mutableStateListOf<String>().also { l -> val a = saved.optJSONObject("cc")?.optJSONArray("weeks"); for (i in 0 until 13) l.add(a?.optJSONObject(i)?.optString("g") ?: "") } }
    val weekDone = remember { mutableStateListOf<Boolean>().also { l -> val a = saved.optJSONObject("cc")?.optJSONArray("weeks"); for (i in 0 until 13) l.add(a?.optJSONObject(i)?.optBoolean("d") ?: false) } }
    val logs = remember { mutableStateListOf<Pair<String, String>>().also { l -> val a = saved.optJSONObject("cc")?.optJSONArray("log"); if (a != null) for (i in 0 until a.length()) a.optJSONObject(i)?.let { l.add(it.optString("d") to it.optString("t")) } } }
    var f1Task by remember { mutableStateOf(saved.optJSONObject("f1")?.optString("task") ?: "") }
    var f1End by remember { mutableStateOf(saved.optJSONObject("f1")?.optLong("end", 0L) ?: 0L) }
    var f1n by remember { mutableStateOf(saved.optInt("f1n", 0)) }
    var taskText by remember { mutableStateOf("") }
    var logText by remember { mutableStateOf("") }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }

    fun save() {
        val o = JSONObject()
        val co = JSONObject(); COST_KEYS.forEach { (k, _, def) -> co.put(k, cost[k]?.toDoubleOrNull() ?: 0.0) }
        o.put("cost", co)
        val weeks = JSONArray(); for (i in 0 until 13) weeks.put(JSONObject().put("g", weekGoal[i]).put("d", weekDone[i]))
        val lg = JSONArray(); logs.forEach { lg.put(JSONObject().put("d", it.first).put("t", it.second)) }
        o.put("cc", JSONObject().put("weeks", weeks).put("log", lg))
        if (f1End > 0L) o.put("f1", JSONObject().put("task", f1Task).put("end", f1End))
        o.put("f1n", f1n)
        StudyToolsStore.write(ctx, o)
    }

    // HTML setInterval: tick every second while a task runs; when time is up it counts as finished
    LaunchedEffect(f1End) {
        while (f1End > 0L) {
            now = System.currentTimeMillis()
            if (now >= f1End) {
                val t = f1Task
                f1End = 0L; f1n += 1; save()
                toast(ctx, "Time is up: $t")
                break
            }
            delay(1000)
        }
    }

    fun costNum(k: String): Double = cost[k]?.toDoubleOrNull() ?: 0.0

    LvScreen {
        LvTopBar("Study tools", onBack = onBack, serif = true, titleSize = 28)

        // ---------- One task at a time ----------
        LvSectionTitle("One task at a time")
        LvCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp) {
            if (f1End > 0L) {
                val left = maxOf(0L, Math.round((f1End - now) / 1000.0))
                BasicText("Only this, right now:", style = LvType.small.copy(color = c.grey))
                BasicText(f1Task, style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 26.sp, lineHeight = 33.sp, color = c.ink), modifier = Modifier.padding(top = 6.dp, bottom = 6.dp))
                BasicText(mmss(left), style = LvType.strong.copy(fontSize = 44.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp, color = c.ink))
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    LvPill("Done", { f1End = 0L; f1n += 1; save(); toast(ctx, "Well done") }, modifier = Modifier.weight(1f))
                    LvChip("Stop", onClick = { f1End = 0L; save() })
                }
            } else {
                LvInput(taskText.take(80), { taskText = it.take(80) }, placeholder = "What is the ONE thing?")
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15, 25, 45).forEach { m ->
                        LvChip("Start $m min", onClick = {
                            f1Task = taskText.trim().ifBlank { "Study" }
                            f1End = System.currentTimeMillis() + m * 60000L
                            now = System.currentTimeMillis()
                            taskText = ""; save()
                        })
                    }
                }
                BasicText("The timer starts at once. No list, no choices: just one task.", style = LvType.small.copy(fontSize = 12.5.sp, color = c.grey), modifier = Modifier.padding(top = 8.dp))
                if (f1n > 0) BasicText("Finished so far: $f1n", style = LvType.small.copy(color = c.grey), modifier = Modifier.padding(top = 6.dp))
            }
        }

        // ---------- Education cost calculator ----------
        LvSectionTitle("Education cost calculator")
        LvCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp) {
            COST_KEYS.forEachIndexed { i, (k, label, _) ->
                BasicText(label, style = LvType.small.copy(fontSize = 12.5.sp, color = c.grey), modifier = Modifier.padding(top = if (i == 0) 0.dp else 8.dp, bottom = 3.dp))
                LvInput(cost[k] ?: "", { v ->
                    val clean = v.filter { ch -> ch.isDigit() || ch == '.' }.take(12)
                    cost[k] = clean; save()
                }, number = true)
            }
            // HTML costOut()
            val fee = costNum("fee"); val hostel = costNum("hostel"); val other = costNum("other")
            val years = costNum("years"); val loan = costNum("loan"); val rate = costNum("rate"); val tenure = costNum("tenure")
            val total = (fee + hostel + other) * years
            val bal = loan * (1 + rate / 1200.0).pow(12 * years)          // interest keeps adding while you study
            val e = emi(bal, rate, tenure)
            val paid = e * Math.round(tenure * 12)
            val real = total - loan + paid
            Column(
                Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(18.dp)).background(c.chip).padding(14.dp)
            ) {
                val ls = LvType.body.copy(fontSize = 14.5.sp, lineHeight = 24.sp, color = c.ink)
                BasicText("Study cost (${numText(years)} yr): " + inr(total), style = ls.copy(fontWeight = FontWeight.SemiBold))
                if (loan > 0) {
                    BasicText("Loan grows to " + inr(bal) + " by the time you finish", style = ls)
                    BasicText("EMI: " + inr(e) + " / month for " + numText(tenure) + " yr", style = ls)
                    BasicText("Total you pay the bank: " + inr(paid), style = ls)
                    BasicText(
                        "Real cost with loan: " + inr(real) + " (" + (if (total > 0) String.format(Locale.US, "%.2f", real / total) else "0") + "\u00D7 the fees)",
                        style = ls.copy(color = androidx.compose.ui.graphics.Color(0xFFC25A14))
                    )
                } else {
                    BasicText("No loan entered.", style = ls.copy(color = c.grey))
                }
                BasicText("A simple estimate. Banks differ (some charge interest only during the course). Check with your bank.", style = LvType.small.copy(fontSize = 12.sp, color = c.grey), modifier = Modifier.padding(top = 6.dp))
            }
        }

        // ---------- 90-day career compass ----------
        LvSectionTitle("90-day career compass")
        LvCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp) {
            BasicText("One goal per week. Tick it when it is really done.", style = LvType.small.copy(color = c.grey), modifier = Modifier.padding(bottom = 6.dp))
            for (i in 0 until 13) {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val on = weekDone[i]
                    Box(
                        Modifier.size(22.dp).clip(RoundedCornerShape(6.dp))
                            .background(if (on) c.orange else c.card)
                            .border(1.dp, if (on) c.orange else c.line, RoundedCornerShape(6.dp))
                            .lvClick { weekDone[i] = !weekDone[i]; save() },
                        contentAlignment = Alignment.Center
                    ) { if (on) BasicText("\u2713", style = LvType.strong.copy(fontSize = 14.sp, color = androidx.compose.ui.graphics.Color.White)) }
                    Box(Modifier.weight(1f)) {
                        LvInput(weekGoal[i], { v -> weekGoal[i] = v.take(90); save() }, placeholder = "Week ${i + 1} goal")
                    }
                }
            }
            BasicText("Output log (things you finished: applications, messages, projects)", style = LvType.small.copy(color = c.grey), modifier = Modifier.padding(top = 16.dp, bottom = 6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { LvInput(logText, { logText = it.take(90) }, placeholder = "e.g. Sent 3 applications") }
                LvChip("Add", onClick = {
                    val v = logText.trim()
                    if (v.isNotEmpty()) {
                        val d = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(java.util.Date())
                        logs.add(d to v); logText = ""; save()
                    }
                })
            }
            logs.takeLast(8).reversed().forEach { (d, t) ->
                BasicText("$d \u00B7 $t", style = LvType.small.copy(fontSize = 13.sp, color = c.grey), modifier = Modifier.padding(top = 6.dp))
            }
            BasicText("Weeks done: ${weekDone.count { it }} / 13 \u00B7 Logged: ${logs.size}", style = LvType.small.copy(color = c.grey), modifier = Modifier.padding(top = 8.dp))
        }
        Spacer(Modifier.height(18.dp))
    }
}
