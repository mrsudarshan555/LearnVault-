package app.learnvault.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Every colour of the app, taken 1:1 from the CSS variables in the old index.html (:root and :root[data-theme="dark"]).
 * Screens must NEVER hard-code a colour: always read them from LvTheme.colors.
 */
@Immutable
class LvColors(
    val dark: Boolean,
    val base: Color,      // --base
    val card: Color,      // --card
    val ink: Color,       // --ink
    val grey: Color,      // --grey
    val soft: Color,      // --soft
    val line: Color,      // --line
    val ddbg: Color,      // --ddbg
    val chip: Color,      // --chip
    val bar: Color,       // --bar
    val tool: Color,      // --tool
    val pill: Color,      // --pill
    val pillText: Color,  // --pilltext
    val dotline: Color,   // --dotline
    val gs: Color,        // --gs  (good soft)
    val ms: Color,        // --ms  (medium soft)
    val us: Color,        // --us  (useless soft)
    val orange: Color,    // --orange
    val peach: Color,     // --peach
    val peachd: Color,    // --peachd
    val sky: Color,       // --sky
    val good: Color,      // --good
    val medium: Color,    // --medium
    val useless: Color    // --useless
)

val LvLightColors: LvColors = LvColors(
    dark = false,
    base = Color(0xFFF7F6F4),
    card = Color(0xF0FFFFFF),        // rgba(255,255,255,.94)
    ink = Color(0xFF111111),
    grey = Color(0xFF7D7D7D),
    soft = Color(0xFF9A9A9A),
    line = Color(0x12000000),        // rgba(0,0,0,.07)
    ddbg = Color(0xFFFFFFFF),
    chip = Color(0xFFFFFFFF),
    bar = Color(0xFFEFEDEB),
    tool = Color(0xFFF2F1F0),
    pill = Color(0xFF111111),
    pillText = Color(0xFFFFFFFF),
    dotline = Color(0xFFD0CCC8),
    gs = Color(0xFF86D0A0),
    ms = Color(0xFFF5D77A),
    us = Color(0xFFF29FA3),
    orange = Color(0xFFFF7A1A),
    peach = Color(0xFFFFD9C0),
    peachd = Color(0xFFFFB27A),
    sky = Color(0xFFDCEBFA),
    good = Color(0xFF2E9E5B),
    medium = Color(0xFFF2B705),
    useless = Color(0xFFE5484D)
)

val LvDarkColors: LvColors = LvColors(
    dark = true,
    base = Color(0xFF12110F),
    card = Color(0xF51C1A17),        // rgba(28,26,23,.96)
    ink = Color(0xFFF4F1EB),
    grey = Color(0xFFABA49A),
    soft = Color(0xFF8E877D),
    line = Color(0x1FFFFFFF),        // rgba(255,255,255,.12)
    ddbg = Color(0xFF24211D),
    chip = Color(0xFF211F1C),
    bar = Color(0xFF2D2A26),
    tool = Color(0xFF211F1C),
    pill = Color(0xFFF4F1EB),
    pillText = Color(0xFF12110F),
    dotline = Color(0xFF3B3732),
    gs = Color(0xFF5EAD7C),
    ms = Color(0xFFD4B25C),
    us = Color(0xFFD9797D),
    // these seven are not redefined in the dark block of the CSS, so they stay the same as in light
    orange = Color(0xFFFF7A1A),
    peach = Color(0xFFFFD9C0),
    peachd = Color(0xFFFFB27A),
    sky = Color(0xFFDCEBFA),
    good = Color(0xFF2E9E5B),
    medium = Color(0xFFF2B705),
    useless = Color(0xFFE5484D)
)
