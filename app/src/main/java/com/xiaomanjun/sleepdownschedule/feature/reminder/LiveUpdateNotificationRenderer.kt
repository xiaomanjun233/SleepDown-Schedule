package com.xiaomanjun.sleepdownschedule.feature.reminder

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import androidx.annotation.RequiresApi
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.identity.AppComponentNames
import com.xiaomanjun.sleepdownschedule.model.LiveUpdateChipTextMode
import com.xiaomanjun.sleepdownschedule.core.identity.applyAppNotificationIcon
import com.xiaomanjun.sleepdownschedule.feature.experimental.XiaomiSuperIsland
import com.xiaomanjun.sleepdownschedule.feature.reminder.ReminderAlarmContract.ACTION_CANCEL_LIVE_UPDATE
import com.xiaomanjun.sleepdownschedule.feature.reminder.ReminderAlarmContract.ACTION_TOGGLE_DND
import com.xiaomanjun.sleepdownschedule.domain.reminder.LiveUpdateKind
import com.xiaomanjun.sleepdownschedule.domain.reminder.LiveUpdatePayload
import com.xiaomanjun.sleepdownschedule.domain.reminder.LiveUpdatePhase
import com.xiaomanjun.sleepdownschedule.domain.reminder.LiveUpdateStatus
import com.xiaomanjun.sleepdownschedule.domain.reminder.LiveUpdateTransitionKind
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Stateless notification presentation; alarms, services, muting and DND ownership stay outside. */
internal object LiveUpdateNotificationRenderer {
    private const val TAG = "SleepDownLiveUpdate"
    const val CHANNEL_ID = "course_reminders"
    const val EXTRA_LIVE_UPDATE_IDENTITY = "sleepdown.live_update_identity"
    const val EXTRA_ISLAND_PREVIEW = "sleepdown.island_preview"

