package com.autogame.installer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat

/** Keeps the app process in foreground-service priority during a user-started queue. */
class QueueKeepAliveService : Service() {

    companion object {
        private const val CHANNEL_ID = "autogame_install_queue"
        private const val NOTIFICATION_ID = 4101
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIFICATION_ID, buildNotification())
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Cola de AutoGame",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Indica que la cola de instalaciones iniciada por el usuario sigue activa."
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(android.R.drawable.stat_sys_download)
        .setContentTitle("AutoGame Installer")
        .setContentText("La cola está trabajando en segundo plano. Puede requerir confirmaciones.")
        .setOngoing(true)
        .setCategory(NotificationCompat.CATEGORY_PROGRESS)
        .build()
}
