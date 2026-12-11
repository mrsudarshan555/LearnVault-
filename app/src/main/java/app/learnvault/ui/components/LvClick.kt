package app.learnvault.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

/** Tap with the small "press" scale the old buttons had. No ripple (the old UI has none). */
@Composable
fun Modifier.lvClick(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val src: MutableInteractionSource = remember { MutableInteractionSource() }
    val pressed: Boolean by src.collectIsPressedAsState()
    val s: Float by animateFloatAsState(targetValue = if (pressed) 0.94f else 1f, animationSpec = tween(durationMillis = 90), label = "press")
    return this
        .graphicsLayer { scaleX = s; scaleY = s }
        .clickable(interactionSource = src, indication = null, enabled = enabled, onClick = onClick)
}
