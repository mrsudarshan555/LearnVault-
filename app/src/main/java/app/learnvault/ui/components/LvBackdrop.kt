package app.learnvault.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform

/** Counts the sheets/dialogs that are open. While it is above 0 the page behind them is blurred (the old page's backdrop-filter). */
object LvBlur {
    var count: Int by mutableStateOf(0)
}

/** Put this in any overlay: while [visible] the page behind it is blurred. */
@Composable
fun LvBlurWhile(visible: Boolean = true) {
    DisposableEffect(visible) {
        if (visible) LvBlur.count++
        onDispose { if (visible) LvBlur.count-- }
    }
}

private fun DrawScope.glow(cx: Float, cy: Float, rx: Float, ry: Float, color: Color) {
    val ox = size.width * cx
    val oy = size.height * cy
    val rw = size.width * rx
    val rh = size.height * ry
    if (rw <= 0f || rh <= 0f) return
    withTransform({ scale(1f, rh / rw, Offset(ox, oy)) }) {
        drawCircle(
            brush = Brush.radialGradient(
                0f to color, 0.72f to Color.Transparent, 1f to Color.Transparent,
                center = Offset(ox, oy), radius = rw
            ),
            radius = rw, center = Offset(ox, oy)
        )
    }
}

/** html #pg in light mode: #F7F6F4 with five soft glows (peach left, blue top-right, green right, cream centre, peach bottom-left). */
fun Modifier.lvLightBackdrop(): Modifier = this.drawBehind {
    drawRect(Color(0xFFF7F6F4))
    glow(0.00f, 1.04f, 0.70f, 0.30f, Color(0xCCFFDEC8))
    glow(0.45f, 0.62f, 0.50f, 0.30f, Color(0x8CFFECC8))
    glow(1.08f, 0.66f, 0.55f, 0.34f, Color(0xB3C4E2D0))
    glow(1.05f, 0.06f, 0.60f, 0.34f, Color(0xBFCEE2FA))
    glow(-0.05f, 0.48f, 0.70f, 0.38f, Color(0xBFFFC4A0))
}
