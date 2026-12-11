package app.learnvault.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SrsGoldenTest {
    private fun card(q: JSONObject): Srs.Card = Srs.Card(
        s = if (q.has("s") && !q.isNull("s")) q.getDouble("s") else null,
        d = if (q.has("d") && !q.isNull("d")) q.getDouble("d") else null,
        due = if (q.has("due") && !q.isNull("due")) q.getDouble("due") else null,
        last = if (q.has("last") && !q.isNull("last")) q.getDouble("last") else null,
        n = q.optInt("n", 0),
        st = q.optInt("st", 0)
    )

    @Test
    fun nextMatchesJavaScript() {
        val g = Golden.obj("srs.json")
        val cases = g.getJSONArray("next")
        assertTrue(cases.length() > 50)
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            val e = c.getJSONObject("expect")
            val r = Srs.next(card(c.getJSONObject("q")), c.getInt("g"), c.getDouble("now"))
            val msg = "case $i q=${c.getJSONObject("q")} g=${c.getInt("g")}"
            assertTrue("$msg s ${r.s} vs ${e.getDouble("s")}", Golden.near(r.s, e.getDouble("s")))
            assertTrue("$msg d ${r.d} vs ${e.getDouble("d")}", Golden.near(r.d, e.getDouble("d")))
            assertTrue("$msg due ${r.due} vs ${e.getDouble("due")}", Golden.near(r.due, e.getDouble("due")))
        }
    }

    @Test
    fun recordUpdatesTheCardLikeRrecord() {
        val now = 1.7e12
        val right = Srs.Card(n = 0, st = 0)
        assertEquals(false, Srs.record(right, true, now))
        assertEquals(1, right.n); assertEquals(1, right.st)
        assertTrue((right.s ?: 0.0) > 0.0 && (right.due ?: 0.0) > now && right.last == now)
        val wrong = Srs.Card(s = 10.0, d = 5.0, n = 3, st = 3, last = now - 10 * Srs.DAY)
        assertEquals(true, Srs.record(wrong, false, now))
        assertEquals(0, wrong.st); assertEquals(4, wrong.n)
        assertTrue(Math.abs((wrong.due ?: 0.0) - now - Srs.DAY) < 1.0)   // wrong answer: due tomorrow
        val top = Srs.Card(s = 20.0, d = 3.0, n = 9, st = 5, last = now - 20 * Srs.DAY)
        Srs.record(top, true, now)
        assertEquals(5, top.st)                                            // stage never goes above 5
    }

    @Test
    fun recallDueAndNextDueMatchJavaScript() {
        val g = Golden.obj("srs.json")
        val now = g.getDouble("now")
        val recs = g.getJSONArray("rec")
        for (k in 0 until recs.length()) {
            val c = recs.getJSONObject(k)
            val e = c.getJSONObject("expect")
            val log = (0 until c.getJSONArray("qlog").length()).map {
                val a = c.getJSONArray("qlog").getJSONArray(it)
                Srs.QLogEntry(a.getDouble(0), a.getInt(1))
            }
            val rc = Srs.recall(log, now)
            if (e.isNull("recall")) assertNull("recall $k", rc) else assertEquals("recall $k", e.getInt("recall"), rc)

            val titles = HashMap<String, String>()
            val docs = c.getJSONArray("docs")
            for (i in 0 until docs.length()) titles[docs.getJSONObject(i).getString("id")] = docs.getJSONObject(i).getString("title")
            val q = c.getJSONObject("q")
            val all = ArrayList<Srs.Ref>()
            for (id in listOf("a", "b", "x")) {   // same order as Object.keys in the generator
                if (!titles.containsKey(id) || !q.has(id)) continue
                val qs = q.getJSONObject(id).getJSONArray("qs")
                for (i in 0 until qs.length()) all.add(Srs.Ref(id, i, titles.getValue(id), card(qs.getJSONObject(i))))
            }
            assertEquals("all $k", Golden.strings(e.getJSONArray("all")), all.map { it.id + ":" + it.index })
            val weak = HashMap<String, Int>()
            val wa = c.getJSONArray("weak")
            for (i in 0 until wa.length()) { val w = wa.getJSONObject(i); weak[w.getString("title").lowercase()] = w.optInt("n", 1).let { if (it == 0) 1 else it } }
            val due = Srs.dueList(all, now, weak)
            assertEquals("dueCount $k", e.getInt("dueCount"), due.size)
            assertEquals("dueOrder $k", Golden.strings(e.getJSONArray("dueOrder")), due.map { it.id + ":" + it.index })
            assertTrue("nextDue $k", Golden.near(Srs.nextDue(all, now), e.getDouble("nextDue")))
        }
    }
}
