package app.learnvault.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

/** lvSumData (streak, today's counts, due questions) and recompute (7-day buckets) against the JavaScript, in three time zones. */
class SummaryGoldenTest {
    private val zones = mapOf("Asia_Kolkata" to "Asia/Kolkata", "America_New_York" to "America/New_York", "UTC" to "UTC")

    @Test
    fun dailySummaryMatchesJavaScript() {
        for ((file, id) in zones) {
            val g = Golden.obj("summary_$file.json")
            val zone = TimeZone.getTimeZone(id)
            val now = g.getDouble("now")
            val cases = g.getJSONArray("summary")
            for (i in 0 until cases.length()) {
                val c = cases.getJSONObject(i)
                val inp = c.getJSONObject("input")
                val notes = (0 until inp.getJSONArray("notes").length()).map {
                    val n = inp.getJSONArray("notes").getJSONObject(it)
                    DaySummary.NoteLite(if (n.isNull("t")) null else n.getDouble("t"), Golden.strings(n.getJSONArray("tags")))
                }
                val ql = (0 until inp.getJSONArray("qlog").length()).map {
                    val a = inp.getJSONArray("qlog").getJSONArray(it); Srs.QLogEntry(a.getDouble(0), a.getInt(1))
                }
                val focus = HashMap<String, Int>()
                val fo = inp.getJSONObject("focus")
                val ks = fo.keys()
                while (ks.hasNext()) { val k = ks.next(); focus[k] = fo.getInt(k) }
                val nativeTarget: Int? = if (inp.isNull("nativeTarget")) null else inp.getInt("nativeTarget")
                val r = DaySummary.compute(DaySummary.Input(
                    now = now, zone = zone, itemTimes = Golden.doubles(inp.getJSONArray("items")), notes = notes, qlog = ql,
                    focusDays = focus, runningMinutes = inp.getInt("running"), target = DaySummary.targetOf(nativeTarget),
                    dues = Golden.doubles(inp.getJSONArray("dues"))))
                val e: JSONObject = c.getJSONObject("expect")
                val m = "$id / ${c.getString("name")}"
                assertEquals("$m day", e.getString("day"), r.day)
                assertEquals("$m focus", e.getInt("focus"), r.focus)
                assertEquals("$m running", e.getInt("running"), r.running)
                assertEquals("$m target", e.getInt("target"), r.target)
                assertEquals("$m pct", e.getInt("pct"), r.pct)
                assertEquals("$m notes", e.getInt("notes"), r.notes)
                assertEquals("$m videos", e.getInt("videos"), r.videos)
                assertEquals("$m answered", e.getInt("answered"), r.answered)
                assertEquals("$m right", e.getInt("right"), r.right)
                assertEquals("$m streak", e.getInt("streak"), r.streak)
                assertEquals("$m memory_line", e.getString("memory_line"), r.memoryLine)
                assertEquals("$m due_now", e.getInt("due_now"), r.dueNow)
                assertEquals("$m due_tomorrow", e.getInt("due_tomorrow"), r.dueTomorrow)
                assertEquals("$m active", e.getBoolean("active"), r.active)
                assertEquals("$m days", Golden.strings(e.getJSONArray("days")), r.days)
            }
        }
    }

    @Test
    fun sevenDayBucketsMatchJavaScript() {
        for ((file, id) in zones) {
            val g = Golden.obj("summary_$file.json")
            val zone = TimeZone.getTimeZone(id)
            val now = g.getDouble("now")
            val cases = g.getJSONArray("daystats")
            for (i in 0 until cases.length()) {
                val c = cases.getJSONObject(i)
                val arr = c.getJSONObject("input").getJSONArray("items")
                val items = (0 until arr.length()).map {
                    val x = arr.getJSONObject(it)
                    DayStats.Item(x.getDouble("t"), x.getInt("cls"), x.getInt("kind"), if (x.isNull("topic")) null else x.getString("topic"), x.getBoolean("summary"))
                }
                val r = DayStats.compute(items, now, zone)
                val e = c.getJSONObject("expect")
                val m = "$id / ${c.getString("name")}"
                val days = e.getJSONArray("days")
                for (d in 0 until 7) for (k in 0 until 3) assertEquals("$m day $d class $k", days.getJSONArray(d).getInt(k), r.days[d][k])
                assertEquals("$m total", e.getInt("total"), r.total)
                for (k in 0 until 3) assertEquals("$m week $k", e.getJSONArray("week").getInt(k), r.week[k])
                for (k in 0 until 3) assertEquals("$m types $k", e.getJSONArray("types").getInt(k), r.typesToday[k])
                assertEquals("$m topics", e.getInt("topics"), r.topics)
                assertEquals("$m summaries", e.getInt("summaries"), r.summaries)
                assertTrue("$m g", Golden.near(r.g, e.getDouble("g")))
                assertTrue("$m gm", Golden.near(r.gm, e.getDouble("gm")))
            }
        }
    }
}
