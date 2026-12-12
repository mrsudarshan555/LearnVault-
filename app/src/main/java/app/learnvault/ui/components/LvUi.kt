package app.learnvault.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.learnvault.R
import app.learnvault.Shots
import app.learnvault.ui.icons.LvIcon
import app.learnvault.ui.theme.LvFonts
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType
import coil.compose.AsyncImage
import coil.request.ImageRequest
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** One scrolling screen: .screen padding 16 20 150. */
@Composable
fun LvScreen(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 150.dp),
        content = content
    )
}

@Composable
fun LvCard(
    modifier: Modifier = Modifier,
    padding: Dp = 18.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = LvTheme.colors
    val shape = RoundedCornerShape(26.dp)
    var m = modifier
        .shadow(elevation = 10.dp, shape = shape, ambientColor = Color(0x0F000000), spotColor = Color(0x0F000000))
        .background(c.card, shape)
        .border(1.dp, c.line, shape)
    if (onClick != null) m = m.lvClick(onClick = onClick)
    Column(modifier = m.padding(padding), content = content)
}

@Composable
fun LvCircleButton(
    icon: String,
    onClick: () -> Unit,
    size: Dp = 40.dp,
    tint: Color = LvTheme.colors.ink,
    bg: Color = LvTheme.colors.chip,
    border: Boolean = true,
    description: String? = null
) {
    val c = LvTheme.colors
    val shape = RoundedCornerShape(percent = 50)
    Box(
        modifier = Modifier
            .size(size)
            .lvClick(onClick = onClick)
            .shadow(3.dp, shape, ambientColor = Color(0x0C000000), spotColor = Color(0x0C000000))
            .background(bg, shape)
            .then(if (border) Modifier.border(1.dp, c.line, shape) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        LvIcon(icon, size = size * 0.45f, tint = tint, contentDescription = description)
    }
}

@Composable
fun LvTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    serif: Boolean = false,
    titleSize: Int = 30,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val c = LvTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (onBack != null) {
            LvCircleButton("back", onBack, description = "Back")
            Spacer(Modifier.width(2.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            BasicText(
                title,
                style = (if (serif) TextStyle(fontFamily = LvFonts.serif, fontSize = titleSize.sp) else LvType.strong.copy(fontSize = titleSize.sp))
                    .copy(color = c.ink)
            )
            if (subtitle != null && subtitle.isNotBlank()) {
                BasicText(subtitle, style = LvType.small.copy(color = c.grey))
            }
        }
        actions()
    }
}

@Composable
fun LvHeaderButton(icon: String, onClick: () -> Unit, description: String? = null) {
    LvCircleButton(icon, onClick, size = 40.dp, description = description)
}

@Composable
fun LvChip(
    text: String,
    onClick: (() -> Unit)? = null,
    on: Boolean = false,
    dot: Color? = null,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val c = LvTheme.colors
    val shape = RoundedCornerShape(percent = 50)
    var m = modifier
        .height(36.dp)
        .shadow(4.dp, shape, ambientColor = Color(0x0D000000), spotColor = Color(0x0D000000))
        .clip(shape)
        .background(if (on) c.ink else c.chip, shape)
        .border(1.dp, if (on) Color.Transparent else c.line, shape)
    if (onClick != null) m = m.lvClick(enabled = enabled, onClick = onClick)
    Row(
        modifier = m.padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (dot != null) {
            Box(Modifier.size(8.dp).background(dot, RoundedCornerShape(percent = 50)))
        }
        BasicText(
            text,
            style = LvType.label.copy(fontSize = 13.sp, color = if (on) c.base else c.ink),
            maxLines = 1
        )
    }
}

@Composable
fun LvPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    secondary: Boolean = false,
    icon: String? = null
) {
    val c = LvTheme.colors
    val shape = RoundedCornerShape(percent = 50)
    val bg = if (secondary) c.chip else c.pill
    val fg = if (secondary) c.ink else c.pillText
    Row(
        modifier = modifier
            .height(56.dp)
            .lvClick(enabled = enabled, onClick = onClick)
            .shadow(if (secondary) 0.dp else 8.dp, shape, ambientColor = Color(0x2E000000), spotColor = Color(0x2E000000))
            .background(if (enabled) bg else bg.copy(alpha = 0.5f), shape)
            .border(1.dp, if (secondary) c.line else Color.Transparent, shape)
            .padding(horizontal = 28.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            LvIcon(icon, size = 18.dp, tint = fg)
            Spacer(Modifier.width(8.dp))
        }
        BasicText(text, style = LvType.label.copy(fontSize = 16.sp, color = fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun LvInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "",
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minHeight: Dp = 50.dp,
    maxLines: Int = if (singleLine) 1 else 30,
    style: TextStyle = LvType.body.copy(fontSize = 15.sp)
) {
    val c = LvTheme.colors
    val shape = RoundedCornerShape(20.dp)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        textStyle = style.copy(color = c.ink),
        cursorBrush = SolidColor(c.orange),
        singleLine = singleLine,
        maxLines = maxLines,
        decorationBox = { inner ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = minHeight)
                    .background(c.card, shape)
                    .border(1.dp, c.line, shape)
                    .padding(horizontal = 16.dp, vertical = 16.dp)
            ) {
                if (value.isEmpty() && placeholder.isNotEmpty()) {
                    BasicText(placeholder, style = style.copy(color = c.grey))
                }
                inner()
            }
        }
    )
}


