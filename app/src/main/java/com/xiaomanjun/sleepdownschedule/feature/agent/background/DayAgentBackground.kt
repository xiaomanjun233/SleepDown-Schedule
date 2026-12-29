package com.xiaomanjun.sleepdownschedule.feature.agent.background

import com.xiaomanjun.sleepdownschedule.BuildConfig
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.identity.AppComponentNames

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.xiaomanjun.sleepdownschedule.core.identity.applyAppNotificationIcon
import com.xiaomanjun.sleepdownschedule.feature.agent.*

open class DayAgentForegroundServiceHost : Service() {
    private val activeRunTokens = linkedSetOf<String>()

    override fun onCreate() {
        super.onCreate()
        createChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val runToken = intent?.getStringExtra(EXTRA_RUN_TOKEN)?.takeIf { it.isNotBlank() }
        when (intent?.action) {
            ACTION_COMPLETE -> {
                val alert = intent.getBooleanExtra(EXTRA_ALERT, true)
                removeRunToken(runToken)
                if (alert) {
                    notificationManager.notify(RESULT_NOTIFICATION_ID, completedNotification())
                }
                stopIfNoActiveRuns()
            }
            ACTION_FAILED -> {
                val alert = intent.getBooleanExtra(EXTRA_ALERT, true)
                val message = intent.getStringExtra(EXTRA_MESSAGE).orEmpty()
                removeRunToken(runToken)
                if (alert) {
                    notificationManager.notify(
                        RESULT_NOTIFICATION_ID,
                        failedNotification(message)
                    )
                }
                stopIfNoActiveRuns()
            }
            ACTION_CANCEL -> {
                removeRunToken(runToken)
                stopIfNoActiveRuns()
            }
            else -> {
                if (runToken != null) activeRunTokens += runToken
                startForeground(RUNNING_NOTIFICATION_ID, runningNotification())
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        activeRunTokens.clear()
        super.onDestroy()
    }

    private fun removeRunToken(runToken: String?) {
        if (runToken != null) {
            activeRunTokens.remove(runToken)
        } else {
            activeRunTokens.clear()
        }
    }

    private fun stopIfNoActiveRuns() {
        if (activeRunTokens.isEmpty()) {
            stopRunningNotification()
            stopSelf()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private val notificationManager: NotificationManager
        get() = getSystemService(NotificationManager::class.java)

    private fun openAppPendingIntent(requestCode: Int): PendingIntent {
        val intent = packageManager.getLaunchIntentForPackage(packageName)
            ?: AppComponentNames.intentFor(this, AppComponentNames.MainActivity)
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun runningNotification(): Notification {
        return Notification.Builder(this, RUNNING_CHANNEL_ID)
            .applyAppNotificationIcon(this)
            .setContentTitle(getString(R.string.assistant_fgs_title))
            .setContentText(getString(R.string.assistant_fgs_thinking_text))
            .setContentIntent(openAppPendingIntent(7301))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_SERVICE)
            .requestPromotedOngoing(getString(R.string.assistant_fgs_thinking_short))
            .build()
    }

    private fun completedNotification(): Notification =
        Notification.Builder(this, RESULT_CHANNEL_ID)
            .applyAppNotificationIcon(this)
            .setContentTitle(getString(R.string.assistant_fgs_replied_title))
            .setContentText(getString(R.string.assistant_fgs_replied_text))
            .setContentIntent(openAppPendingIntent(7302))
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_MESSAGE)
            .build()

    private fun failedNotification(message: String): Notification =
        Notification.Builder(this, RESULT_CHANNEL_ID)
            .applyAppNotificationIcon(this)
            .setContentTitle(getString(R.string.assistant_fgs_failed_title))
            .setContentText(message.ifBlank { getString(R.string.assistant_fgs_failed_fallback) })
            .setContentIntent(openAppPendingIntent(7303))
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_ERROR)
            .build()

    private fun stopRunningNotification() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        notificationManager.cancel(RUNNING_NOTIFICATION_ID)
    }

    private fun createChannels() {
        notificationManager.createNotificationChannels(
            listOf(
                NotificationChannel(
                    RUNNING_CHANNEL_ID,
                    getString(R.string.assistant_fgs_channel_running_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = getString(R.string.assistant_fgs_channel_running_desc)
                    setShowBadge(false)
                },
                NotificationChannel(
                    RESULT_CHANNEL_ID,
                    getString(R.string.assistant_fgs_channel_result_name),
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = getString(R.string.assistant_fgs_channel_result_desc)
                    setShowBadge(false)
                }
            )
        )
    }

    private fun Notification.Builder.requestPromotedOngoing(
        shortText: String
    ): Notification.Builder = apply {
        runCatching {
            javaClass.getMethod(
                "setRequestPromotedOngoing",
                java.lang.Boolean.TYPE
            ).invoke(this, true)
            extras.putBoolean("android.requestPromotedOngoing", true)
            javaClass.getMethod(
                "setShortCriticalText",
                String::class.java
            ).invoke(this, shortText)
        }
    }

    companion object {
        private val ACTION_START = "${BuildConfig.APPLICATION_ID}.action.DAY_AGENT_START"
        private val ACTION_COMPLETE = "${BuildConfig.APPLICATION_ID}.action.DAY_AGENT_COMPLETE"
        private val ACTION_FAILED = "${BuildConfig.APPLICATION_ID}.action.DAY_AGENT_FAILED"
        private val ACTION_CANCEL = "${BuildConfig.APPLICATION_ID}.action.DAY_AGENT_CANCEL"
        private const val EXTRA_ALERT = "alert_user"
        private const val EXTRA_MESSAGE = "message"
        internal const val EXTRA_RUN_TOKEN = "run_token"
        private const val RUNNING_CHANNEL_ID = "day_agent_running"
        private const val RESULT_CHANNEL_ID = "day_agent_result"
        private const val RUNNING_NOTIFICATION_ID = 20260731
        private const val RESULT_NOTIFICATION_ID = 20260732
        fun startThinking(context: Context, runToken: String? = null) {
            ContextCompat.startForegroundService(
                context,
                AppComponentNames.intentFor(context, AppComponentNames.DayAgentForegroundService)
                    .setAction(ACTION_START)
                    .apply { if (runToken != null) putExtra(EXTRA_RUN_TOKEN, runToken) }
            )
        }

        fun finishThinking(context: Context, alertUser: Boolean, runToken: String? = null) {
            context.startService(
                AppComponentNames.intentFor(context, AppComponentNames.DayAgentForegroundService)
                    .setAction(ACTION_COMPLETE)
                    .putExtra(EXTRA_ALERT, alertUser)
                    .apply { if (runToken != null) putExtra(EXTRA_RUN_TOKEN, runToken) }
            )
        }

        fun failThinking(context: Context, message: String, alertUser: Boolean, runToken: String? = null) {
            context.startService(
                AppComponentNames.intentFor(context, AppComponentNames.DayAgentForegroundService)
                    .setAction(ACTION_FAILED)
                    .putExtra(EXTRA_MESSAGE, message)
                    .putExtra(EXTRA_ALERT, alertUser)
                    .apply { if (runToken != null) putExtra(EXTRA_RUN_TOKEN, runToken) }
            )
        }

        fun cancelThinking(context: Context, runToken: String? = null) {
            context.startService(
                AppComponentNames.intentFor(context, AppComponentNames.DayAgentForegroundService)
                    .setAction(ACTION_CANCEL)
                    .apply { if (runToken != null) putExtra(EXTRA_RUN_TOKEN, runToken) }
            )
        }
    }
}