    fun build(context: Context, payload: LiveUpdatePayload, isDndEnabled: () -> Boolean): android.app.Notification {
        val nowMillis = System.currentTimeMillis()
        val status = payload.statusAt(nowMillis)
        val superIslandSelected = XiaomiSuperIsland.isEnabled(context)
        val notificationIdentity = payload.notificationIdentityAt(nowMillis)
        val placeText = payload.location.ifBlank { context.getString(R.string.notification_live_no_location) }
        val chipPlaceText = payload.location.ifBlank { payload.name }
        val shortText = when {
            payload.kind == LiveUpdateKind.TOMORROW ->
                context.getString(R.string.notification_live_tomorrow_short, payload.tomorrowCourseCount)
            status.phase == LiveUpdatePhase.BEFORE_CLASS -> liveUpdateChipText(
                context,
                payload.chipTextMode,
                payload.name,
                chipPlaceText,
                status.minutesToTransition
            )
            status.phase == LiveUpdatePhase.FINISHED -> when (payload.kind) {
                LiveUpdateKind.EXAM -> context.getString(R.string.notification_live_exam_finished)
                LiveUpdateKind.TODO -> context.getString(R.string.notification_live_todo_finished)
                else -> context.getString(R.string.notification_live_finished)
            }
            else -> liveUpdateCountdownChipText(context, status.minutesToTransition)
        }
        // Chip text is strictly a compact/island presentation choice. The
        // expanded notification always keeps the same complete course content.
        val titleText = if (payload.kind == LiveUpdateKind.TOMORROW && payload.tomorrowCourseCount > 0) {
            context.getString(R.string.notification_live_tomorrow_title, payload.tomorrowCourseCount)
        } else {
            payload.name
        }
        val bodyText = if (payload.kind == LiveUpdateKind.TOMORROW) {
            localizedTomorrowDetail(context, payload)
        } else {
            "${courseCardStatusText(context, payload, status)} · ${payload.timeText}"
        }
        val expandedText = if (payload.kind == LiveUpdateKind.TOMORROW || payload.location.isBlank()) {
            bodyText
        } else {
            "$bodyText\n$placeText"
        }
        val openAppIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val contentIntent = PendingIntent.getActivity(
            context,
            20260522,
            openAppIntent ?: AppComponentNames.intentFor(context, AppComponentNames.MainActivity),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (superIslandSelected) {
            XiaomiSuperIsland.ensureChannel(context)
            val expiresAt = when {
                payload.expiresAtMillis > nowMillis -> payload.expiresAtMillis
                payload.isPreview() -> payload.startAtMillis()
                payload.duringClassEnabled -> payload.endAtMillis()
                else -> payload.startAtMillis()
            }
            return Notification.Builder(context, XiaomiSuperIsland.ChannelId)
                .applyAppNotificationIcon(context)
                .setContentTitle(titleText)
                .setContentText(bodyText)
                .setContentIntent(contentIntent)
                .setAutoCancel(false)
                .apply {
                    expiresAt?.takeIf { it > nowMillis }?.let { setTimeoutAfter(it - nowMillis) }
                }
                .build().also { notification ->
                    notification.extras.putString(EXTRA_LIVE_UPDATE_IDENTITY, notificationIdentity)
                    notification.extras.putBoolean(EXTRA_ISLAND_PREVIEW, payload.isPreview())
                    val dndTitle = dndActionTitle(context, isDndEnabled)
                    notification.extras.putBundle("miui.focus.actions", Bundle().apply {
                        putParcelable(XiaomiSuperIsland.DndActionKey,
                            Notification.Action.Builder(
                                Icon.createWithResource(context, R.drawable.ic_moon_light),
                                dndTitle,
                                dndActionPendingIntent(context, payload.muteKey, payload.muteUntil)
                            ).build())
                    })
                    XiaomiSuperIsland.decorate(
                        context, notification, payload, status, shortText.toString(), dndTitle
                    )
                }
        }
        val builder = android.app.Notification.Builder(context, CHANNEL_ID)
        builder
            .applyAppNotificationIcon(context)
            .setContentTitle(titleText)
            .setContentText(bodyText)
            .setStyle(android.app.Notification.BigTextStyle().bigText(expandedText))
            .setContentIntent(contentIntent)
            .setDeleteIntent(
                actionPendingIntent(
                    context,
                    ACTION_CANCEL_LIVE_UPDATE,
                    3,
                    payload.muteKey,
                    payload.muteUntil
                )
            )
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            // User-confirmed ColorOS behavior: the native timer is swallowed by the promoted
            // notification renderer. Keep both the chip and card on explicit minute text.
            .setShowWhen(false)
            .setUsesChronometer(false)
            .setChronometerCountDown(false)
            .setCategory(android.app.Notification.CATEGORY_EVENT)
            .setColor(Notification.COLOR_DEFAULT)
        status.progressPercent?.takeUnless { superIslandSelected }?.let { progress ->
            val countdownLine = when {
                status.phase == LiveUpdatePhase.BREAK ->
                    context.getString(R.string.notification_live_minutes_until_class, status.minutesToTransition)
                payload.kind == LiveUpdateKind.EXAM || payload.kind == LiveUpdateKind.TODO ->
                    context.getString(R.string.notification_live_minutes_until_end, status.minutesToTransition)
                else ->
                    context.getString(R.string.notification_live_minutes_until_dismiss, status.minutesToTransition)
            }
            val infoLine = "${coursePhaseTargetText(context, payload, status)} · ${payload.timeText}"
            builder
                .setCategory(Notification.CATEGORY_PROGRESS)
                .setContentText("$infoLine\n$countdownLine")
            if (Build.VERSION.SDK_INT >= 36) {
                Api36LiveUpdateStyle.applyProgressStyle(context, builder, progress)
            } else {
                builder.setStyle(null).setProgress(100, progress, false)
            }
        }
        if (payload.kind == LiveUpdateKind.TOMORROW) {
            builder
                .addAction(android.app.Notification.Action.Builder(
                    Icon.createWithResource(context, R.drawable.ic_close_light),
                    context.getString(R.string.notification_live_cancel_reminder),
                    actionPendingIntent(
                        context,
                        ACTION_CANCEL_LIVE_UPDATE,
                        1,
                        payload.muteKey,
                        payload.muteUntil
                    )
                ).build())
        } else if (payload.showActions && (superIslandSelected || status.progressPercent == null)) {
            val dndTitle = dndActionTitle(context, isDndEnabled)
            builder
                .addAction(android.app.Notification.Action.Builder(
                    Icon.createWithResource(context, R.drawable.ic_close_light),
                    context.getString(R.string.notification_live_cancel_this_reminder),
                    actionPendingIntent(context, ACTION_CANCEL_LIVE_UPDATE, 1, payload.muteKey, payload.muteUntil)
                ).build())
                .addAction(android.app.Notification.Action.Builder(
                    Icon.createWithResource(context, R.drawable.ic_moon_light),
                    dndTitle,
                    dndActionPendingIntent(context, payload.muteKey, payload.muteUntil)
                ).build())
        }
        if (!superIslandSelected) {
            runCatching {
                builder.javaClass
                    .getMethod("setRequestPromotedOngoing", java.lang.Boolean.TYPE)
                    .invoke(builder, true)
                Log.d(TAG, "setRequestPromotedOngoing called")
            }.onFailure {
                Log.w(TAG, "setRequestPromotedOngoing unavailable: ${it.javaClass.simpleName}")
            }
            builder.extras.putBoolean("android.requestPromotedOngoing", true)
            // Plain short text remains visible on ColorOS; never delegate the chip to a chronometer.
            runCatching {
                builder.javaClass
                    .getMethod("setShortCriticalText", CharSequence::class.java)
                    .invoke(builder, shortText)
            }.recoverCatching {
                builder.javaClass
                    .getMethod("setShortCriticalText", String::class.java)
                    .invoke(builder, shortText.toString())
            }
            builder.extras.putCharSequence("android.shortCriticalText", shortText)
        }
        builder.extras.putString(EXTRA_LIVE_UPDATE_IDENTITY, notificationIdentity)
        return builder.build().also { notification ->
            XiaomiSuperIsland.decorate(context, notification, payload, status, shortText.toString())
            val promotable = runCatching {
                notification.javaClass
                    .getMethod("hasPromotableCharacteristics")
                    .invoke(notification) as? Boolean
            }.getOrNull()
            val requested = notification.extras.getBoolean("android.requestPromotedOngoing", false)
            val promotionAllowed = canPostPromotedLiveUpdates(context)
            Log.d(
                TAG,
                "live update built: promotable=$promotable, requested=$requested, " +
                    "promotionAllowed=$promotionAllowed, flags=${notification.flags}, " +
                    "style=${notification.extras.getString("android.template")}"
            )
        }
    }

    private fun formatEpochTime(epochMillis: Long): String =
        Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).toLocalTime()
            .format(DateTimeFormatter.ofPattern("HH:mm"))

