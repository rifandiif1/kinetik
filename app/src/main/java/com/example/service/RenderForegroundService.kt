package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity

class RenderForegroundService : Service() {

    companion object {
        private const val CHANNEL_ID = "kineticode_render_channel"
        private const val NOTIF_ID = 4102
        private const val ACTION_START = "com.example.action.RENDER_START"
        private const val ACTION_UPDATE = "com.example.action.RENDER_UPDATE"
        private const val ACTION_STOP = "com.example.action.RENDER_STOP"
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_PROGRESS = "extra_progress"
        private const val EXTRA_DETAIL = "extra_detail"

        fun start(context: Context, title: String) {
            runCatching {
                val intent = Intent(context, RenderForegroundService::class.java).apply {
                    action = ACTION_START
                    putExtra(EXTRA_TITLE, title)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        fun update(context: Context, title: String, percent: Int, detail: String) {
            runCatching {
                val intent = Intent(context, RenderForegroundService::class.java).apply {
                    action = ACTION_UPDATE
                    putExtra(EXTRA_TITLE, title)
                    putExtra(EXTRA_PROGRESS, percent.coerceIn(0, 100))
                    putExtra(EXTRA_DETAIL, detail)
                }
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, RenderForegroundService::class.java))
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel()
        when (intent?.action) {
            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_UPDATE -> {
                val title = intent.getStringExtra(EXTRA_TITLE) ?: "Merender Video KinetiCode"
                val pct = intent.getIntExtra(EXTRA_PROGRESS, 0)
                val detail = intent.getStringExtra(EXTRA_DETAIL) ?: "Memproses frame..."
                val notif = buildNotification(title, pct, detail)
                val nm = getSystemService(NotificationManager::class.java)
                nm.notify(NOTIF_ID, notif)
            }
            else -> {
                val title = intent?.getStringExtra(EXTRA_TITLE) ?: "Merender Video KinetiCode"
                val notif = buildNotification(title, 0, "Menyiapkan GPU & encoder...")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(
                        NOTIF_ID,
                        notif,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                    )
                } else {
                    startForeground(NOTIF_ID, notif)
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "Render Video KinetiCode",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Menampilkan progres render video di latar belakang"
                    setShowBadge(false)
                }
                nm.createNotificationChannel(ch)
            }
        }
    }

    private fun buildNotification(title: String, percent: Int, detail: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pi = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title)
            .setContentText("$percent% · $detail")
            .setProgress(100, percent, percent <= 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pi)
            .build()
    }
}
