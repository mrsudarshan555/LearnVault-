package app.learnvault.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LvStateTest {
    private val old = """{"ob":true,"goal":"UPSC","auth":true,"prof":{"name":"Ravi","comm":["a"],"extra":"keep"},
      "notes":[{"id":"n1","title":"Polity","t":1700000000000,"body":"x","tags":["polity"],"pinned":true,"futureField":{"z":1}}],
      "prem":true,"plan":"month","cfg":{"lang":"Hindi","theme":"dark","avoice":"AI voice","brandNewSetting":42},"acc":7,
      "q":{"n1":{"t":"Polity","k":"note","qs":[{"q":"q1","o":["a","b"],"a":0,"st":2,"n":2,"due":5,"w":3}]}},"qlog":[[1700000000000,1],[1700000100000,0]]}"""

    @Test
    fun oldPageDataLoadsAndSavesBackWithoutLosingAnything() {
        val st = LvState.fromJson(JSONObject(old))
        assertTrue(st.ob); assertTrue(st.auth); assertTrue(st.prem)
        assertEquals("UPSC", st.goal); assertEquals("month", st.plan); assertEquals(7L, st.acc)
        assertEquals("Hindi", st.lang); assertEquals("dark", st.theme)
        assertEquals("Ravi", st.displayName)
        assertEquals(2, st.qlog.size)
        val back = LvState.fromJson(st.toJson())
        assertEquals(42, back.cfg.getInt("brandNewSetting"))                       // unknown settings survive
        assertEquals("keep", back.prof.getString("extra"))                         // unknown profile fields survive
        val note = back.notes.getJSONObject(0)
        assertEquals(1, note.getJSONObject("futureField").getInt("z"))            // unknown note fields survive
        assertTrue(note.getBoolean("pinned"))
        assertEquals(3, back.q.getJSONObject("n1").getJSONArray("qs").getJSONObject(0).getInt("w"))
        assertEquals(2, back.qlog.size)
    }

    @Test
    fun missingOrBrokenPartsFallBackToDefaultsLikeTheJavaScript() {
        val st = LvState.fromJson(JSONObject("""{"notes":"nope","prof":5,"cfg":null,"q":[],"qlog":"x","plan":""}"""))
        assertFalse(st.ob); assertEquals("", st.goal); assertEquals(0, st.notes.length()); assertEquals("year", st.plan)
        assertEquals("Auto", st.lang); assertEquals("system", st.theme); assertTrue(st.cfgBool("notif", false)); assertEquals("10 PM", st.cfgString("pdfT", ""))
        assertEquals(0, st.q.length()); assertEquals(0, st.qlog.size)
        assertEquals(0, LvState.fromJson(null).notes.length())
    }

    @Test
    fun guestAndLearnerAreNoName() {
        val p = JSONObject(); p.put("name", "Guest")
        assertEquals("", LvState(prof = p).displayName)
        p.put("name", "Learner"); assertEquals("", LvState(prof = p).displayName)
    }

    @Test
    fun legacyLocalStorageDumpIsReadFromTheLvKey() {
        val legacy = JSONObject(); legacy.put("lv", old); legacy.put("lvfst", "{\"days\":{}}")
        val st = LvStateStore.fromLegacy(legacy)
        assertEquals("UPSC", st.goal); assertEquals(1, st.notes.length())
        assertEquals(0, LvStateStore.fromLegacy(JSONObject()).notes.length())          // fresh install
        val bad = JSONObject(); bad.put("lv", "{not json"); assertFalse(LvStateStore.fromLegacy(bad).ob)   // broken text = empty state, no crash
        assertEquals(JSONArray().length(), LvStateStore.fromLegacy(bad).notes.length())
    }
}
