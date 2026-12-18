package app.nara.tracker.ui.nav

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.*
import app.nara.tracker.domain.AuthLink
import app.nara.tracker.ui.screens.*

private data class Tab(val route: String, val label: String, val icon: ImageVector)
private val tabs = listOf(Tab("home", "Home", Icons.Filled.Home), Tab("timeline", "Timeline", Icons.Filled.Timeline),
    Tab("friends", "Friends", Icons.Filled.People), Tab("alerts", "Alerts", Icons.Filled.Notifications), Tab("settings", "Settings", Icons.Filled.Settings))

@Composable
fun NaraNav(nav: NavHostController = rememberNavController(), start: StartVM = hiltViewModel()) {
    val backEntry by nav.currentBackStackEntryAsState()
    val route = backEntry?.destination?.route
    val showBar = route in tabs.map { it.route }
    val wide = LocalConfiguration.current.screenWidthDp >= 600           // tablets / unfolded: rail + centered content
    val pendingShare by start.inbox.pending.collectAsStateWithLifecycle()
    fun top(r: String) = nav.navigate(r) { popUpTo("home") { saveState = true }; launchSingleTop = true; restoreState = true }
    fun loggedOut() = nav.navigate("login") { popUpTo(0) { inclusive = true } }

    // Share sheet: open the confirm screen once the user is signed in.
    LaunchedEffect(pendingShare, route) {
        if (pendingShare != null && start.signedIn() && route != null && route !in listOf("splash", "share")) nav.navigate("share") { launchSingleTop = true }
    }
    // Verified email / recovery / OAuth return links.
    LaunchedEffect(Unit) { start.links.events.collect { e -> when (e) {
        is LinkEvent.Auth -> if (e.link == AuthLink.Recovery) nav.navigate("newpassword") else nav.navigate("home") { popUpTo(0) }
        LinkEvent.OAuthDone -> nav.navigate("accounts") { launchSingleTop = true }
    } } }

    Scaffold(containerColor = MaterialTheme.colorScheme.background, contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = { if (showBar && !wide) NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
            tabs.forEach { t -> NavigationBarItem(route == t.route, { top(t.route) }, { Icon(t.icon, null) }, label = { Text(t.label) }) } } }) { pad ->
        Row(Modifier.padding(pad)) {
            if (showBar && wide) NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                Spacer(Modifier.weight(1f))
                tabs.forEach { t -> NavigationRailItem(route == t.route, { top(t.route) }, { Icon(t.icon, null) }, label = { Text(t.label) }) }
                Spacer(Modifier.weight(1f))
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                NavHost(nav, "splash", Modifier.widthIn(max = 640.dp).fillMaxHeight()) {
                    composable("splash") { SplashScreen {
                        val dest = if (start.signedIn()) "home" else "onboarding"
                        nav.navigate(dest) { popUpTo("splash") { inclusive = true } } } }
                    composable("onboarding") { OnboardingScreen { nav.navigate("login") { popUpTo("onboarding") { inclusive = true } } } }
                    composable("login") { LoginScreen({ nav.navigate("home") { popUpTo(0) } }, { nav.navigate("register") }, { nav.navigate("forgot") }) }
                    composable("register") { RegisterScreen({ nav.navigate("verify") }, { nav.popBackStack() }) }
                    composable("forgot") { ForgotScreen(onBack = { nav.popBackStack() }) }
                    composable("verify") { VerifyEmailScreen(onContinue = { nav.navigate("login") { popUpTo(0) } }) }
                    composable("newpassword") { NewPasswordScreen(onDone = { nav.navigate("home") { popUpTo(0) } }) }
                    composable("share") { ShareScreen(onDone = { nav.navigate("home") { popUpTo(0) } }) }
                    composable("home") { HomeScreen({ top("timeline") }, { nav.navigate("accounts") }, { top("alerts") }, { top("friends") }) }
                    composable("timeline") { TimelineScreen() }
                    composable("friends") { FriendsScreen({ nav.navigate("privacy") }) }
                    composable("alerts") { NotificationsScreen() }
                    composable("settings") { SettingsScreen({ nav.navigate("accounts") }, { nav.navigate("privacy") }, ::loggedOut) }
                    composable("accounts") { AccountsScreen(onBack = { nav.popBackStack() }) }
                    composable("privacy") { PrivacyScreen(onBack = { nav.popBackStack() }) }
                }
            }
        }
    }
}