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
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.security.AppLog

/**
 * Play-compliant `dataSync` foreground service that keeps the process alive while the user
 * actively generates a long AI response (e.g., building apps or large codebases) and switches
 * away from the app. Shows a quiet, cancellable notification and stops itself immediately when
 * generation finishes, fails, or is cancelled.
 */
class GenerationKeepAliveService : Service() {

    companion object {
        private const val TAG = "GenKeepAliveService"
        private const val CHANNEL_ID = "dune_ai_generation"
        private const val NOTIFICATION_ID = 4107

        private const val ACTION_START = "com.example.service.ACTION_START_GEN"
        private const val ACTION_STOP = "com.example.service.ACTION_STOP_GEN"
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_BODY = "extra_body"
        private const val EXTRA_STOP_LABEL = "extra_stop_label"

        @Volatile
        var onStopRequested: (() -> Unit)? = null

        fun start(
            context: Context,
            isArabic: Boolean,
            titleOverride: String? = null,
            bodyOverride: String? = null
        ) {
            val appContext = context.applicationContext ?: context
            val intent = Intent(appContext, GenerationKeepAliveService::class.java).apply {
                action = ACTION_START
                putExtra(
                    EXTRA_TITLE,
                    titleOverride ?: if (isArabic) "Dune يكتب الرد…" else "Dune is generating…"
                )
                putExtra(
                    EXTRA_BODY,
                    bodyOverride ?: if (isArabic) {
                        "سيستمر البناء في الخلفية حتى عند إغلاق التطبيق"
                    } else {
                        "Running in the background so long builds stay safe"
                    }
                )
                putExtra(EXTRA_STOP_LABEL, if (isArabic) "إيقاف" else "Stop")
            }
            runCatching {
                ContextCompat.startForegroundService(appContext, intent)
            }.onFailure { err ->
                AppLog.w(TAG, "Unable to start foreground service: ${err.javaClass.simpleName}")
            }
        }

        fun stop(context: Context) {
            val appContext = context.applicationContext ?: context
            runCatching {
                appContext.stopService(Intent(appContext, GenerationKeepAliveService::class.java))
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            onStopRequested?.invoke()
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }

        val title = intent?.getStringExtra(EXTRA_TITLE) ?: getString(R.string.app_name)
        val body = intent?.getStringExtra(EXTRA_BODY) ?: "Generating reply…"
        val stopLabel = intent?.getStringExtra(EXTRA_STOP_LABEL) ?: "Stop"

        val notification = buildNotification(title, body, stopLabel)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }.onFailure { err ->
            AppLog.w(TAG, "startForeground failed: ${err.javaClass.simpleName}")
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        // Respect Android 15+ dataSync time limit gracefully without crashing.
        stopForegroundCompat()
        stopSelf()
    }

    override fun onDestroy() {
        stopForegroundCompat()
        super.onDestroy()
    }

    private fun stopForegroundCompat() {
        runCatching {
            stopForeground(STOP_FOREGROUND_REMOVE)
        }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(NotificationManager::class.java) ?: return
            if (mgr.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Active AI responses",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Keeps long AI replies and code builds running when you switch apps"
                    setShowBadge(false)
                    enableVibration(false)
                    setSound(null, null)
                }
                mgr.createNotificationChannel(channel)
            }
        }
    }

    private fun buildNotification(title: String, body: String, stopLabel: String): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, GenerationKeepAliveService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setProgress(0, 0, true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(openPending)
            .addAction(0, stopLabel, stopPending)
            .build()
    }
}
