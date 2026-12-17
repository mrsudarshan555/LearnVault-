package app.learnvault.ui.components

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogWindowProvider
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
    size: Dp = 44.dp,                       // .circle { width:44px;height:44px }
    tint: Color = LvTheme.colors.ink,
    bg: Color = LvTheme.colors.chip,
    border: Boolean = false,                // the old .circle has no border, only a soft shadow (0 6px 18px .07)
    description: String? = null
) {
    val c = LvTheme.colors
    val shape = RoundedCornerShape(percent = 50)
    Box(
        modifier = Modifier
            .size(size)
            .lvClick(onClick = onClick)
            .shadow(6.dp, shape, ambientColor = Color(0x12000000), spotColor = Color(0x12000000))
            .background(bg, shape)
            .then(if (border) Modifier.border(1.dp, c.line, shape) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        LvIcon(icon, size = if (size >= 44.dp) 20.dp else size * 0.45f, tint = tint, contentDescription = description)
    }
}

@Composable
fun LvTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    serif: Boolean = false,
    titleSize: Int = 28,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val c = LvTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = if (onBack != null) 20.dp else 6.dp),   // page header: margin-bottom 20; tab header (hdr): 6
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (onBack != null) {
            LvCircleButton("back", onBack, description = "Back")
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
    LvCircleButton(icon, onClick, size = 44.dp, description = description)
}

@Composable
fun LvChip(
    text: String,
    onClick: (() -> Unit)? = null,
    on: Boolean = false,
    dot: Color? = null,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    textColor: Color? = null
) {
    val c = LvTheme.colors
    val shape = RoundedCornerShape(percent = 50)
    var m = modifier
        .height(34.dp)                      // padding 9px + line-height 1.25 * 13px
        .shadow(4.dp, shape, ambientColor = Color(0x0D000000), spotColor = Color(0x0D000000))   // 0 4px 14px .05
        .clip(shape)
        .background(if (on) c.pill else c.chip, shape)   // .chip.dk.on = pill / pilltext, no border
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
            style = LvType.label.copy(fontSize = 13.sp, color = textColor ?: (if (on) c.pillText else c.ink)),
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
    style: TextStyle = LvType.body.copy(fontSize = 15.sp),
    number: Boolean = false,
    leadingIcon: String? = null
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
        keyboardOptions = if (number) androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal) else androidx.compose.foundation.text.KeyboardOptions.Default,
        decorationBox = { inner ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = minHeight)
                    .background(c.card, shape)
                    .border(1.dp, c.line, shape)
                    .padding(horizontal = 16.dp, vertical = 16.dp)
            ) {
                if (leadingIcon == null) {
                    if (value.isEmpty() && placeholder.isNotEmpty()) {
                        BasicText(placeholder, style = style.copy(color = c.grey))
                    }
                    inner()
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        LvIcon(leadingIcon, size = 18.dp, tint = c.grey, contentDescription = null)
                        Box(Modifier.weight(1f)) {
                            if (value.isEmpty() && placeholder.isNotEmpty()) {
                                BasicText(placeholder, style = style.copy(color = c.grey))
                            }
                            inner()
                        }
                    }
                }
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
fun LvThumb(item: JSONObject, width: Dp? = null, height: Dp? = null) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val raw = item.optString("thumb")
    val shot = raw.contains("/shots/")
    val w = width ?: (if (shot) 58.dp else 44.dp)
    val h = height ?: (if (shot) 78.dp else 44.dp)
    val model: Any? = when {
        raw.isBlank() -> Regex("(?:youtu\\.be/|[?&]v=|/shorts/|/live/)([A-Za-z0-9_-]{11})").find(item.optString("url"))
            ?.let { "https://i.ytimg.com/vi/" + it.groupValues[1] + "/hqdefault.jpg" }
        shot -> {
            val id = raw.substringAfterLast('/').substringBefore('.')
            File(Shots.dir(ctx), "$id.jpg").takeIf { it.exists() }
        }
        else -> raw
    }
    val kind = item.optInt("kind", 0).coerceIn(0, 2)
    val kindIcon = listOf("vid", "reel", "short")[kind]
    val shape = RoundedCornerShape(12.dp)
    val pl = item.optString("platform").lowercase()
    val brand: Color? = when {
        pl.contains("youtube") -> Color(0xFFFF0033)
        pl.contains("instagram") -> Color(0xFFE1306C)
        pl.contains("facebook") -> Color(0xFF1877F2)
        else -> null
    }
    Box(modifier = Modifier.size(w, h)) {
        Box(modifier = Modifier.matchParentSize().clip(shape).background(c.bar)) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LvIcon(kindIcon, size = 18.dp, tint = c.grey) }
            if (model != null) {
                AsyncImage(
                    model = ImageRequest.Builder(ctx).data(model).crossfade(true).build(),
                    contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
                )
            }
        }
        if (brand != null) {
            Box(
                modifier = Modifier.align(Alignment.BottomEnd).offset(4.dp, 4.dp).size(18.dp)
                    .background(brand, RoundedCornerShape(percent = 50)).border(2.dp, c.card, RoundedCornerShape(percent = 50)),
                contentAlignment = Alignment.Center
            ) { LvIcon(kindIcon, size = 9.dp, tint = Color.White) }
        }
    }
}

