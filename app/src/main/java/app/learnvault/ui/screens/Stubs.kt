package app.learnvault.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.learnvault.R
import app.learnvault.ui.PAGE_NAMES
import app.learnvault.ui.components.lvClick
import app.learnvault.ui.icons.LvIcon
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType

/*
 * STEP 1 placeholders. Each one is replaced by the real screen in the step listed in PORT_STATUS.md.
 * Nothing here talks to the old WebView app.
 */

@Composable
fun TabStub(title: String) {
    val c = LvTheme.colors
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            BasicText(text = title, style = LvType.title.copy(color = c.ink))
            Spacer(modifier = Modifier.height(8.dp))
            BasicText(text = "Native screen (step 1 shell)", style = LvType.small.copy(color = c.grey))
        }
    }
}

/** Temporary Home: an index of every page so each route can be opened and checked. Replaced in step 3. */
@Composable
fun HomeStub(onOpenPage: (String) -> Unit, onSettings: () -> Unit) {
    val c = LvTheme.colors
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 130.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "head") {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    BasicText(text = "Home", style = LvType.title.copy(color = c.ink))
                    BasicText(text = "Step 1 shell: tap a page to open its empty screen", style = LvType.small.copy(color = c.grey))
                }
                val settingsLabel = stringResource(R.string.native_settings)
                Box(
                    modifier = Modifier
                        .lvClick(onClick = onSettings)
                        .height(48.dp)
                        .padding(horizontal = 12.dp)
                        .semantics { contentDescription = settingsLabel; role = Role.Button },
                    contentAlignment = Alignment.Center
                ) {
                    LvIcon(name = "set", size = 22.dp, tint = c.ink)
                }
            }
        }
        items(items = PAGE_NAMES, key = { it }) { name ->
            val shape = RoundedCornerShape(16.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .lvClick(onClick = { onOpenPage(name) })
                    .background(color = c.card, shape = shape)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                BasicText(text = name, style = LvType.label.copy(color = c.ink))
            }
        }
    }
}

@Composable
fun PageStub(name: String, onBack: () -> Unit) {
    val c = LvTheme.colors
    val backLabel = stringResource(R.string.native_back)
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .lvClick(onClick = onBack)
                    .height(48.dp)
                    .padding(horizontal = 12.dp)
                    .semantics { contentDescription = backLabel; role = Role.Button },
                contentAlignment = Alignment.Center
            ) {
                LvIcon(name = "back", size = 24.dp, tint = c.ink)
            }
            BasicText(text = name, style = LvType.strong.copy(color = c.ink))
        }
        TabStub(title = name)
    }
}
