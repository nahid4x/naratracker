package app.nara.tracker

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import app.nara.tracker.domain.AuthLink
import app.nara.tracker.domain.AuthRepository
import app.nara.tracker.ui.components.PrimaryButton
import app.nara.tracker.ui.nav.NaraNav
import app.nara.tracker.ui.screens.*
import app.nara.tracker.ui.theme.NaraTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : FragmentActivity() {
    @Inject lateinit var prefs: AppPrefs
    @Inject lateinit var auth: AuthRepository
    @Inject lateinit var inbox: ShareInbox
    @Inject lateinit var bus: AuthLinkBus
    private var locked by mutableStateOf(false)

    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        if (savedInstanceState == null) handle(intent)
        setContent {
            val mode by prefs.theme.collectAsState()
            NaraTheme(mode) {
                Box(Modifier.fillMaxSize()) {
                    NaraNav()
                    if (locked) LockOverlay(::promptUnlock)
                }
            }
        }
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handle(intent) }

    /** Validates every inbound intent: share text is sanitized; links must be our verified https host. */
    private fun handle(i: Intent?) {
        i ?: return
        when (i.action) {
            Intent.ACTION_SEND -> if (i.type == "text/plain") ShareIntentValidator.sanitize(i.getStringExtra(Intent.EXTRA_TEXT))?.let { inbox.pending.value = it }
            Intent.ACTION_VIEW -> i.data?.let { handleLink(it) }
        }
    }
    private fun handleLink(u: Uri) {
        if (u.scheme != "https" || u.host != "nara.example.app") return
        when (u.path) {
            "/oauth-done" -> bus.events.tryEmit(LinkEvent.OAuthDone)
            "/auth" -> {
                val f = Uri.parse("x://x?" + (u.fragment ?: ""))
                val access = f.getQueryParameter("access_token"); val refresh = f.getQueryParameter("refresh_token")
                if (access.isNullOrBlank() || refresh.isNullOrBlank()) return
                val link = if (f.getQueryParameter("type") == "recovery") AuthLink.Recovery else AuthLink.Verified
                lifecycleScope.launch { auth.acceptLinkSession(access, refresh).onSuccess { bus.events.tryEmit(LinkEvent.Auth(link)) } }
            }
        }
    }

    override fun onStart() { super.onStart(); if (prefs.appLock.value && auth.isSignedIn()) { locked = true; promptUnlock() } }
    override fun onStop() { super.onStop(); if (prefs.appLock.value && auth.isSignedIn()) locked = true }   // blank in recents

    private fun promptUnlock() {
        val info = BiometricPrompt.PromptInfo.Builder().setTitle("Unlock Nara")
            .setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL).build()
        BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult) { locked = false }
        }).authenticate(info)
    }
}

@Composable
private fun LockOverlay(onUnlock: () -> Unit) = Column(
    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding().padding(32.dp),
    verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
    Icon(Icons.Filled.Lock, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
    Spacer(Modifier.height(16.dp)); Text("Nara is locked", style = MaterialTheme.typography.headlineSmall)
    Spacer(Modifier.height(16.dp)); PrimaryButton("Unlock", onUnlock)
}
