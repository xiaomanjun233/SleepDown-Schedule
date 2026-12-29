package com.xiaomanjun.sleepdownschedule.feature.importing.chatgpt

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.itos.coui.R as CouiR
import com.xiaomanjun.sleepdownschedule.core.identity.AppComponentNames
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.feature.ai.chatgpt.ChatGptAuthManager

/** User-started, bounded OAuth callback work; never restarted and never used for idle keepalive. */
class ChatGptLoginService : Service() {
    private var generation = -1L
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CANCEL) {
            ChatGptAuthManager.cancelLogin()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        generation = intent?.getLongExtra(ChatGptAuthManager.EXTRA_GENERATION, -1L) ?: -1L
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.import_chatgpt_channel), NotificationManager.IMPORTANCE_LOW))
        val cancel = PendingIntent.getService(this, 0, Intent(this, ChatGptLoginService::class.java).setAction(ACTION_CANCEL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val open = PendingIntent.getActivity(this, 0, AppComponentNames.intentFor(this, AppComponentNames.MainActivity),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(CouiR.drawable.coui_lock_filled).setContentTitle(getString(R.string.import_chatgpt_title))
            .setContentText(getString(R.string.import_chatgpt_text))
            .setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true)
            .addAction(0, getString(R.string.import_chatgpt_cancel), cancel).build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(NOTIFICATION, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE)
        else startForeground(NOTIFICATION, notification)
        ChatGptAuthManager.onLoginServiceReady(generation)
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int) {
        ChatGptAuthManager.onLoginServiceStopped(generation)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        ChatGptAuthManager.onLoginServiceStopped(generation)
        super.onDestroy()
    }

    companion object {
        private const val ACTION_CANCEL = "com.xiaomanjun.sleepdownschedule.CHATGPT_LOGIN_CANCEL"
        private const val CHANNEL = "chatgpt_login"
        private const val NOTIFICATION = 20261010
    }
}
