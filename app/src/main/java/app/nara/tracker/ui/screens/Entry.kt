package app.nara.tracker.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.nara.tracker.ui.components.*
import app.nara.tracker.ui.theme.Space
import app.nara.tracker.ui.theme.nara
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ---------------- A. Splash ----------------
@Composable
fun SplashScreen(onDone: () -> Unit) {
    val s = remember { Animatable(.8f) }; val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { s.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
        a.animateTo(1f, tween(700)); delay(500); onDone()
    }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.scale(s.value).alpha(a.value)) {
            Icon(Icons.Filled.Hub, null, Modifier.size(64.dp), tint = MaterialTheme.nara.accent)
            Spacer(Modifier.height(Space.md))
            Text("Nara", style = MaterialTheme.typography.displaySmall)
            Text("Share activity. Only if you both agree.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
// ---------------- B. Onboarding ----------------
private data class Page(val icon: ImageVector, val title: String, val body: String)
@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val pages = listOf(
        Page(Icons.Filled.Handshake, "Share together", "You and a friend see each other's chosen activity only after you both say yes."),
        Page(Icons.Filled.Shield, "You stay in control", "Pick what is shared, pause anytime, revoke instantly, export or delete your data."),
        Page(Icons.Filled.Info, "What we access", "Only events you share on purpose, or that an official, authorized platform connection provides. Never private chats, last seen or read receipts."),
    )
    val pager = rememberPagerState { pages.size }; val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(Space.lg)) {
        HorizontalPager(pager, Modifier.weight(1f)) { i ->
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(pages[i].icon, null, Modifier.size(80.dp), tint = MaterialTheme.nara.accent)
                Spacer(Modifier.height(Space.lg))
                Text(pages[i].title, style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center)
                Spacer(Modifier.height(Space.sm))
                Text(pages[i].body, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = Space.md), horizontalArrangement = Arrangement.Center) {
            repeat(pages.size) { i ->
                Surface(Modifier.padding(4.dp).size(if (i == pager.currentPage) 20.dp else 8.dp, 8.dp), shape = MaterialTheme.shapes.small,
                    color = if (i == pager.currentPage) MaterialTheme.nara.accent else MaterialTheme.nara.outline) {}
            }
        }
        val last = pager.currentPage == pages.lastIndex
        PrimaryButton(if (last) "Get started" else "Next", { if (last) onDone() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }, Modifier.fillMaxWidth())
        if (!last) TextButton(onDone, Modifier.align(Alignment.CenterHorizontally)) { Text("Skip") }
    }
}

// ---------------- C. Authentication ----------------
private val emailRx = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]{2,}$")
fun passwordError(p: String): String? = when {
    p.length < 10 -> "Use at least 10 characters"
    !p.any(Char::isDigit) -> "Add a number"
    !p.any(Char::isLetter) -> "Add a letter"
    else -> null
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, label: String, error: String?, type: KeyboardType = KeyboardType.Text, secret: Boolean = false) {
    var show by remember { mutableStateOf(false) }
    OutlinedTextField(value, onChange, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true,
        isError = error != null, supportingText = { if (error != null) Text(error) },
        shape = MaterialTheme.shapes.medium, keyboardOptions = KeyboardOptions(keyboardType = if (secret) KeyboardType.Password else type),
        visualTransformation = if (secret && !show) PasswordVisualTransformation() else VisualTransformation.None,
        trailingIcon = if (secret) {{ IconButton({ show = !show }) { Icon(if (show) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, if (show) "Hide password" else "Show password") } }} else null)
    Spacer(Modifier.height(Space.xs))
}

@Composable
private fun AuthFrame(title: String, subtitle: String, content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(Space.lg), verticalArrangement = Arrangement.Center) {
        ScreenTitle(title, subtitle); content()
    }

