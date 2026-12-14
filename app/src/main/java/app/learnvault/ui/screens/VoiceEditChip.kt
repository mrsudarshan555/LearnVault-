package app.learnvault.ui.screens

import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import app.learnvault.ui.components.LvChip

/** HTML `etalk`: say the change by voice; the words go to the same AI edit as "Tell what to change". */
@Composable
fun VoiceEditChip(onText: (String) -> Unit) {
    val ctx = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val said = r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim()
        if (!said.isNullOrEmpty()) onText(said.take(300))
    }
    LvChip("Ask Saathi to edit", onClick = {
        try {
            ask.launch(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_PROMPT, "What should change?")
            )
        } catch (e: Exception) {
            Toast.makeText(ctx, "Speaking is not available on this phone. Use Tell what to change.", Toast.LENGTH_SHORT).show()
        }
    }, on = true)
}
