package app.nara.tracker

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp class NaraApp : Application() {
    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Friend activity", NotificationManager.IMPORTANCE_DEFAULT))
    }
    companion object { const val CHANNEL = "friend_activity" }
}
