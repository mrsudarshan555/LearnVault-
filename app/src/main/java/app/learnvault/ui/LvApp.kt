package app.learnvault.ui

import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.clickable
import app.learnvault.LvPolicy
import app.learnvault.ui.screens.PolicyChangedScreen
import app.learnvault.ui.components.LvBlur

import app.learnvault.ui.components.lvLightBackdrop

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloatAsState

import androidx.compose.runtime.setValue

import androidx.compose.runtime.remember

import androidx.compose.runtime.mutableStateOf

import androidx.compose.runtime.LaunchedEffect

import androidx.compose.ui.draw.blur

import androidx.compose.ui.graphics.Color

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.learnvault.data.Repo
import app.learnvault.ui.components.BottomNav
import app.learnvault.ui.screens.AlarmPermScreen
import app.learnvault.ui.screens.AlarmFormScreen
import app.learnvault.ui.screens.AlarmsScreen
import app.learnvault.ui.screens.AppLockScreen
import app.learnvault.ui.screens.AskAtScreen
import app.learnvault.ui.screens.AskScreen
import app.learnvault.ui.screens.ReportsScreen
import app.learnvault.ui.screens.AchievementsScreen
import app.learnvault.ui.screens.BedtimeScreen
import app.learnvault.ui.screens.CanvasScreen
import app.learnvault.ui.screens.ChatSearchScreen
import app.learnvault.ui.screens.CommunityScreen
import app.learnvault.ui.screens.ConnectorsScreen
import app.learnvault.ui.screens.DoubtsScreen
import app.learnvault.ui.screens.DsumScreen
import app.learnvault.ui.screens.ExamScreen
import app.learnvault.ui.screens.FlashcardsScreen
import app.learnvault.ui.screens.ExtraScreen
import app.learnvault.ui.screens.FocusScreen
import app.learnvault.ui.screens.GlossaryScreen
import app.learnvault.ui.screens.HabitsScreen
import app.learnvault.ui.screens.HelpScreen
import app.learnvault.ui.screens.AboutScreen
import app.learnvault.ui.screens.HeatmapScreen
import app.learnvault.ui.screens.HighlightsScreen
import app.learnvault.ui.screens.InsightsScreen
import app.learnvault.ui.screens.LegalScreen
import app.learnvault.ui.screens.MemoryScreen
import app.learnvault.ui.screens.MindMapScreen
import app.learnvault.ui.screens.P8LibraryScreen
import app.learnvault.ui.screens.P8SettingsScreen
import app.learnvault.ui.screens.PlanFormScreen
import app.learnvault.ui.screens.PlanScreen
import app.learnvault.ui.screens.PremiumScreen
import app.learnvault.ui.screens.ProfileScreen
import app.learnvault.ui.screens.ProgressScreen
import app.learnvault.ui.screens.ProjectScreen
import app.learnvault.ui.screens.PromptsScreen
import app.learnvault.ui.screens.ReelCounterScreen
import app.learnvault.ui.screens.LockScreen
import app.learnvault.ui.screens.RepScreen
import app.learnvault.ui.screens.RlogScreen
import app.learnvault.ui.screens.SettingsScreen
import app.learnvault.ui.screens.SrcAppsScreen
import app.learnvault.ui.screens.StudyHubScreen
import app.learnvault.ui.screens.TimelineScreen
import app.learnvault.ui.screens.ToolsScreen
import app.learnvault.ui.screens.StudyToolsScreen
import app.learnvault.ui.screens.AllNotesScreen
import app.learnvault.ui.screens.AppfScreen
import app.learnvault.ui.screens.HomeScreen
import app.learnvault.ui.screens.ItemScreen
import app.learnvault.ui.screens.LibraryScreen
import app.learnvault.ui.screens.NoteScreen
import app.learnvault.ui.screens.OnboardingScreen
import app.learnvault.ui.screens.PageStub
import app.learnvault.ui.screens.PdfScreen
import app.learnvault.ui.screens.RevSessionScreen
import app.learnvault.ui.screens.ReviseScreen
import app.learnvault.ui.screens.TabStub
import app.learnvault.ui.screens.TopicsScreen
import app.learnvault.ui.screens.TranscriptScreen
import app.learnvault.ui.screens.VidsScreen
import app.learnvault.ui.theme.LvTheme

