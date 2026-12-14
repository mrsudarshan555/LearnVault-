package app.learnvault.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.learnvault.R
import app.learnvault.ui.Routes
import app.learnvault.ui.icons.LvIcon
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType

/**
 * Floating bottom bar of the old page: Home, Library, Community as round "pills" (the selected one grows and shows its label,
 * its icon switches to the filled variant) and the round Ask button on the right.
 * Sizes from the CSS: .nb height 58 / min-width 58 / selected padding 0 20, icon 22, gap 7, fab 58, nav padding 12/14.
 */
@Composable
fun BottomNav(current: String?, onTab: (String) -> Unit, onAsk: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        NavButton(icon = "home", label = stringResource(R.string.nav_home), on = current == Routes.HOME, onClick = { onTab(Routes.HOME) })
        Spacer(modifier = Modifier.weight(1f))
        NavButton(icon = "notes", label = stringResource(R.string.nav_library), on = current == Routes.LIBRARY, onClick = { onTab(Routes.LIBRARY) })
        Spacer(modifier = Modifier.width(10.dp))
        NavButton(icon = "layers", label = stringResource(R.string.nav_community), on = current == Routes.COMMUNITY, onClick = { onTab(Routes.COMMUNITY) })
        Spacer(modifier = Modifier.weight(1f))
        AskButton(onClick = onAsk)
    }
}

@Composable
private fun NavButton(icon: String, label: String, on: Boolean, onClick: () -> Unit) {
    val c = LvTheme.colors
    val shape = RoundedCornerShape(percent = 50)
    val shadowColor = Color(0x17000000)
    Row(
        modifier = Modifier
            .lvClick(onClick = onClick)
            .height(58.dp)
            .widthIn(min = 58.dp)
            .shadow(elevation = 8.dp, shape = shape, ambientColor = shadowColor, spotColor = shadowColor)
            .background(color = c.card, shape = shape)
            .border(width = 1.dp, color = c.line, shape = shape)
            .padding(horizontal = if (on) 20.dp else 0.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = label
                role = Role.Button
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (on && icon == "notes") {
            // the old page strokes the lines of the filled page icon in the card colour, so they stay visible
            androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                LvIcon(name = "notesFb", size = 22.dp, tint = c.ink)
                LvIcon(name = "notesFl", size = 22.dp, tint = if (c.dark) c.base else Color.White)
            }
        } else LvIcon(
            name = if (on) icon + "F" else icon,
            size = 22.dp,
            tint = if (on) c.ink else c.grey
        )
        if (on) {
            Spacer(modifier = Modifier.width(7.dp))
            BasicText(text = label, style = LvType.label.copy(color = c.ink))
        }
    }
}

@Composable
private fun AskButton(onClick: () -> Unit) {
    Image(
        painter = painterResource(id = R.drawable.ai_assistant_icon),
        contentDescription = stringResource(R.string.nav_ask),
        modifier = Modifier
            .lvClick(onClick = onClick)
            .size(58.dp)
    )
}
