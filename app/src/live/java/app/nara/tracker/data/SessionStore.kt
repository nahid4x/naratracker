package app.nara.tracker.data

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Tokens live only in Keystore-backed EncryptedSharedPreferences. Never logged. */
@Singleton
class SessionStore @Inject constructor(@ApplicationContext ctx: Context) {
    private val sp = EncryptedSharedPreferences.create(ctx, "nara_session",
        MasterKey.Builder(ctx).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)

    val access: String? get() = sp.getString("a", null)
    val refresh: String? get() = sp.getString("r", null)
    val expiresAtMs: Long get() = sp.getLong("e", 0)
    val userId: String? get() = sp.getString("u", null)
    var deviceId: String?
        get() = sp.getString("d", null)
        set(v) { sp.edit().putString("d", v).apply() }
    var fcmToken: String?
        get() = sp.getString("f", null)
        set(v) { sp.edit().putString("f", v).apply() }
    @Volatile var pendingEmail: String? = null

    val signedIn: Boolean get() = refresh != null && userId != null

    fun save(access: String, refresh: String, expiresInSec: Long, userId: String) {
        sp.edit().putString("a", access).putString("r", refresh)
            .putLong("e", System.currentTimeMillis() + expiresInSec * 1000).putString("u", userId).apply()
    }
    fun clear() { sp.edit().clear().apply() }
}