private fun findActivity(ctx: Context): Activity? {
    var c: Context? = ctx
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

private fun openTab(nav: NavHostController, route: String) {
    nav.navigate(route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
fun LvApp() {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val view = LocalView.current
    // status/navigation bar icons follow the theme (dark icons on the light base, light icons on the dark base)
    SideEffect {
        val w = findActivity(ctx)?.window
        if (w != null) {
            val ctl = WindowCompat.getInsetsController(w, view)
            ctl.isAppearanceLightStatusBars = !c.dark
            ctl.isAppearanceLightNavigationBars = !c.dark
        }
    }

    val booted by Repo.state.collectAsState()
    if (!booted.ob) {
        OnboardingScreen(onDone = { })
        return
    }
    var later by remember { mutableStateOf(false) }
    if (booted.acc < LvPolicy.CHANGED_AT && !later) {
        val ink = LvTheme.colors
        androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
            androidx.compose.foundation.layout.Box(Modifier.weight(1f)) { LegalScreen(kind = "privacy", onBack = { later = true }) }
            androidx.compose.foundation.layout.Column(Modifier.fillMaxWidth().background(ink.card).navigationBarsPadding().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                androidx.compose.foundation.text.BasicText("What changed: " + LvPolicy.WHAT, style = app.learnvault.ui.theme.LvType.small.copy(color = ink.grey))
                // never earlier than the change date, so a phone clock that is behind does not ask again
                androidx.compose.foundation.text.BasicText("I agree", style = app.learnvault.ui.theme.LvType.strong.copy(fontSize = 17.sp, color = ink.orange),
                    modifier = Modifier.clickable { Repo.update { it.copy(acc = maxOf(System.currentTimeMillis(), LvPolicy.CHANGED_AT)) } }.padding(14.dp))
            }
        }
        return
    }

    val nav: NavHostController = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route: String? = entry?.destination?.route
    val showNav: Boolean = route != null && TAB_ROUTES.contains(route)

    var askOpen by remember { mutableStateOf(false) }
    var focusOpen by remember { mutableStateOf(false) }
    // v4.145: jobs from the widget / notifications (NativeShellActivity puts them in ScreenState.launch)
    val job = ScreenState.launch
    LaunchedEffect(job) {
        when (job) {
            "ask" -> { ScreenState.launch = ""; askOpen = true }
            "notes" -> { ScreenState.launch = ""; openTab(nav, Routes.LIBRARY) }
            "focus", "focusgo" -> { ScreenState.launch = ""; focusOpen = true }
            "dsum" -> { ScreenState.launch = ""; nav.navigate(Routes.page("dsum")) }
            "link", "share" -> { openTab(nav, Routes.HOME) }   // HomeScreen opens the sheet and clears the job
        }
    }   // the Focus sheet opens over the page you are on (like the html #fs), not as a page of its own
    val blurDp by animateDpAsState(if (LvBlur.count > 0) 12.dp else 0.dp, label = "pageBlur")
    val pageAlpha by animateFloatAsState(if (askOpen) 0.45f else 1f, label = "pageAlpha")   // old #screens.blur{opacity:.45}
    Box(modifier = Modifier.fillMaxSize().then(if (c.dark) Modifier.background(Color.Black) else Modifier.lvLightBackdrop()), contentAlignment = Alignment.TopCenter) {
        // the old page is a single column, max 430 px wide
        Box(modifier = Modifier.fillMaxHeight().fillMaxWidth().widthIn(max = 430.dp).graphicsLayer { alpha = pageAlpha }.blur(blurDp)) {
            NavHost(
                navController = nav,
                startDestination = Routes.HOME,
                modifier = Modifier.fillMaxSize().statusBarsPadding()
            ) {
                composable(Routes.HOME) {
                    HomeScreen(
                        onTab = { r -> openTab(nav, r) },
                        onPage = { name -> nav.navigate(Routes.page(name)) },
                        onSettings = { openTab(nav, Routes.SETTINGS) }
                    )
                }
                composable(Routes.LIBRARY) {
                    LibraryScreen(
                        onPage = { name -> nav.navigate(Routes.page(name)) },
                        onSettings = { openTab(nav, Routes.SETTINGS) }
                    )
                }
                composable(Routes.REVISE) {
                    ReviseScreen(
                        onPage = { name -> nav.navigate(Routes.page(name)) },
                        onSettings = { openTab(nav, Routes.SETTINGS) }
                    )
                }
                composable(Routes.COMMUNITY) { CommunityScreen(onPage = { name -> nav.navigate(Routes.page(name)) }) }
                composable(Routes.SETTINGS) { SettingsScreen(onPage = { name -> nav.navigate(Routes.page(name)) }) }
                composable(
                    route = Routes.PAGE,
                    arguments = listOf(navArgument("name") { type = NavType.StringType })
                ) { e ->
                    val name: String = e.arguments?.getString("name") ?: ""
                    val onBack: () -> Unit = { nav.popBackStack() }
                    val onPage: (String) -> Unit = { p -> nav.navigate(Routes.page(p)) }
                    when (name) {
                        "item" -> ItemScreen(onPage = onPage, onBack = onBack)
                        "note" -> NoteScreen(onBack = onBack, onPage = onPage, onRevise = { openTab(nav, Routes.REVISE) })
                        "pdf" -> PdfScreen(onBack = onBack, onPage = onPage)
                        "allnotes" -> AllNotesScreen(onPage = onPage, onBack = onBack)
                        "topics" -> TopicsScreen(onPage = onPage, onBack = onBack)
                        "vids" -> VidsScreen(onPage = onPage, onBack = onBack)
                        "appf" -> AppfScreen(onPage = onPage, onBack = onBack)
                        "rev" -> RevSessionScreen(onBack = onBack)
                        "trp" -> TranscriptScreen(onBack = onBack, onPage = onPage)
                        "ask" -> { LaunchedEffect(Unit) { askOpen = true; nav.popBackStack() } }
                        "p5tools" -> ToolsScreen(onBack = onBack, onPage = onPage)
                        "tools" -> StudyToolsScreen(onBack = onBack)
                        "p5conn", "p5browse", "p5custom" -> ConnectorsScreen(mode = name, onBack = onBack, onPage = onPage)
                        "profile" -> ProfileScreen(onBack = onBack, onPage = onPage)
                        "premium" -> PremiumScreen(onBack = onBack, onPage = onPage)
                        "privacy", "terms" -> LegalScreen(kind = name, onBack = onBack)
                        "srcapps" -> SrcAppsScreen(onBack = onBack)
                        "help" -> HelpScreen(onBack = onBack)
                        "about" -> AboutScreen(onBack = onBack, onPage = onPage)
                        "extra" -> ExtraScreen(onBack = onBack, onPage = onPage)
                        "focus" -> { LaunchedEffect(Unit) { focusOpen = true; nav.popBackStack() } }
                        "alarmform" -> AlarmFormScreen(onBack = onBack)
                        "alarmperm" -> AlarmPermScreen(onBack = onBack)
                        "bedtime" -> BedtimeScreen(onBack = onBack, onPage = onPage)
                        "applock" -> AppLockScreen(onBack = onBack)
                        "lock" -> LockScreen(onBack = onBack, onPage = onPage)
                        "plan" -> PlanScreen(onBack = onBack, onPage = onPage)
                        "planform" -> PlanFormScreen(onBack = onBack)
                        "prog" -> ProgressScreen(onBack = onBack, onPage = onPage)
                        "dsum" -> DsumScreen(onBack = onBack, onPage = onPage)
                        "p8hub" -> StudyHubScreen(onBack = onBack, onPage = onPage)
                        "p8cards" -> FlashcardsScreen(onBack = onBack)
                        "p8exam" -> ExamScreen(onBack = onBack)
                        "p8habits" -> HabitsScreen(onBack = onBack)
                        "p8gloss" -> GlossaryScreen(onBack = onBack)
                        "p8high" -> HighlightsScreen(onBack = onBack)
                        "p8doubts" -> DoubtsScreen(onBack = onBack)
                        "p8prompts" -> PromptsScreen(onBack = onBack)
                        "p8canvas" -> CanvasScreen(onBack = onBack)
                        "p8insight" -> InsightsScreen(onBack = onBack)
                        "p8ach" -> AchievementsScreen(onBack = onBack)
                        "p8heat" -> HeatmapScreen(onBack = onBack)
                        "p8timeline" -> TimelineScreen(onBack = onBack, onPage = onPage)
                        "p8mind" -> MindMapScreen(onBack = onBack)
                        "p8lib" -> P8LibraryScreen(onBack = onBack, onPage = onPage)
                        "p8chatsearch" -> ChatSearchScreen(onBack = onBack)
                        "p8at" -> AskAtScreen(onBack = onBack, onPage = onPage)
                        "p8settings" -> P8SettingsScreen(onBack = onBack)
                        "memory" -> MemoryScreen(onBack = onBack)
                        "project" -> ProjectScreen(onBack = onBack, onPage = onPage)
                        "rep" -> ReportsScreen(onBack = onBack, onPage = onPage)
                        "rlog" -> RlogScreen(onBack = onBack)
                        else -> PageStub(name = name, onBack = onBack)
                    }
                }
            }
            if (showNav && !askOpen) {   // old: #nav gets class "hide" while the sheet is open
                BottomNav(
                    current = route,
                    onTab = { r -> openTab(nav, r) },
                    onAsk = { askOpen = true },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
        if (focusOpen) {
            FocusScreen(onBack = { focusOpen = false }, onPage = { p -> focusOpen = false; nav.navigate(Routes.page(p)) })
        }
        if (askOpen) {
            AskScreen(onBack = { askOpen = false }, onPage = { p -> askOpen = false; nav.navigate(Routes.page(p)) }, onTab = { r -> askOpen = false; openTab(nav, r) })
        }
        app.learnvault.ui.components.LvToastHost(Modifier.align(Alignment.BottomCenter))
    }
}