private val BRAND: Map<String, Pair<Color, Color>> = mapOf(
    "youtube" to (Color(0xFFFF0000) to Color.White), "instagram" to (Color(0xFFE1306C) to Color.White),
    "facebook" to (Color(0xFF1877F2) to Color.White), "tiktok" to (Color(0xFF111111) to Color.White),
    "snapchat" to (Color(0xFFFFFC00) to Color(0xFF111111)), "x" to (Color(0xFF111111) to Color.White),
    "twitter" to (Color(0xFF111111) to Color.White), "linkedin" to (Color(0xFF0A66C2) to Color.White),
    "whatsapp" to (Color(0xFF25D366) to Color.White), "moj" to (Color(0xFFFF4B4B) to Color.White),
    "josh" to (Color(0xFFF5A623) to Color.White), "sharechat" to (Color(0xFFF26B26) to Color.White),
    "phone audio" to (Color(0xFF8F6BD1) to Color.White), "text" to (Color(0xFF7A6F68) to Color.White)
)

/** platIcon(): the icon of the installed app when there is one (names match like the old page), else the brand colour tile with the first letter. */
private object AppIconLookup {
    private var at = 0L
    private var apps: List<Pair<String, String>> = emptyList()      // (lower-case app name, package)
    private val bmps = HashMap<String, androidx.compose.ui.graphics.ImageBitmap?>()

    @Synchronized
    fun find(ctx: Context, platform: String): androidx.compose.ui.graphics.ImageBitmap? {
        val k = platform.lowercase()
        val now = System.currentTimeMillis()
        if (now - at > 60000L) {
            at = now
            val out = ArrayList<Pair<String, String>>()
            try {
                val arr = app.learnvault.AppLock.installed(ctx.applicationContext)
                for (i in 0 until arr.length()) { val o = arr.getJSONObject(i); out.add(o.optString("n").lowercase() to o.optString("p")) }
            } catch (e: Throwable) { }
            apps = out
        }
        var pkg: String? = null
        for (a in apps) {
            if (a.first.isNotEmpty() && (a.first == k || (k.length > 2 && a.first.startsWith(k)))) { pkg = a.second; break }
        }
        if (pkg == null) return null
        if (bmps.containsKey(pkg)) return bmps[pkg]
        val bm = try {
            val d = ctx.packageManager.getApplicationIcon(pkg)
            val b = android.graphics.Bitmap.createBitmap(88, 88, android.graphics.Bitmap.Config.ARGB_8888)
            d.setBounds(0, 0, 88, 88)
            d.draw(android.graphics.Canvas(b))
            b.asImageBitmap()
        } catch (e: Throwable) { null }
        bmps[pkg] = bm
        return bm
    }
}

private val ICON_CACHE = java.util.concurrent.ConcurrentHashMap<String, androidx.compose.ui.graphics.ImageBitmap>()
private val ICON_MISS = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

@Composable
fun LvPlatformIcon(platform: String, size: Dp = 44.dp) {
    val ctx = LocalContext.current
    var missed by remember(platform) { mutableStateOf(ICON_MISS.contains(platform)) }
    val icon by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(ICON_CACHE[platform], platform) {
        if (value == null && !ICON_MISS.contains(platform)) {
            val f = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { AppIconLookup.find(ctx, platform) }
            if (f != null) { ICON_CACHE[platform] = f; value = f } else { ICON_MISS.add(platform); missed = true }
        }
    }
    val settled = icon != null || missed
    val shape = RoundedCornerShape((size.value * 0.24f).dp)
    val ic = icon
    if (ic != null) {
        androidx.compose.foundation.Image(bitmap = ic, contentDescription = null, modifier = Modifier.size(size).clip(shape))
        return
    }
    val k = platform.lowercase()
    val brand: Pair<Color, Color> = BRAND[k] ?: run {
        var hue = 0
        for (ch in k) hue = (hue * 31 + ch.code) % 360
        Color.hsl(hue.toFloat(), 0.55f, 0.48f) to Color.White
    }
    if (!settled) {
        // the icon is still being looked up: draw a calm empty tile, never the letter, so there is no flash of "Y"
        Box(modifier = Modifier.size(size).background(brand.first.copy(alpha = 0.18f), shape))
        return
    }
    Box(modifier = Modifier.size(size).background(brand.first, shape), contentAlignment = Alignment.Center) {
        BasicText(
            (platform.firstOrNull() ?: '?').uppercase(),
            style = LvType.strong.copy(fontSize = (size.value * 0.46f).sp, fontWeight = FontWeight.Bold, color = brand.second)
        )
    }
}

