package app.learnvault.ui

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
import app.learnvault.ui.components.BottomNav
import app.learnvault.ui.screens.HomeStub
import app.learnvault.ui.screens.PageStub
import app.learnvault.ui.screens.TabStub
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

    val nav: NavHostController = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route: String? = entry?.destination?.route
    val showNav: Boolean = route != null && TAB_ROUTES.contains(route)

    Box(modifier = Modifier.fillMaxSize().background(c.base), contentAlignment = Alignment.TopCenter) {
        // the old page is a single column, max 430 px wide
        Box(modifier = Modifier.fillMaxHeight().fillMaxWidth().widthIn(max = 430.dp)) {
            NavHost(
                navController = nav,
                startDestination = Routes.HOME,
                modifier = Modifier.fillMaxSize().statusBarsPadding()
            ) {
                composable(Routes.HOME) {
                    HomeStub(
                        onOpenPage = { name -> nav.navigate(Routes.page(name)) },
                        onSettings = { openTab(nav, Routes.SETTINGS) }
                    )
                }
                composable(Routes.LIBRARY) { TabStub(title = "Library") }
                composable(Routes.COMMUNITY) { TabStub(title = "Community") }
                composable(Routes.REVISE) { TabStub(title = "Revise") }
                composable(Routes.SETTINGS) { TabStub(title = "Settings") }
                composable(
                    route = Routes.PAGE,
                    arguments = listOf(navArgument("name") { type = NavType.StringType })
                ) { e ->
                    val name: String = e.arguments?.getString("name") ?: ""
                    PageStub(name = name, onBack = { nav.popBackStack() })
                }
            }
            if (showNav) {
                BottomNav(
                    current = route,
                    onTab = { r -> openTab(nav, r) },
                    onAsk = { nav.navigate(Routes.page("ask")) },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
    }
}