    private fun localizedTomorrowStartText(context: Context, payload: LiveUpdatePayload): String {
        val raw = payload.tomorrowStartTimeText()
        return if (raw != null) context.getString(R.string.notification_live_starts_at, raw) else payload.timeText
    }

    private fun localizedTomorrowDetail(context: Context, payload: LiveUpdatePayload): String {
        val firstCourseSummary = payload.tomorrowFirstCourseName?.let { name ->
            listOf(context.getString(R.string.notification_live_first_class, name), payload.location)
                .filter(String::isNotBlank)
                .joinToString(" · ")
        } ?: payload.location
        return listOf(
            context.getString(R.string.notification_live_check_alarm),
            localizedTomorrowStartText(context, payload),
            firstCourseSummary
        ).filter(String::isNotBlank).joinToString(" · ")
    }

    private fun coursePhaseTargetText(
        context: Context,
        payload: LiveUpdatePayload,
        status: LiveUpdateStatus
    ): String {
        val transition = status.nextTransitionAtMillis
        if (transition == null) {
            return when (status.phase) {
                LiveUpdatePhase.BREAK -> context.getString(R.string.notification_live_break)
                LiveUpdatePhase.IN_CLASS -> when (payload.kind) {
                    LiveUpdateKind.EXAM -> context.getString(R.string.notification_live_in_exam)
                    LiveUpdateKind.TODO -> context.getString(R.string.notification_live_in_todo)
                    else -> context.getString(R.string.notification_live_in_class)
                }
                else -> payload.timeText
            }
        }
        val time = formatEpochTime(transition)
        return when (status.phase) {
            LiveUpdatePhase.BREAK -> context.getString(R.string.notification_live_class_at, time)
            LiveUpdatePhase.IN_CLASS -> {
                if (payload.kind == LiveUpdateKind.EXAM || payload.kind == LiveUpdateKind.TODO) {
                    context.getString(R.string.notification_live_end_at, time)
                } else if (status.transitionKind == LiveUpdateTransitionKind.BREAK_START) {
                    context.getString(R.string.notification_live_break_at, time)
                } else {
                    context.getString(R.string.notification_live_dismiss_at, time)
                }
            }
            else -> payload.timeText
        }
    }

