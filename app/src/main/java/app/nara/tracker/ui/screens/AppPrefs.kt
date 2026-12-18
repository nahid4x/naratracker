package app.nara.tracker.ui.screens

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import app.nara.tracker.ui.theme.ThemeMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import app.nara.tracker.domain.AuthLink
import javax.inject.Inject
import javax.inject.Singleton

/** Preferences in Keystore-backed encrypted storage. */
@Singleton class AppPrefs @Inject constructor(@ApplicationContext ctx: Context) {
    private val sp = EncryptedSharedPreferences.create(ctx, "nara_prefs",
        MasterKey.Builder(ctx).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV, EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
    val theme = MutableStateFlow(runCatching { ThemeMode.valueOf(sp.getString("theme", "System")!!) }.getOrDefault(ThemeMode.System))
    val appLock = MutableStateFlow(sp.getBoolean("lock", false))
    val hideLockScreenContent = MutableStateFlow(sp.getBoolean("hide", true))
    fun setTheme(m: ThemeMode) { theme.value = m; sp.edit().putString("theme", m.name).apply() }
    fun setAppLock(v: Boolean) { appLock.value = v; sp.edit().putBoolean("lock", v).apply() }
    fun setHide(v: Boolean) { hideLockScreenContent.value = v; sp.edit().putBoolean("hide", v).apply() }
}

/** Text received from the Android share sheet, waiting for the user to confirm platform and category. */
@Singleton class ShareInbox @Inject constructor() { val pending = MutableStateFlow<String?>(null) }

sealed interface LinkEvent { data class Auth(val link: AuthLink) : LinkEvent; data object OAuthDone : LinkEvent }
@Singleton class AuthLinkBus @Inject constructor() { val events = MutableSharedFlow<LinkEvent>(extraBufferCapacity = 4) }
