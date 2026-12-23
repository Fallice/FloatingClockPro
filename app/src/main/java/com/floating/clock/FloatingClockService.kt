package com.floating.clock

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.floating.clock.ui.theme.formatMainHeaderPillText
import com.floating.clock.ui.theme.getAppStrings

class FloatingClockService : Service() {

    private var isForegroundActive = false

    companion object {
        private const val TAG = "FloatingClockService"
        const val CHANNEL_ID = "FloatingClockChannel"
        const val NOTIFICATION_ID = 1

        const val ACTION_START = "START_FLOATING_CLOCK"
        const val ACTION_SYNC_FOREGROUND = "SYNC_FOREGROUND_NOTIFICATION"
        const val ACTION_UPDATE_NOTIFICATION = "UPDATE_NOTIFICATION"
        const val ACTION_TOGGLE_LOCK = "TOGGLE_FLOATING_LOCK"
        const val ACTION_SYNC_NTP = "SYNC_NTP_TIME"
        const val ACTION_TOGGLE_FROM_WIDGET = "TOGGLE_FLOATING_FROM_WIDGET"
        const val ACTION_STOP = "STOP_FLOATING_CLOCK"

        fun startService(context: Context) {
            sendAction(context, ACTION_START, foreground = true)
        }

        fun syncForegroundNotification(context: Context) {
            sendAction(context, ACTION_SYNC_FOREGROUND, foreground = true)
        }

        fun updateNotificationIfActive(context: Context) {
            sendAction(context, ACTION_UPDATE_NOTIFICATION, foreground = false)
        }

        fun stopService(context: Context) {
            runCatching {
                val appCtx = context.applicationContext
                val intent = Intent(appCtx, FloatingClockService::class.java).apply {
                    action = ACTION_STOP
                }
                appCtx.startService(intent)
            }.onFailure { e ->
                Log.w(TAG, "Unable to stop service cleanly: ${e.message}")
            }
        }

        private fun sendAction(context: Context, actionName: String, foreground: Boolean) {
            runCatching {
                val appCtx = context.applicationContext
                val intent = Intent(appCtx, FloatingClockService::class.java).apply {
                    action = actionName
                }
                if (foreground && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    appCtx.startForegroundService(intent)
                } else {
                    appCtx.startService(intent)
                }
            }.onFailure { e ->
                Log.w(TAG, "Failed to dispatch service action $actionName: ${e.message}")
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "Service onCreate")
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        Log.d(TAG, "onStartCommand: $action")

        try {
            val clockManager = MultiClockManager.getInstance(applicationContext)
            when (action) {
                ACTION_START -> {
                    ensureForegroundStarted(clockManager)
                    if (!PermissionHelper.hasOverlayPermission(this)) {
                        stopForegroundAndSelf()
                        return START_NOT_STICKY
                    }
                    if (!clockManager.isAnyClockActive()) {
                        clockManager.startClock(clockManager.getRepository().getMasterClock().id)
                    }
                }
                ACTION_SYNC_FOREGROUND -> {
                    if (!PermissionHelper.hasOverlayPermission(this)) {
                        stopForegroundAndSelf()
                        return START_NOT_STICKY
                    }
                    ensureForegroundStarted(clockManager)
                }
                ACTION_UPDATE_NOTIFICATION -> {
                    if (isForegroundActive && clockManager.isAnyClockActive()) {
                        refreshNotification(clockManager)
                    }
                }
                ACTION_TOGGLE_LOCK -> {
                    clockManager.toggleLock()
                    if (clockManager.isAnyClockActive()) {
                        ensureForegroundStarted(clockManager)
                    }
                }
                ACTION_SYNC_NTP -> {
                    clockManager.syncNtpNow(force = true)
                    if (clockManager.isAnyClockActive()) {
                        ensureForegroundStarted(clockManager)
                    }
                }
                ACTION_TOGGLE_FROM_WIDGET -> {
                    ensureForegroundStarted(clockManager)
                    if (!PermissionHelper.hasOverlayPermission(this)) {
                        stopForegroundAndSelf()
                        return START_NOT_STICKY
                    }
                    if (clockManager.isAnyClockActive()) {
                        clockManager.stopAllClocksFromService()
                        stopForegroundAndSelf()
                        return START_NOT_STICKY
                    } else {
                        clockManager.startClock(clockManager.getRepository().getMasterClock().id)
                    }
                }
                ACTION_STOP -> {
                    clockManager.stopAllClocksFromService()
                    stopForegroundAndSelf()
                    return START_NOT_STICKY
                }
                else -> {
                    if (clockManager.isAnyClockActive()) {
                        ensureForegroundStarted(clockManager)
                    } else {
                        stopSelf()
                        return START_NOT_STICKY
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error in onStartCommand", e)
            stopSelf()
            return START_NOT_STICKY
        }

        return START_STICKY
    }

    private fun ensureForegroundStarted(clockManager: MultiClockManager) {
        createNotificationChannel()
        val notification = buildNotification(clockManager)
        startForeground(NOTIFICATION_ID, notification)
        isForegroundActive = true
    }

    private fun refreshNotification(clockManager: MultiClockManager) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, buildNotification(clockManager))
    }

    private fun stopForegroundAndSelf() {
        isForegroundActive = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    override fun onDestroy() {
        Log.d(TAG, "Service onDestroy")
        isForegroundActive = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val repo = MultiClockManager.getInstance(applicationContext).getRepository()
                val strings = getAppStrings(repo.languageCode.value)
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    strings.notifChannelName,
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = strings.notifChannelDesc
                    setShowBadge(false)
                    enableLights(false)
                    enableVibration(false)
                }
                val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                notificationManager.createNotificationChannel(channel)
            } catch (e: Exception) {
                Log.e(TAG, "Error creating notification channel", e)
            }
        }
    }

