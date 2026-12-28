package io.github.averagecommit.pocketlinux

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.*
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue


class DesktopService : Service() {
    companion object {
        var log: (String) -> Unit = {}
        var running by mutableStateOf(false)
    }
    private val linux by lazy { Linux(applicationContext) }
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") {
            stopSelf()
            return START_NOT_STICKY
        }

        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("desktop", "Desktop", NotificationManager.IMPORTANCE_LOW)
        )
        val stop = PendingIntent.getService(
            this, 0,
            Intent(this, DesktopService::class.java).setAction("STOP"),
            PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, "desktop")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("Linux desktop is running")
            .addAction(0, "Stop", stop)
            .build()
        val type = if (Build.VERSION.SDK_INT >= 34)
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, 1, notification, type)

        if (wakeLock == null) {
            wakeLock = getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "pocketlinux:desktop")
                .apply { acquire() }
        }
        running = true
        linux.startDesktop { log(it) }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        running = false
        linux.stopDesktop()
        wakeLock?.release()
        super.onDestroy()
    }
}