    private fun courseCardStatusText(
        context: Context,
        payload: LiveUpdatePayload,
        status: LiveUpdateStatus
    ): String = when (status.phase) {
        LiveUpdatePhase.BEFORE_CLASS -> when (payload.kind) {
            LiveUpdateKind.EXAM -> if (status.minutesToTransition <= 0) {
                context.getString(R.string.notification_live_ready_for_exam)
            } else {
                context.getString(R.string.notification_live_minutes_until_exam, status.minutesToTransition)
            }
            LiveUpdateKind.TODO -> if (status.minutesToTransition <= 0) {
                context.getString(R.string.notification_live_ready_for_todo)
            } else {
                context.getString(R.string.notification_live_minutes_until_todo, status.minutesToTransition)
            }
            else -> if (status.minutesToTransition <= 0) {
                context.getString(R.string.notification_live_ready_for_class)
            } else {
                context.getString(R.string.notification_live_minutes_left, status.minutesToTransition)
            }
        }
        LiveUpdatePhase.IN_CLASS,
        LiveUpdatePhase.BREAK -> context.getString(
            R.string.notification_live_detail_minutes,
            coursePhaseTargetText(context, payload, status),
            status.minutesToTransition
        )
        LiveUpdatePhase.FINISHED -> when (payload.kind) {
            LiveUpdateKind.EXAM -> context.getString(R.string.notification_live_exam_finished)
            LiveUpdateKind.TODO -> context.getString(R.string.notification_live_todo_finished)
            else -> context.getString(R.string.notification_live_finished)
        }
        LiveUpdatePhase.TOMORROW -> context.getString(R.string.notification_live_tomorrow_status)
    }

    private fun liveUpdateChipText(
        context: Context,
        mode: LiveUpdateChipTextMode,
        courseName: String,
        placeText: String,
        minutesLeft: Int
    ): CharSequence = when (mode) {
        LiveUpdateChipTextMode.COUNTDOWN -> liveUpdateCountdownChipText(context, minutesLeft)
        LiveUpdateChipTextMode.LOCATION -> placeText
        LiveUpdateChipTextMode.SHORT,
        LiveUpdateChipTextMode.NORMAL -> courseName
    }

    private fun liveUpdateCountdownChipText(context: Context, minutesLeft: Int): String =
        context.getString(R.string.notification_live_chip_minutes, minutesLeft.coerceAtLeast(0))

    private fun actionPendingIntent(context: Context, action: String, requestCode: Int, muteKey: String, muteUntil: String): PendingIntent {
        val intent = AppComponentNames.intentFor(context, AppComponentNames.LiveUpdateActionReceiver)
            .setAction(action)
            .putExtra("muteKey", muteKey)
            .putExtra("muteUntil", muteUntil)
            .addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        return PendingIntent.getBroadcast(context, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun dndActionPendingIntent(context: Context, muteKey: String, muteUntil: String): PendingIntent {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager?.isNotificationPolicyAccessGranted == true) {
            return actionPendingIntent(context, ACTION_TOGGLE_DND, 2, muteKey, muteUntil)
        }
        // A notification action must open Settings directly. Routing through a BroadcastReceiver
        // is a notification trampoline and is blocked on modern Android releases.
        val settingsIntent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            context,
            20260825,
            settingsIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun dndActionTitle(context: Context, isDndEnabled: () -> Boolean): String {
        val manager = context.getSystemService(NotificationManager::class.java)
        return when {
            manager?.isNotificationPolicyAccessGranted != true -> context.getString(R.string.notification_live_dnd_grant)
            isDndEnabled() -> context.getString(R.string.notification_live_dnd_off)
            else -> context.getString(R.string.notification_live_dnd_on)
        }
    }

    fun canPostPromotedLiveUpdates(context: Context): Boolean? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) return null
        return context.getSystemService(NotificationManager::class.java)
            ?.canPostPromotedNotifications()
            ?: false
    }

}

private object Api36LiveUpdateStyle {
    @RequiresApi(36)
    fun applyProgressStyle(context: Context, builder: Notification.Builder, progress: Int) {
        builder.setStyle(
            Notification.ProgressStyle()
                // 参照 llpower 的写法：用单个白色小圆点作为 tracker 图标，
                // 不再叠加 Point，避免进度条上出现两个重叠的进度图示。
                .setProgressTrackerIcon(
                    Icon.createWithResource(context, R.drawable.ic_live_dot)
                )
                .setProgressSegments(listOf(
                    Notification.ProgressStyle.Segment(100)
                ))
                .setProgress(progress)
        )
    }
}