@Composable
fun LvSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val c = LvTheme.colors
    LvBlurWhile(true)
    val host = LocalView.current.rootView   // the activity's full screen, read outside the dialog
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val inner = LocalView.current
        val window = (inner.parent as? DialogWindowProvider)?.window
        SideEffect {
            window?.let {
                it.setDimAmount(0f)
                lvFullWindow(it, inner, host)
                it.statusBarColor = android.graphics.Color.TRANSPARENT
                it.navigationBarColor = android.graphics.Color.TRANSPARENT
                if (android.os.Build.VERSION.SDK_INT >= 29) {
                    it.isStatusBarContrastEnforced = false
                    it.isNavigationBarContrastEnforced = false
                }
            }
        }
        val noInteraction = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.22f))
                .clickable(interactionSource = noInteraction, indication = null) { onDismiss() },
            contentAlignment = Alignment.BottomCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 430.dp)
                    .background(c.card, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .border(1.dp, c.line, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .clickable(interactionSource = noInteraction, indication = null) {}
                    .navigationBarsPadding()
                    .padding(16.dp),
                content = content
            )
        }
    }
}

/** Stretches a dialog AND the content inside it to the whole screen. Compose otherwise measures the content without the system
 *  bars and centres it, which leaves an equal strip at the top and at the bottom. */
fun lvFullWindow(w: android.view.Window, content: android.view.View, host: android.view.View) {
    if (host.width <= 0 || host.height <= 0) return
    w.setLayout(host.width, host.height)
    (content.parent as? android.view.View)?.let { box ->
        val lp = box.layoutParams ?: return@let
        if (lp.width != host.width || lp.height != host.height) { lp.width = host.width; lp.height = host.height; box.layoutParams = lp }
    }
    if (android.os.Build.VERSION.SDK_INT >= 28) {
        val at = w.attributes
        at.layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        w.attributes = at
    }
}

/** A full page over the app, with a back button. The phone's back button closes it too. */
@Composable
fun LvFullPage(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val c = LvTheme.colors
    val host = LocalView.current.rootView
    Dialog(onDismissRequest = onBack, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val inner = LocalView.current
        val window = (inner.parent as? DialogWindowProvider)?.window
        SideEffect {
            window?.let {
                it.setDimAmount(0f)
                lvFullWindow(it, inner, host)
                it.statusBarColor = android.graphics.Color.TRANSPARENT
                it.navigationBarColor = android.graphics.Color.TRANSPARENT
                androidx.core.view.WindowCompat.getInsetsController(it, it.decorView).apply {
                    isAppearanceLightStatusBars = !c.dark
                    isAppearanceLightNavigationBars = !c.dark
                }
            }
        }
        Column(Modifier.fillMaxSize().background(c.card).statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp)) {
            Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(c.chip).border(1.dp, c.line, CircleShape).clickable { onBack() },
                    contentAlignment = Alignment.Center
                ) { BasicText("\u2190", style = LvType.title.copy(fontSize = 20.sp, color = c.ink)) }
                Spacer(Modifier.width(12.dp))
                BasicText(title, style = LvType.title.copy(fontSize = 22.sp, color = c.ink))
            }
            content()
        }
    }
}

/** The old #toast: a pill (bg --pill, text --pilltext, 13px, padding 10/18) above the bottom bar, fades in 250 ms. Shown by LvToastHost (in LvApp). */
object ToastState {
    var msg: String by androidx.compose.runtime.mutableStateOf("")
    var stamp: Long by androidx.compose.runtime.mutableStateOf(0L)
}

fun toast(ctx: Context, msg: String) {
    if (msg.isBlank()) return
    ToastState.msg = msg
    ToastState.stamp = System.nanoTime()
}

@Composable
fun LvToastHost(modifier: Modifier = Modifier) {
    val c = LvTheme.colors
    val stamp = ToastState.stamp
    var visible by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(stamp) {
        if (stamp == 0L) return@LaunchedEffect
        visible = true
        kotlinx.coroutines.delay(2200)
        visible = false
    }
    val a by androidx.compose.animation.core.animateFloatAsState(if (visible) 1f else 0f, androidx.compose.animation.core.tween(250), label = "toast")
    if (a > 0.01f) {
        Box(modifier.fillMaxWidth().padding(bottom = 110.dp), contentAlignment = Alignment.BottomCenter) {
            Box(
                Modifier.graphicsLayer { alpha = a; translationY = (1f - a) * 20.dp.toPx() }
                    .background(c.pill, RoundedCornerShape(percent = 50)).padding(horizontal = 18.dp, vertical = 10.dp)
            ) { BasicText(ToastState.msg, style = LvType.body.copy(fontSize = 13.sp, color = c.pillText)) }
        }
    }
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
