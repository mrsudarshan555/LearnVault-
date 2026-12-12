package app.learnvault.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.learnvault.data.PdfFile
import app.learnvault.ui.components.LvScreen
import app.learnvault.ui.components.LvTopBar
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType

@Composable
fun PdfScreen(onBack: () -> Unit) {
    val v by PdfFile.version.collectAsState()
    val name = PdfFile.name
    val total = PdfFile.total
    val pages = remember(v) { PdfFile.pages }
    val error = PdfFile.error

    LvScreen {
        LvTopBar("PDF", onBack = onBack, serif = true, titleSize = 28)
        BasicText(
            name.ifBlank { "PDF" },
            style = LvType.strong.copy(fontSize = 21.sp, color = LvTheme.colors.ink, lineHeight = 27.sp)
        )
        BasicText(
            if (total > 0) "$total" + (if (total == 1) " page" else " pages") else "Opening…",
            style = LvType.small.copy(fontSize = 12.5.sp, color = LvTheme.colors.grey),
            modifier = Modifier.padding(top = 3.dp, bottom = 12.dp)
        )
        if (error.isNotBlank()) {
            BasicText(error, style = LvType.small.copy(fontSize = 13.sp, color = Color(0xFFE5484D)))
        }
        if (pages.isEmpty() && error.isBlank()) {
            BasicText("Loading pages…", style = LvType.small.copy(fontSize = 12.5.sp, color = LvTheme.colors.grey))
        }
        pages.forEach { page ->
            Image(
                bitmap = page.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.FillWidth,
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                    .shadow(6.dp, RoundedCornerShape(6.dp))
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.White)
            )
        }
        if (total > pages.size && pages.isNotEmpty()) {
            BasicText(
                "Showing the first ${pages.size} pages. Saathi reads the whole PDF.",
                style = LvType.small.copy(fontSize = 12.5.sp, color = LvTheme.colors.grey),
                modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp)
            )
        }
        Spacer(Modifier.height(10.dp))
    }
}
