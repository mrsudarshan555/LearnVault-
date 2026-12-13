package app.learnvault.ui.icons

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.learnvault.ui.theme.LvTheme

/**
 * The inline SVG icon set of the old page (ic('name')) as ImageVectors.
 * Same look as the CSS "svg.i": 24x24 box, no fill, stroke 1.8, round caps and joins. Icons whose SVG had fill="currentColor"
 * (homeF, notesF, layersF) are filled AND stroked, exactly like in the browser.
 */
object LvIcons {
    private val cache: HashMap<String, ImageVector> = HashMap()

    fun get(name: String): ImageVector {
        val hit = cache[name]
        if (hit != null) return hit
        val parts: List<Pair<String, Boolean>> = LV_ICON_PATHS[name] ?: LV_ICON_PATHS_EXTRA[name] ?: LV_ICON_PATHS.getValue("spark")
        val box = if (name.startsWith("a20_")) 20f else 24f
        val b = ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = box,
            viewportHeight = box
        )
        for (p in parts) {
            val nodes = addPathNodes(p.first)
            if (name.startsWith("a20_")) {
                b.addPath(pathData = nodes, fill = SolidColor(Color.Black))          // the old chat icons are plain filled shapes, no stroke
            } else if (p.second) {
                b.addPath(
                    pathData = nodes,
                    fill = SolidColor(Color.Black),
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = 1.8f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round
                )
            } else {
                b.addPath(
                    pathData = nodes,
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = 1.8f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round
                )
            }
        }
        val v = b.build()
        cache[name] = v
        return v
    }

    fun has(name: String): Boolean = (LV_ICON_PATHS.containsKey(name) || LV_ICON_PATHS_EXTRA.containsKey(name))
}

@Composable
fun LvIcon(
    name: String,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    tint: Color = LvTheme.colors.ink,
    contentDescription: String? = null
) {
    Image(
        imageVector = LvIcons.get(name),
        contentDescription = contentDescription,
        modifier = modifier.size(size),
        colorFilter = ColorFilter.tint(tint)
    )
}
