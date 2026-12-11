package app.learnvault.data

/** normTag / tagsOf / autoTags from index.html (note and video tags). Pure Kotlin. */
object Tags {
    private val AUTO: List<Pair<String, Regex>> = listOf(
        "hacking" to Regex("hack|nmap|burp|pentest|ctf|kali|metasploit|vulnerab", RegexOption.IGNORE_CASE),
        "coding" to Regex("code|coding|python|java|javascript|react|api|program|developer|function|class", RegexOption.IGNORE_CASE),
        "polity" to Regex("polity|constitution|upsc|governance|parliament|article", RegexOption.IGNORE_CASE),
        "history" to Regex("history|freedom|revolution|ancient|medieval|modern", RegexOption.IGNORE_CASE),
        "geography" to Regex("geography|climate|river|mountain|monsoon|map", RegexOption.IGNORE_CASE),
        "economy" to Regex("economy|economics|market|inflation|gdp|budget|tax", RegexOption.IGNORE_CASE),
        "science" to Regex("science|physics|chemistry|biology|atom|cell|energy", RegexOption.IGNORE_CASE),
        "english" to Regex("english|vocabulary|grammar|spoken|pronunciation", RegexOption.IGNORE_CASE),
        "maths" to Regex("math|maths|algebra|geometry|calculus|equation|number", RegexOption.IGNORE_CASE),
        "editing" to Regex("edit|editing|premiere|after effects|davinci|capcut|colour|color grade", RegexOption.IGNORE_CASE),
        "exam" to Regex("exam|revision|syllabus|question|mcq|answer|test", RegexOption.IGNORE_CASE)
    )

    /** JS: String(t||'').replace(/^#+/,'').replace(/\s+/g,' ').trim().toLowerCase() */
    fun normTag(t: String?): String {
        val s = (t ?: "").replace(Regex("^#+"), "").replace(Regex("\\s+"), " ")
        return s.trim().lowercase()
    }

    /** JS tagsOf: normalised, unique, at most 8. */
    fun tagsOf(raw: List<String>): List<String> {
        val o = ArrayList<String>()
        for (r in raw) {
            val t = normTag(r)
            if (t.isNotEmpty() && !o.contains(t) && o.size < 8) o.add(t)
        }
        return o
    }

    /** JS autoTags(text) with the learner's goal as fallback. */
    fun autoTags(text: String?, goal: String?): List<String> {
        val x = (text ?: "").lowercase()
        val o = ArrayList<String>()
        for (z in AUTO) {
            if (z.second.containsMatchIn(x) && o.size < 4) o.add(z.first)
        }
        if (o.isEmpty()) {
            val g = (goal ?: "").lowercase()
            for (z in AUTO) {
                if (g.isNotEmpty() && z.second.containsMatchIn(g) && o.size < 2) o.add(z.first)
            }
        }
        return o
    }
}
