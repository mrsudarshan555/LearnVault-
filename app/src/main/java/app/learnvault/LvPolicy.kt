package app.learnvault

import android.content.Context
import app.learnvault.data.Repo

/** The policy of 17 December 2026 added screen explaining and picture search. Both wait until the learner has agreed to it. */
object LvPolicy {
    const val CHANGED_AT = 1797465600000L
    const val ASK = "The Privacy Policy changed. Ask the learner to open LearnVault and tap I agree first."
    const val WHAT = "When you ask the AI about your screen, the visible text in the open app (it can include messages) is sent to Google Gemini. " +
        "Password fields and typed text are left out of that text. Share screen and circle-to-ask send pictures of the screen, which can show anything visible. " +
        "Picture and web searches send your search words to Wikimedia Commons, DuckDuckGo or a dictionary service. The AI does not tap or type."

    fun agreed(ctx: Context): Boolean {
        Repo.init(ctx)
        return Repo.state.value.acc >= CHANGED_AT
    }
}
