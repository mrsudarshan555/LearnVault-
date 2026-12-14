package app.learnvault.ui.theme

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.learnvault.R

/**
 * Theme choice (System / Light / Dark). It is stored in the SAME native preference the old app used
 * ("lv_native" / "bar_theme"), so the choice the learner already made carries over.
 */
object ThemeState {
    var mode: String by mutableStateOf("system")
        private set

    /** Study tools > Phone: AMOLED black (dark mode only) and Large text. Read from the same P8 data the old page used. */
    var amoled: Boolean by mutableStateOf(false)
        private set
    var large: Boolean by mutableStateOf(false)
        private set

    fun setFlags(a: Boolean, l: Boolean) { amoled = a; large = l }

    fun load(ctx: Context) {
        try { val p8 = app.learnvault.data.P8Store.read(ctx.applicationContext); amoled = p8.optBoolean("amoled"); large = p8.optBoolean("large") } catch (e: Throwable) { }
        val v = ctx.applicationContext.getSharedPreferences("lv_native", Context.MODE_PRIVATE).getString("bar_theme", "system")
        mode = if (v == "dark" || v == "light") v else "system"
    }

    fun set(ctx: Context, m: String) {
        val v = if (m == "dark" || m == "light") m else "system"
        ctx.applicationContext.getSharedPreferences("lv_native", Context.MODE_PRIVATE).edit().putString("bar_theme", v).apply()
        mode = v
    }
}

object LvFonts {
    val sans: FontFamily = FontFamily(
        Font(R.font.inter_regular, FontWeight.Normal),
        Font(R.font.inter_medium, FontWeight.Medium),
        Font(R.font.inter_semibold, FontWeight.SemiBold)
    )
    // The old page asked Google Fonts for Instrument Serif and fell back to Georgia/serif. There is no bundled copy of it,
    // so the bundled Noto Serif (also used for the PDFs) stands in. See BUILD_NOTES.md.
    private val noto: FontFamily = FontFamily(Font(R.font.noto_serif_regular, FontWeight.Normal))

    /** Instrument Serif (the heading/name font of the old page) when assets/fonts/InstrumentSerif-Regular.ttf is present, else Noto Serif. */
    var serif: FontFamily by mutableStateOf(noto)
        private set

    fun init(ctx: Context) {
        try {
            val am = ctx.applicationContext.assets
            if (am.list("fonts")?.contains("InstrumentSerif-Regular.ttf") == true) {
                serif = FontFamily(Font("fonts/InstrumentSerif-Regular.ttf", am, FontWeight.Normal))
            }
        } catch (e: Throwable) { }
    }
}

object LvType {
    val body: TextStyle = TextStyle(fontFamily = LvFonts.sans, fontSize = 14.sp, fontWeight = FontWeight.Normal)
    val label: TextStyle = TextStyle(fontFamily = LvFonts.sans, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    val strong: TextStyle = TextStyle(fontFamily = LvFonts.sans, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    val small: TextStyle = TextStyle(fontFamily = LvFonts.sans, fontSize = 12.sp, fontWeight = FontWeight.Normal)
    val title: TextStyle get() = TextStyle(fontFamily = LvFonts.serif, fontSize = 30.sp, fontWeight = FontWeight.Normal)
}

private val LocalLvColors = staticCompositionLocalOf<LvColors> { LvLightColors }

object LvTheme {
    val colors: LvColors
        @Composable
        @ReadOnlyComposable
        get() = LocalLvColors.current
}

@Composable
fun LvTheme(content: @Composable () -> Unit) {
    val fctx = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.LaunchedEffect(Unit) { LvFonts.init(fctx) }
    val mode = ThemeState.mode
    val dark = when (mode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    CompositionLocalProvider(LocalLvColors provides (if (dark) (if (ThemeState.amoled) LvAmoledColors else LvDarkColors) else LvLightColors)) {
        content()
    }
}
