package app.learnvault.data

import org.junit.Assert.assertEquals
import org.junit.Test

class TagsGoldenTest {
    @Test
    fun autoTagsMatchJavaScript() {
        val a = Golden.obj("tags.json").getJSONArray("auto")
        for (i in 0 until a.length()) {
            val c = a.getJSONObject(i)
            assertEquals("auto $i text='${c.getString("text")}' goal='${c.getString("goal")}'",
                Golden.strings(c.getJSONArray("expect")), Tags.autoTags(c.getString("text"), c.getString("goal")))
        }
    }

    @Test
    fun tagsOfMatchesJavaScript() {
        val a = Golden.obj("tags.json").getJSONArray("tagsOf")
        for (i in 0 until a.length()) {
            val c = a.getJSONObject(i)
            assertEquals("tagsOf $i", Golden.strings(c.getJSONArray("expect")), Tags.tagsOf(Golden.strings(c.getJSONArray("raw"))))
        }
    }
}