    private fun buildNotification(clockManager: MultiClockManager): Notification {
        val config = clockManager.getRepository().getMasterClock()
        val strings = getAppStrings(config.languageCode)
        val ntpState = clockManager.ntpSyncManager.syncState.value

        val tzPill = formatMainHeaderPillText(config.timezoneMode, config.timeZoneId, config.is24HourFormat)
        val syncLabel = when {
            !config.isNtpSyncEnabled -> strings.ntpStatusLocal
            ntpState.status == NtpSyncStatus.SYNCING -> strings.ntpStatusSyncing
            ntpState.status == NtpSyncStatus.SYNCED || ntpState.hasCachedOffset -> {
                val signedOffset = clockManager.ntpSyncManager.formatSignedOffset(ntpState.offsetMs)
                "±${ntpState.accuracyMs}ms ($signedOffset)"
            }
            else -> strings.ntpStatusLocal
        }

        val title = if (config.isLocked) strings.notifTitleLocked else strings.notifTitleRunning
        val contentText = "$tzPill • $syncLabel"

        val openAppIntent = PendingIntent.getActivity(
            this,
            100,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val lockActionIntent = PendingIntent.getService(
            this,
            101,
            Intent(this, FloatingClockService::class.java).apply { action = ACTION_TOGGLE_LOCK },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val syncActionIntent = PendingIntent.getService(
            this,
            102,
            Intent(this, FloatingClockService::class.java).apply { action = ACTION_SYNC_NTP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopActionIntent = PendingIntent.getService(
            this,
            103,
            Intent(this, FloatingClockService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(contentText)
            .setSmallIcon(R.drawable.ic_stat_clock)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setAutoCancel(false)
            .setContentIntent(openAppIntent)

        if (config.isNotificationControlsEnabled) {
            builder.addAction(
                0,
                if (config.isLocked) strings.notifActionUnlock else strings.notifActionLock,
                lockActionIntent
            )
            if (config.isNtpSyncEnabled) {
                builder.addAction(0, strings.notifActionSync, syncActionIntent)
            }
            builder.addAction(0, strings.notifActionStop, stopActionIntent)
        }

        return builder.build()
    }
}
