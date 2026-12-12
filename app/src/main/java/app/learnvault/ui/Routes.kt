package app.learnvault.ui

/** Tabs and pages of the app. Page names are the same strings the old HTML used in pg('...'). */
object Routes {
    const val HOME: String = "home"
    const val LIBRARY: String = "library"
    const val COMMUNITY: String = "community"
    const val REVISE: String = "revise"
    const val SETTINGS: String = "settings"
    const val PAGE: String = "page/{name}"
    fun page(name: String): String = "page/" + name
}

val TAB_ROUTES: List<String> = listOf(Routes.HOME, Routes.LIBRARY, Routes.COMMUNITY, Routes.REVISE, Routes.SETTINGS)

/** Every pg('...') page of index.html (verified by grep, see PORT_STATUS.md). */
val PAGE_NAMES: List<String> = listOf(
    "alarmform", "alarmperm", "allnotes", "appf", "applock", "ask", "bedtime", "dsum", "extra", "focus", "help", "about", "item", "lock", "memory", "note",
    "p5browse", "p5conn", "p5custom", "p5tools", "p8at", "p8canvas", "p8cards", "p8doubts", "p8exam", "p8gloss", "p8habits",
    "p8high", "p8hub", "p8mind", "p8prompts", "p8settings", "p8timeline", "pdf", "plan", "planform", "premium", "privacy",
    "profile", "prog", "project", "rep", "rev", "rlog", "srcapps", "terms", "tools", "topics", "trp", "vids"
)