@Composable
fun LvLabel(text: String, top: Dp = 16.dp) {
    BasicText(
        text,
        modifier = Modifier.padding(top = top, bottom = 6.dp),
        style = LvType.small.copy(color = LvTheme.colors.grey)
    )
}

@Composable
fun LvSectionTitle(text: String, modifier: Modifier = Modifier) {
    BasicText(
        text,
        modifier = modifier.padding(top = 22.dp, bottom = 10.dp),
        style = TextStyle(fontFamily = LvFonts.serif, fontSize = 20.sp, color = LvTheme.colors.ink)
    )
}

@Composable
fun LvEmpty(text: String) {
    BasicText(
        text,
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        style = LvType.small.copy(color = LvTheme.colors.grey, lineHeight = 18.sp)
    )
}

@Composable
fun LvDivider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(LvTheme.colors.line))
}

/** Colored platform square/letter badge of vthumb()/platIcon(). */
fun platformColor(platform: String?): Color {
    val p = (platform ?: "").lowercase()
    return when {
        p.contains("youtube") -> Color(0xFFFF0033)
        p.contains("instagram") -> Color(0xFFE1306C)
        p.contains("facebook") -> Color(0xFF1877F2)
        p.contains("tiktok") -> Color(0xFF111111)
        p.contains("snapchat") -> Color(0xFFFFFC00)
        p.contains("x") || p.contains("twitter") -> Color(0xFF111111)
        p.contains("linkedin") -> Color(0xFF0A66C2)
        p.contains("whatsapp") -> Color(0xFF25D366)
        p.contains("phone audio") -> Color(0xFF8F6BD1)
        p.contains("text") -> Color(0xFF7A6F68)
        else -> Color(0xFF9A8F86)
    }
}

@Composable
fun LvThumb(item: JSONObject, width: Dp = 64.dp, height: Dp = 48.dp) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val raw = item.optString("thumb")
    val model: Any? = when {
        raw.isBlank() -> null
        raw.contains("/shots/") -> {
            val id = raw.substringAfterLast('/').substringBefore('.')
            File(Shots.dir(ctx), "$id.jpg").takeIf { it.exists() }
        }
        raw.startsWith("data:") -> raw
        else -> raw
    }
    val shape = RoundedCornerShape(12.dp)
    Box(modifier = Modifier.width(width).height(height).clip(shape).background(c.tool)) {
        if (model != null) {
            AsyncImage(
                model = ImageRequest.Builder(ctx).data(model).crossfade(true).build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                LvIcon("vid", size = 20.dp, tint = c.grey)
            }
        }
        val p = item.optString("platform")
        if (p.isNotBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(4.dp)
                    .size(18.dp)
                    .background(platformColor(p), RoundedCornerShape(5.dp)),
                contentAlignment = Alignment.Center
            ) {
                BasicText(
                    (p.firstOrNull() ?: '?').uppercase(),
                    style = LvType.strong.copy(fontSize = 10.sp, color = if (platformColor(p) == Color(0xFFFFFC00)) Color(0xFF111111) else Color.White)
                )
            }
        }
    }
}

