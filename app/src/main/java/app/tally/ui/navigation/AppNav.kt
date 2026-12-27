package app.tally.ui.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.tally.ui.UiEvents
import app.tally.ui.chat.ChatScreen
import app.tally.ui.home.HomeScreen
import app.tally.ui.insights.InsightsScreen
import app.tally.ui.notes.NotesScreen
import app.tally.ui.settings.SettingsScreen
import app.tally.ui.subscriptions.SubscriptionsScreen
import app.tally.ui.transactions.TransactionsScreen

/** Bottom-bar tabs. Settings is reached from the gear on Home, not the bar. */
enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    Home("home", "Home", Icons.Outlined.Home),
    Transactions("transactions", "Activity", Icons.AutoMirrored.Outlined.List),
    Subscriptions("subscriptions", "Subs", Icons.Outlined.DateRange),
    Notes("notes", "Notes", Icons.Outlined.CheckCircle),
    Chat("chat", "Chat", Icons.AutoMirrored.Outlined.Send),
}

const val SETTINGS_ROUTE = "settings"
const val INSIGHTS_ROUTE = "insights"

private fun NavHostController.switchTo(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
fun TallyNavHost(uiEvents: UiEvents) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val pending by uiEvents.pending.collectAsStateWithLifecycle()

    // A shortcut or a note notification lands on the Notes tab; the tab consumes the request.
    LaunchedEffect(pending) {
        when (pending) {
            UiEvents.NEW_NOTE -> nav.switchTo(Tab.Notes.route)
            UiEvents.OPEN_NOTES -> { nav.switchTo(Tab.Notes.route); uiEvents.consume(UiEvents.OPEN_NOTES) }
        }
    }

    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                Tab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = currentRoute == tab.route,
                        onClick = { nav.switchTo(tab.route) },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) },
                        colors = NavigationBarItemDefaults.colors(
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.onSurface,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = Tab.Home.route,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
            enterTransition = { fadeIn(tween(220)) + slideInVertically(tween(260)) { it / 28 } },
            exitTransition = { fadeOut(tween(140)) },
            popEnterTransition = { fadeIn(tween(220)) + slideInVertically(tween(260)) { it / 28 } },
            popExitTransition = { fadeOut(tween(140)) },
        ) {
            composable(Tab.Home.route) {
                HomeScreen(
                    onOpenSettings = { nav.switchTo(SETTINGS_ROUTE) },
                    onOpenSubscriptions = { nav.switchTo(Tab.Subscriptions.route) },
                    onOpenTransactions = { nav.switchTo(Tab.Transactions.route) },
                    onOpenNotes = { nav.switchTo(Tab.Notes.route) },
                    onOpenInsights = { nav.navigate(INSIGHTS_ROUTE) { launchSingleTop = true } },
                )
            }
            composable(Tab.Transactions.route) {
                TransactionsScreen(onOpenInsights = { nav.navigate(INSIGHTS_ROUTE) { launchSingleTop = true } })
            }
            composable(INSIGHTS_ROUTE) {
                InsightsScreen(onBack = { nav.popBackStack() })
            }
            composable(Tab.Subscriptions.route) { SubscriptionsScreen() }
            composable(Tab.Notes.route) { NotesScreen() }
            composable(Tab.Chat.route) { ChatScreen() }
            composable(SETTINGS_ROUTE) {
                SettingsScreen(onPlanSaved = { nav.switchTo(Tab.Home.route) })
            }
        }
    }
}
