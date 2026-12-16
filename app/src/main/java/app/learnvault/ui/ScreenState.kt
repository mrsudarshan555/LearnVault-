package app.learnvault.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * The mutable globals the old page kept while a page was open (CUR, NOTENEW, AF, RV, PDFV ...).
 * Navigation still uses the same page names; the page reads what it needs from here.
 */
object ScreenState {
    /** v4.145: a job from outside the app (widget, notification): "ask", "notes", "focus", "focusgo", "dsum", "link". LvApp runs it once and clears it. */
    var launch: String by mutableStateOf("")
    /** v4.146: the text another app shared to LearnVault (YouTube / Instagram "Share", or text selected > LearnVault). HomeScreen turns it into the add-link sheet. */
    var shareText: String = ""

    /** Item page: the open item id. */
    var curId: String = ""

    /** Note page: null means a new note. */
    var noteId: String? = null
    var noteCreate: Boolean = false

    /** Extra features -> folder page. */
    var appfPlatform: String = ""
    var appfKind: Int? = null

    /** Topics page detail. */
    var topic: String = ""

    /** Library tag/star filter. */
    var libraryQuery: String = ""
    var libraryFolders: Boolean = true

    /** Videos watched filter: -1 all, 0 Good, 1 Medium, 2 Useless. */
    var vidsFilter: Int = -1

    /** PDF page. */
    var pdfFromExport: Boolean = false

    /** Revise session started from the Revise tab. */
    data class RevItem(val id: String, val index: Int, val title: String, val retry: Boolean = false)

    var revQueue: List<RevItem> = emptyList()
    var revSessionMode: String = "quiz"

    /** Ask page: a prompt put in the box by another screen (5-minute challenge). */
    var askDraft: String = ""

    /** Ask page: start a new chat inside this project (Project page "+ New chat here"). Empty = none. */
    var askProject: String = ""
}
