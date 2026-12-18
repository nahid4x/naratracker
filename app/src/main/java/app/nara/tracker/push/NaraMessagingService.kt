package app.nara.tracker.push

import android.Manifest
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.nara.tracker.MainActivity
import app.nara.tracker.NaraApp
import app.nara.tracker.domain.AuthRepository
import app.nara.tracker.ui.screens.AppPrefs
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Push payloads carry only a notification id. The text shown is generic; details load after sign-in. */
@AndroidEntryPoint
class NaraMessagingService : FirebaseMessagingService() {
    @Inject lateinit var auth: AuthRepository
    @Inject lateinit var prefs: AppPrefs
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) { scope.launch { auth.saveFcmToken(token) } }

    override fun onMessageReceived(message: RemoteMessage) {
        if (message.data["nid"] == null) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        fun base(text: String) = NotificationCompat.Builder(this, NaraApp.CHANNEL).setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Nara").setContentText(text).setContentIntent(open).setAutoCancel(true)
        val n = base("New activity from a friend").setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .also { if (prefs.hideLockScreenContent.value) it.setPublicVersion(base("New notification").build()) }.build()
        runCatching { NotificationManagerCompat.from(this).notify(message.messageId.hashCode(), n) }
    }
}