@Composable
fun LoginScreen(onSuccess: () -> Unit, onRegister: () -> Unit, onForgot: () -> Unit, vm: AuthVM = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var e by remember { mutableStateOf("") }; var p by remember { mutableStateOf("") }; var tried by remember { mutableStateOf(false) }
    LaunchedEffect(ui.done) { if (ui.done) { vm.consume(); onSuccess() } }
    AuthFrame("Welcome back", "Sign in to see your shared activity.") {
        Field(e, { e = it }, "Email", if (tried && !emailRx.matches(e)) "Enter a valid email" else null, KeyboardType.Email)
        Field(p, { p = it }, "Password", if (tried && p.isEmpty()) "Enter your password" else null, secret = true)
        ui.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        TextButton(onForgot) { Text("Forgot password?") }
        PrimaryButton("Sign in", { tried = true; if (emailRx.matches(e) && p.isNotEmpty()) vm.signIn(e.trim(), p) }, Modifier.fillMaxWidth(), loading = ui.loading)
        TextButton(onRegister, Modifier.align(Alignment.CenterHorizontally)) { Text("Create an account") }
    }
}

@Composable
fun RegisterScreen(onRegistered: () -> Unit, onBack: () -> Unit, vm: AuthVM = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var n by remember { mutableStateOf("") }; var e by remember { mutableStateOf("") }; var p by remember { mutableStateOf("") }; var tried by remember { mutableStateOf(false) }
    LaunchedEffect(ui.done) { if (ui.done) { vm.consume(); onRegistered() } }
    AuthFrame("Create your account", "We'll email a link to verify it.") {
        Field(n, { n = it }, "Display name", if (tried && n.isBlank()) "Enter a name" else null)
        Field(e, { e = it }, "Email", if (tried && !emailRx.matches(e)) "Enter a valid email" else null, KeyboardType.Email)
        Field(p, { p = it }, "Password", if (tried) passwordError(p) else null, secret = true)
        ui.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        PrimaryButton("Create account", { tried = true; if (n.isNotBlank() && emailRx.matches(e) && passwordError(p) == null) vm.register(n.trim(), e.trim(), p) }, Modifier.fillMaxWidth(), loading = ui.loading)
        TextButton(onBack, Modifier.align(Alignment.CenterHorizontally)) { Text("I already have an account") }
    }
}

@Composable
fun ForgotScreen(onBack: () -> Unit, vm: AuthVM = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var e by remember { mutableStateOf("") }; var tried by remember { mutableStateOf(false) }
    AuthFrame("Reset password", "Enter your email. If an account exists, we'll send a reset link.") {
        Field(e, { e = it }, "Email", if (tried && !emailRx.matches(e)) "Enter a valid email" else null, KeyboardType.Email)
        if (ui.done) Text("If that email has an account, a reset link is on its way.", color = MaterialTheme.nara.accent)
        PrimaryButton("Send reset link", { tried = true; if (emailRx.matches(e)) vm.reset(e.trim()) }, Modifier.fillMaxWidth(), loading = ui.loading)
        TextButton(onBack, Modifier.align(Alignment.CenterHorizontally)) { Text("Back to sign in") }
    }
}

@Composable
fun VerifyEmailScreen(onContinue: () -> Unit, vm: AuthVM = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    AuthFrame("Check your inbox", "Open the verification link we sent. It opens this app and confirms your email.") {
        Icon(Icons.Filled.MarkEmailRead, null, Modifier.size(64.dp).align(Alignment.CenterHorizontally), tint = MaterialTheme.nara.accent)
        Spacer(Modifier.height(Space.md))
        if (ui.done) Text("Sent again.", color = MaterialTheme.nara.accent)
        if (ui.error != null) Text(ui.error!!, color = MaterialTheme.colorScheme.error)
        PrimaryButton("Continue to sign in", onContinue, Modifier.fillMaxWidth())
        Spacer(Modifier.height(Space.sm))
        SecondaryButton("Resend email", vm::resend, Modifier.fillMaxWidth())
    }
}

@Composable
fun NewPasswordScreen(onDone: () -> Unit, vm: AuthVM = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var p by remember { mutableStateOf("") }; var tried by remember { mutableStateOf(false) }
    LaunchedEffect(ui.done) { if (ui.done) { vm.consume(); onDone() } }
    AuthFrame("Choose a new password", "You're verified. Pick a strong password.") {
        Field(p, { p = it }, "New password", if (tried) passwordError(p) else null, secret = true)
        ui.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        PrimaryButton("Save password", { tried = true; if (passwordError(p) == null) vm.newPassword(p) }, Modifier.fillMaxWidth(), loading = ui.loading)
    }
}