@Composable
fun LvPlatformIcon(platform: String, size: Dp = 44.dp) {
    val color = platformColor(platform)
    Box(
        modifier = Modifier.size(size).background(color, RoundedCornerShape((size.value * 0.24f).dp)),
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            (platform.firstOrNull() ?: '?').uppercase(),
            style = LvType.strong.copy(fontSize = (size.value * 0.46f).sp, color = if (color == Color(0xFFFFFC00)) Color(0xFF111111) else Color.White)
        )
    }
}

@Composable
fun LvSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val c = LvTheme.colors
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val noInteraction = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.42f))
                .clickable(interactionSource = noInteraction, indication = null) { onDismiss() },
            contentAlignment = Alignment.BottomCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 430.dp)
                    .background(c.base, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .clickable(interactionSource = noInteraction, indication = null) {}
                    .navigationBarsPadding()
                    .padding(16.dp),
                content = content
            )
        }
    }
}

fun toast(ctx: Context, msg: String) {
    try { Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show() } catch (e: Exception) { }
}

fun openUrl(ctx: Context, url: String) {
    try {
        val i = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i)
    } catch (e: Exception) {
        toast(ctx, "Could not open the link")
    }
}

fun human(t: Long): String {
    if (t <= 0L) return ""
    val now = System.currentTimeMillis()
    val m = ((now - t) / 60000L).toInt()
    if (m < 1) return "just now"
    if (m < 60) return m.toString() + (if (m == 1) " minute ago" else " minutes ago")
    val d0 = java.util.Calendar.getInstance()
    d0.set(java.util.Calendar.HOUR_OF_DAY, 0); d0.set(java.util.Calendar.MINUTE, 0)
    d0.set(java.util.Calendar.SECOND, 0); d0.set(java.util.Calendar.MILLISECOND, 0)
    val start = d0.timeInMillis
    val clock = SimpleDateFormat("h:mm a", Locale.US).format(Date(t))
    if (t >= start) return "Today, $clock"
    if (t >= start - 86400000L) return "Yesterday, $clock"
    return SimpleDateFormat("d MMM, h:mm a", Locale.ENGLISH).format(Date(t))
}

fun dayLabel(t: Long): String {
    val d = java.util.Calendar.getInstance().apply { timeInMillis = t; set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0) }
    val n = java.util.Calendar.getInstance().apply { set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0) }
    val k = Math.round((n.timeInMillis - d.timeInMillis) / 86400000.0).toInt()
    return when (k) {
        0 -> "Today"
        1 -> "Yesterday"
        else -> SimpleDateFormat("d MMMM yyyy", Locale.ENGLISH).format(Date(t))
    }
}

fun kindLabel(item: JSONObject): String {
    if (item.optString("platform") == "Text") return "Note"
    return when (item.optInt("kind", 0)) {
        1 -> "Reel"
        2 -> "Short"
        else -> "Video"
    }
}

fun ratingColor(index: Int): Color = when (index) {
    0 -> Color(0xFF2E9E5B)
    2 -> Color(0xFFE5484D)
    else -> Color(0xFFF2B705)
}

fun ratingLabel(index: Int): String = when (index) {
    0 -> "Good"
    2 -> "Useless"
    else -> "Medium"
}

fun stripTags(s: String): String = s.replace(Regex("<[^>]+>"), "")

@Composable
fun LvLinkRow(text: String, onClick: () -> Unit) {
    BasicText(
        text,
        modifier = Modifier.fillMaxWidth().lvClick(onClick = onClick).padding(vertical = 10.dp),
        style = LvType.label.copy(fontSize = 13.sp, color = LvTheme.colors.ink)
    )
}

@Composable
fun LvSwitch(on: Boolean, onChange: (Boolean) -> Unit) {
    val c = LvTheme.colors
    val shape = RoundedCornerShape(percent = 50)
    Box(
        modifier = Modifier
            .size(width = 44.dp, height = 26.dp)
            .clip(shape)
            .background(if (on) c.orange else c.bar, shape)
            .lvClick(onClick = { onChange(!on) }),
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .padding(3.dp)
                .size(20.dp)
                .shadow(1.dp, RoundedCornerShape(percent = 50))
                .background(Color.White, RoundedCornerShape(percent = 50))
        )
    }
}
