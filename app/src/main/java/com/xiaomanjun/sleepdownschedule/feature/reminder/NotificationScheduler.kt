package com.xiaomanjun.sleepdownschedule.feature.reminder

import com.xiaomanjun.sleepdownschedule.BuildConfig
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.identity.AppComponentNames
import com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleWeekForDateOrNull
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.CourseItemType
import com.xiaomanjun.sleepdownschedule.model.LiveUpdateChipTextMode
import com.xiaomanjun.sleepdownschedule.model.NotificationMode
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.xiaomanjun.sleepdownschedule.core.identity.currentLiveUpdateIconResId
import com.xiaomanjun.sleepdownschedule.core.identity.usesAppNotificationIcon
import com.xiaomanjun.sleepdownschedule.core.identity.withUpdatedAppNotificationIcon
import com.xiaomanjun.sleepdownschedule.core.lifecycle.ApplicationScopeOwner
import com.xiaomanjun.sleepdownschedule.data.repository.ScheduleDataOwner
import com.xiaomanjun.sleepdownschedule.domain.reminder.LiveUpdateKind
import com.xiaomanjun.sleepdownschedule.domain.reminder.LiveUpdatePayload
import com.xiaomanjun.sleepdownschedule.domain.reminder.LiveUpdatePhase
import com.xiaomanjun.sleepdownschedule.domain.reminder.LiveUpdateSegment
import com.xiaomanjun.sleepdownschedule.feature.coloros.ColorOSCourseExperiment
import com.xiaomanjun.sleepdownschedule.feature.experimental.XiaomiSuperIsland
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

object NotificationScheduler {
    private const val TAG = "SleepDownLiveUpdate"
    private const val CHANNEL_ID = LiveUpdateNotificationRenderer.CHANNEL_ID
    private const val KEY_REQUEST_CODES = "request_codes"
    private const val KEY_SCHEDULE_SIGNATURE = "schedule_signature"
    private const val KEY_MUTED_COURSE = "muted_course"
    private const val KEY_MUTED_UNTIL = "muted_until"
    private const val LIVE_UPDATE_ID = 20260522
    private const val LIVE_UPDATE_ALTERNATE_ID = 20260523
    private const val SUPER_ISLAND_ID = 20260524
    private const val SUPER_ISLAND_ALTERNATE_ID = 20260525
    private const val EXTRA_LIVE_UPDATE_IDENTITY = LiveUpdateNotificationRenderer.EXTRA_LIVE_UPDATE_IDENTITY
    private const val EXTRA_ISLAND_PREVIEW = LiveUpdateNotificationRenderer.EXTRA_ISLAND_PREVIEW
    private const val SUPER_ISLAND_TEST_ID = 20261008
    private const val SUPER_ISLAND_TEST_ALTERNATE_ID = 20261009
    private val liveUpdatePostLock = Any()
    private val refreshMutex = Mutex()
    val ACTION_CANCEL_LIVE_UPDATE = ReminderAlarmContract.ACTION_CANCEL_LIVE_UPDATE
    val ACTION_TOGGLE_DND = ReminderAlarmContract.ACTION_TOGGLE_DND
    val ACTION_START_LIVE_UPDATE_SERVICE = ReminderAlarmContract.ACTION_START_LIVE_UPDATE_SERVICE
    val ACTION_STOP_LIVE_UPDATE_SERVICE = ReminderAlarmContract.ACTION_STOP_LIVE_UPDATE_SERVICE
    val ACTION_COURSE_REMINDER = ReminderAlarmContract.ACTION_COURSE_REMINDER
    val ACTION_REFRESH_COURSE_ALARMS = ReminderAlarmContract.ACTION_REFRESH_COURSE_ALARMS
    private const val EXTRA_LIVE_UPDATE_NOTIFICATION = "live_update_notification"
    const val EXTRA_LIVE_UPDATE_NAME = LiveUpdatePayloadCodec.EXTRA_LIVE_UPDATE_NAME
    const val EXTRA_LIVE_UPDATE_TIME = LiveUpdatePayloadCodec.EXTRA_LIVE_UPDATE_TIME
    const val EXTRA_LIVE_UPDATE_LOCATION = LiveUpdatePayloadCodec.EXTRA_LIVE_UPDATE_LOCATION
    const val EXTRA_LIVE_UPDATE_ACTIONS = LiveUpdatePayloadCodec.EXTRA_LIVE_UPDATE_ACTIONS
    const val EXTRA_LIVE_UPDATE_MUTE_KEY = LiveUpdatePayloadCodec.EXTRA_LIVE_UPDATE_MUTE_KEY
    const val EXTRA_LIVE_UPDATE_MUTE_UNTIL = LiveUpdatePayloadCodec.EXTRA_LIVE_UPDATE_MUTE_UNTIL
    const val EXTRA_LIVE_UPDATE_CHIP_MODE = LiveUpdatePayloadCodec.EXTRA_LIVE_UPDATE_CHIP_MODE
    const val EXTRA_LIVE_UPDATE_KIND = LiveUpdatePayloadCodec.EXTRA_LIVE_UPDATE_KIND
    const val EXTRA_LIVE_UPDATE_SEGMENTS = LiveUpdatePayloadCodec.EXTRA_LIVE_UPDATE_SEGMENTS
    const val EXTRA_LIVE_UPDATE_DURING_CLASS = LiveUpdatePayloadCodec.EXTRA_LIVE_UPDATE_DURING_CLASS
    const val EXTRA_LIVE_UPDATE_BREAK_STATUS = LiveUpdatePayloadCodec.EXTRA_LIVE_UPDATE_BREAK_STATUS
    const val EXTRA_LIVE_UPDATE_EXPIRES_AT = LiveUpdatePayloadCodec.EXTRA_LIVE_UPDATE_EXPIRES_AT
    const val EXTRA_LIVE_UPDATE_TOMORROW_COUNT = LiveUpdatePayloadCodec.EXTRA_LIVE_UPDATE_TOMORROW_COUNT
    const val EXTRA_REMINDER_EVENT = ReminderAlarmContract.EXTRA_REMINDER_EVENT
    const val EXTRA_SCHEDULE_ID = ReminderAlarmContract.EXTRA_SCHEDULE_ID

    inline fun withShortWakeLock(context: Context, tagSuffix: String, block: () -> Unit) {
        val powerManager = context.getSystemService(PowerManager::class.java)
        val wakeLock = powerManager?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SleepDown:$tagSuffix")
        runCatching { wakeLock?.acquire(5_000L) }
        try {
            block()
        } finally {
            if (wakeLock?.isHeld == true) {
                runCatching { wakeLock.release() }
            }
        }
    }

    /**
     * Reads the latest active schedule snapshot INSIDE refreshMutex so concurrent refreshes can
     * never install alarms from an older snapshot after a newer snapshot has already committed.
     */
    suspend fun refreshLatest(
        context: Context,
        forceReschedule: Boolean = false
    ) = refreshMutex.withLock {
        val app = context.applicationContext
        val dataOwner = app as? ScheduleDataOwner ?: return@withLock
        val snapshot = withContext(Dispatchers.IO) {
            if (forceReschedule) dataOwner.repository.ensureDefaults()
            dataOwner.repository.activeSnapshot()
        }
        refreshLocked(app, snapshot, forceReschedule)
    }

    suspend fun refreshToday(
        context: Context,
        state: AppState,
        forceReschedule: Boolean = false
    ) = refreshMutex.withLock {
        refreshLocked(context, state, forceReschedule)
    }

    private suspend fun refreshLocked(
        context: Context,
        state: AppState,
        forceReschedule: Boolean
    ) {
        CourseQuietScheduler.refresh(context, state, forceReschedule)
        val effectiveConfig = ColorOSCourseExperiment.suppressLiveUpdate(context, state.config)
        val effectiveState = state.copy(config = effectiveConfig)
        val prefs = context.getSharedPreferences(COURSE_ALARM_PREFS, Context.MODE_PRIVATE)
        val liveUpdatePreferences = LiveUpdatePreferences.read(context)
        val signature = ReminderPlan.scheduleSignature(effectiveState, liveUpdatePreferences = liveUpdatePreferences) +
            "|exact=${canScheduleExactCourseAlarms(context)}"
        val todayIsInTerm = scheduleWeekForDateOrNull(
            effectiveConfig,
            LocalDate.now()
        ) != null
        if (forceReschedule || !todayIsInTerm || prefs.getString(KEY_SCHEDULE_SIGNATURE, null) != signature) {
            // Always clear stale alarms outside the term, even if this process has
            // already seen today's signature before the boundary check was fixed.
            scheduleToday(context, effectiveState, liveUpdatePreferences)
            prefs.edit(commit = true) { putString(KEY_SCHEDULE_SIGNATURE, signature) }
        }
        val anyReminderEnabled = hasAnyReminderEnabled(effectiveConfig, liveUpdatePreferences, effectiveState.courses)
        ReminderRecoveryBridge.updateSchedule(
            context, anyReminderEnabled && effectiveConfig.notificationMode == NotificationMode.LIVE_UPDATE
        )
        if (anyReminderEnabled &&
            effectiveConfig.notificationMode == NotificationMode.LIVE_UPDATE &&
            liveUpdatePreferences.duringClassEnabled && XiaomiSuperIsland.isEnabled(context)
        ) {
            val zone = ZoneId.systemDefault()
            val now = System.currentTimeMillis()
            val payloads = (0L..1L).flatMap { dayOffset ->
                val date = LocalDate.now(zone).plusDays(dayOffset)
                ReminderPlan.coursePayloadsForDate(effectiveState, date, liveUpdatePreferences, zone)
            }
            ReminderRecoveryBridge.scheduleIslandCheckpoint(
                context, ReminderPlan.nextIslandRecoveryAt(now, payloads)
            )
        }
        withContext(Dispatchers.IO) {
            checkImmediateLiveUpdate(context, effectiveState)
        }
    }

    internal fun hasAnyReminderEnabled(
        config: ScheduleConfigEntity,
        preferences: LiveUpdatePreferencesSnapshot,
        courses: List<CourseEntity>,
    ): Boolean = config.notificationsEnabled ||
        preferences.examReminderEnabled ||
        courses.any { it.itemType == CourseItemType.TODO && it.reminderEnabled }

    private data class PlannedAlarmRegistration(
        val trigger: Long,
        val pendingIntent: PendingIntent,
        val key: String,
    )

    internal suspend fun scheduleToday(
        context: Context,
        state: AppState,
        liveUpdatePreferences: LiveUpdatePreferencesSnapshot = LiveUpdatePreferences.read(context)
    ) {
        val config = state.config
        createChannel(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        cancelPreviouslyScheduled(context, alarmManager)
        if (!hasAnyReminderEnabled(config, liveUpdatePreferences, state.courses)) {
            return
        }
        val now = System.currentTimeMillis()
        val scheduleZone = ZoneId.systemDefault()
        val today = LocalDate.now(scheduleZone)
        val cloudHandlesPreClass = ColorOSCourseExperiment.suppressesPreClassLiveUpdate(context)
        val planned = mutableListOf<PlannedAlarmRegistration>()
        ReminderPlan.forEachAlarm(state, liveUpdatePreferences, today, now, scheduleZone, cloudHandlesPreClass) { alarm ->
            planned += buildPayloadAlarmRegistration(context, alarm, config)
        }
        val maintenanceTrigger = today.plusDays(1).atTime(0, 5).atZone(scheduleZone).toInstant().toEpochMilli()
        val maintenanceCode = ReminderPlan.maintenanceCode(today)
        planned += PlannedAlarmRegistration(
            trigger = maintenanceTrigger,
            pendingIntent = PendingIntent.getBroadcast(
                context,
                maintenanceCode,
                AppComponentNames.intentFor(context, AppComponentNames.CourseAlarmReceiver).setAction(ACTION_REFRESH_COURSE_ALARMS),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            ),
            key = "$maintenanceCode|$ACTION_REFRESH_COURSE_ALARMS",
        )
        // Persist the batch manifest BEFORE registering alarms so even a mid-loop crash or error
        // can never leave untracked orphan alarms in AlarmManager.
        val prefs = context.getSharedPreferences(COURSE_ALARM_PREFS, Context.MODE_PRIVATE)
        prefs.edit(commit = true) {
            putString(KEY_REQUEST_CODES, planned.joinToString(",") { it.key })
        }
        val registered = ArrayList<PendingIntent>(planned.size)
        try {
            for (registration in planned) {
                scheduleAlarm(alarmManager, registration.trigger, registration.pendingIntent)
                registered += registration.pendingIntent
            }
        } catch (error: Throwable) {
            registered.forEach { pending -> runCatching { alarmManager.cancel(pending) } }
            prefs.edit(commit = true) {
                remove(KEY_REQUEST_CODES)
                remove(KEY_SCHEDULE_SIGNATURE)
            }
            throw error
        }
        Log.d(TAG, "scheduled ${planned.size} course/live-update alarms through ${today.plusDays(ReminderPlan.HORIZON_DAYS)}")
    }

    private fun scheduleAlarm(alarmManager: AlarmManager, trigger: Long, pending: PendingIntent) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pending)
                Log.w(TAG, "scheduled inexact alarm; exact-alarm access is unavailable trigger=$trigger")
            } else {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pending)
                Log.d(TAG, "scheduled exact alarm trigger=$trigger")
            }
        } catch (error: SecurityException) {
            Log.w(TAG, "exact alarm rejected; using allow-while-idle fallback", error)
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pending)
        }
    }

    private fun checkImmediateLiveUpdate(context: Context, state: AppState) {
        val config = state.config
        if (ColorOSCourseExperiment.suppressesLiveUpdate(context)) {
            cancelLiveUpdateNotifications(context)
            stopLiveUpdateService(context)
            return
        }
        val preferences = LiveUpdatePreferences.read(context)
        if (!hasAnyReminderEnabled(config, preferences, state.courses) ||
            config.notificationMode != NotificationMode.LIVE_UPDATE
        ) {
            Log.d(TAG, "skip immediate live update: disabled or mode=${config.notificationMode}")
            cancelLiveUpdateNotifications(context, includePreview = !XiaomiSuperIsland.hasActivePreview(context))
            stopLiveUpdateService(context)
            return
        }
        if (!canPostNotifications(context)) {
            Log.w(TAG, "skip immediate live update: notification delivery unavailable")
            cancelLiveUpdateNotifications(context)
            stopLiveUpdateService(context)
            return
        }
        val nowMillis = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val cloudHandlesPreClass = ColorOSCourseExperiment.suppressesPreClassLiveUpdate(context)
        val activePayload = ReminderPlan.coursePayloadsForDate(state, today, preferences, zone)
            .filter { payload ->
                !cloudHandlesPreClass ||
                    payload.kind != LiveUpdateKind.COURSE ||
                    (payload.startAtMillis() ?: Long.MAX_VALUE) <= nowMillis
            }
            .let { ReminderPlan.selectImmediateCoursePayload(it, nowMillis, config.notificationLeadMinutes) }
            ?: ReminderPlan.immediateTomorrowPayload(
                state = state,
                preferences = preferences,
                nowMillis = nowMillis,
                zone = zone
            )
        if (activePayload == null) {
            if (isPreviewLiveUpdateRunning(context)) {
                Log.d(TAG, "keep preview live update while app state refreshes")
                return
            }
            Log.d(TAG, "skip immediate live update: no active course or tomorrow reminder")
            cancelLiveUpdateNotifications(context)
            stopLiveUpdateService(context)
            return
        }
        if (isMutedForPayload(context, activePayload, nowMillis)) {
            Log.d(TAG, "skip immediate live update: muted")
            cancelLiveUpdateNotifications(context, includePreview = !XiaomiSuperIsland.hasActivePreview(context))
            stopLiveUpdateService(context)
            return
        }
        // Real courses and test previews use separate slots, so either can update independently.
        startLiveUpdateService(context, activePayload)
    }

    private fun cancelPreviouslyScheduled(context: Context, alarmManager: AlarmManager) {
        val prefs = context.getSharedPreferences(COURSE_ALARM_PREFS, Context.MODE_PRIVATE)
        val keys = prefs.getString(KEY_REQUEST_CODES, "").orEmpty().split(",").filter(String::isNotBlank)
        keys.forEach { key ->
            val requestCode = key.substringBefore('|').toIntOrNull() ?: return@forEach
            val action = key.substringAfter('|', "").ifBlank { null }
            // Old keys have no action. Passing null recreates their original PendingIntent.
            alarmManager.cancel(emptyPendingIntent(context, requestCode, action))
        }
        prefs.edit {remove(KEY_REQUEST_CODES)}
    }

    private fun buildPayloadAlarmRegistration(
        context: Context,
        alarm: ReminderPlan.Alarm,
        config: ScheduleConfigEntity,
    ): PlannedAlarmRegistration {
        val (trigger, requestCode, payload, event) = alarm
        val intent = AppComponentNames.intentFor(context, AppComponentNames.CourseAlarmReceiver)
            .setAction(ACTION_COURSE_REMINDER)
            .putExtra(EXTRA_REMINDER_EVENT, event)
            .putExtra(EXTRA_SCHEDULE_ID, config.id)
            .putExtra("notificationMode", config.notificationMode.name)
            .let { putPayload(it, payload) }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return PlannedAlarmRegistration(
            trigger = trigger,
            pendingIntent = pendingIntent,
            key = "$requestCode|$ACTION_COURSE_REMINDER",
        )
    }

    /**
     * Validates a fired standard-mode alarm against the live active schedule so a course deleted
     * or rescheduled after alarm registration never triggers a stale notification.
     */
    internal suspend fun resolveVerifiedStandardPayload(
        context: Context,
        payload: LiveUpdatePayload?,
        expectedScheduleId: Int,
        today: LocalDate = LocalDate.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): LiveUpdatePayload? {
        val app = context.applicationContext
        val dataOwner = app as? ScheduleDataOwner ?: return payload
        if (payload == null) return null
        val snapshot = withContext(Dispatchers.IO) { dataOwner.repository.activeSnapshot() }
        if (expectedScheduleId > 0 && snapshot.config.id != expectedScheduleId) return null
        if (snapshot.config.notificationMode != NotificationMode.STANDARD) return null
        val prefs = LiveUpdatePreferences.read(app)
        val livePayloads = ReminderPlan.coursePayloadsForDate(snapshot, today, prefs, zone)
        val matched = livePayloads.firstOrNull { it.muteKey == payload.muteKey && it.kind == payload.kind }
            ?: return null
        if (isPayloadMuted(app, matched)) return null
        return matched
    }

    private fun emptyPendingIntent(context: Context, requestCode: Int, action: String?): PendingIntent {
        val intent = AppComponentNames.intentFor(context, AppComponentNames.CourseAlarmReceiver)
        if (action != null) intent.action = action
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    internal fun putPayload(intent: Intent, payload: LiveUpdatePayload): Intent = LiveUpdatePayloadCodec.putPayload(intent, payload)

    internal fun payloadFromIntent(intent: Intent): LiveUpdatePayload? = LiveUpdatePayloadCodec.payloadFromIntent(intent)

    fun createChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notification_channel_course_reminders),
            NotificationManager.IMPORTANCE_DEFAULT
        )
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        XiaomiSuperIsland.ensureChannel(context)
    }

    fun channelId(): String = CHANNEL_ID

    fun liveUpdateId(): Int = LIVE_UPDATE_ID

    internal enum class LiveUpdatePreviewResult {
        POSTED, NOTIFICATIONS_UNAVAILABLE, VENDOR_HANDLES_PREVIEW, DELIVERY_FAILED,
        ISLAND_PRIVILEGE_REQUIRED, ISLAND_FOCUS_REQUIRED
    }

    internal fun showLiveUpdatePreview(context: Context, config: ScheduleConfigEntity): LiveUpdatePreviewResult {
        if (ColorOSCourseExperiment.suppressesLiveUpdate(context)) {
            cancelLiveUpdateNotifications(context)
            stopLiveUpdateService(context)
            return LiveUpdatePreviewResult.VENDOR_HANDLES_PREVIEW
        }
        createChannel(context)
        if (!canPostNotifications(context)) return LiveUpdatePreviewResult.NOTIFICATIONS_UNAVAILABLE
        if (XiaomiSuperIsland.isSelected(context)) {
            if (!XiaomiSuperIsland.hasPrivilege(context)) return LiveUpdatePreviewResult.ISLAND_PRIVILEGE_REQUIRED
            if (XiaomiSuperIsland.focusPermission(context) == false) return LiveUpdatePreviewResult.ISLAND_FOCUS_REQUIRED
            if (context.getSystemService(NotificationManager::class.java)
                    ?.getNotificationChannel(XiaomiSuperIsland.ChannelId)?.importance == NotificationManager.IMPORTANCE_NONE) {
                return LiveUpdatePreviewResult.NOTIFICATIONS_UNAVAILABLE
            }
        }
        // Island tests alternate dedicated slots, producing a fresh focus event without
        // replacing an active course notification.
        stopLiveUpdateService(context)
        if (!XiaomiSuperIsland.isEnabled(context)) cancelLiveUpdateNotifications(context)
        return runCatching { startLiveUpdateService(context, liveUpdatePreviewPayload(config, resources = context.resources)) }
            .onFailure { Log.e(TAG, "live update preview delivery failed", it) }
            .getOrDefault(false)
            .let { posted ->
                if (posted) LiveUpdatePreviewResult.POSTED else LiveUpdatePreviewResult.DELIVERY_FAILED
            }
    }

    internal fun liveUpdatePreviewPayload(
        config: ScheduleConfigEntity,
        now: ZonedDateTime = ZonedDateTime.now(),
        resources: Resources? = null
    ): LiveUpdatePayload {
        val previewMinutes = config.notificationLeadMinutes.coerceIn(1, 30)
        // Keep the date and zone attached: a late-night preview can start and end tomorrow.
        // Reattaching today's date to LocalTime would make it expire as soon as it is posted.
        val start = now
            .plusMinutes(previewMinutes.toLong())
            .withSecond(0)
            .withNano(0)
        val end = start.plusMinutes(45)
        val timeText = "${start.format(DateTimeFormatter.ofPattern("HH:mm"))} - ${end.format(DateTimeFormatter.ofPattern("HH:mm"))}"
        val startMillis = start.toInstant().toEpochMilli()
        val endMillis = end.toInstant().toEpochMilli()
        return LiveUpdatePayload(
            name = resources?.getString(R.string.notification_live_preview_course) ?: "高等数学",
            timeText = timeText,
            location = resources?.getString(R.string.notification_live_preview_location) ?: "教学楼 A101",
            // Mirror the real course reminder so the preview proves whether the action buttons are
            // hidden. The preview keeps its own mute key, so it stays cancellable from the app.
            showActions = config.liveUpdateActionsEnabled,
            muteKey = "preview:${now.toInstant().toEpochMilli()}",
            muteUntil = startMillis.toString(),
            chipTextMode = config.liveUpdateChipTextMode,
            segments = listOf(LiveUpdateSegment(startMillis, endMillis)),
            duringClassEnabled = false,
            expiresAtMillis = startMillis
        )
    }

    fun liveUpdateNotification(context: Context, name: String, timeText: String, location: String, showActions: Boolean, muteKey: String, muteUntil: String, chipTextMode: LiveUpdateChipTextMode): android.app.Notification {
        return liveUpdateNotification(
            context,
            LiveUpdatePayload(
                name = name,
                timeText = timeText,
                location = location,
                showActions = showActions,
                muteKey = muteKey,
                muteUntil = muteUntil,
                chipTextMode = chipTextMode
            )
        )
    }

    internal fun liveUpdateNotification(context: Context, payload: LiveUpdatePayload): Notification =
        LiveUpdateNotificationRenderer.build(context, payload) { LiveUpdateDnd.isEnabled(context) }

    private fun isPreviewLiveUpdateRunning(context: Context): Boolean {
        if (XiaomiSuperIsland.hasActivePreview(context)) return true
        val prefs = context.getSharedPreferences(LiveUpdatePayload.PREFS, Context.MODE_PRIVATE)
        val muteKey = prefs.getString("mute_key", "").orEmpty()
        return muteKey.startsWith("preview:") &&
            prefs.getLong("expires_at", 0L) > System.currentTimeMillis()
    }

    private fun isMutedForPayload(
        context: Context,
        payload: LiveUpdatePayload,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        val prefs = context.getSharedPreferences(COURSE_ALARM_PREFS, Context.MODE_PRIVATE)
        val key = prefs.getString(KEY_MUTED_COURSE, null) ?: return false
        val storedUntil = prefs.getString(KEY_MUTED_UNTIL, null) ?: return false
        val active = storedUntil.toLongOrNull()?.let { nowMillis < it } ?: run {
            // Compatibility with reminders muted by builds that stored only a LocalTime.
            val until = runCatching { LocalTime.parse(storedUntil) }.getOrNull() ?: return false
            LocalTime.now().isBefore(until)
        }
        if (!active) {
            prefs.edit {remove(KEY_MUTED_COURSE).remove(KEY_MUTED_UNTIL)}
            return false
        }
        return key == payload.muteKey
    }

    internal fun isPayloadMuted(context: Context, payload: LiveUpdatePayload): Boolean =
        isMutedForPayload(context, payload)

    fun cancelCurrentLiveUpdate(context: Context, muteKey: String?, muteUntil: String?) {
        if (!muteKey.isNullOrBlank() && !muteUntil.isNullOrBlank()) {
            context.getSharedPreferences(COURSE_ALARM_PREFS, Context.MODE_PRIVATE).edit {
                    putString(KEY_MUTED_COURSE, muteKey)
                    .putString(KEY_MUTED_UNTIL, muteUntil)
                }
        }
        cancelLiveUpdateNotifications(context)
        stopLiveUpdateService(context)
    }

    @SuppressLint("MissingPermission")
    fun refreshLiveUpdateIcon(context: Context) {
        val app = context.applicationContext
        (app as ApplicationScopeOwner).applicationScope.launch(Dispatchers.IO) {
            synchronized(liveUpdatePostLock) {
                val manager = app.getSystemService(NotificationManager::class.java)
                if (manager == null || !manager.areNotificationsEnabled()) return@synchronized
                for (active in manager.activeNotifications) {
                    val notification = active.notification
                    if (!notification.usesAppNotificationIcon() && notification.channelId != XiaomiSuperIsland.ChannelId) continue
                    val updated = updatedLiveUpdateIcon(app, notification) ?: continue
                    try {
                        XiaomiSuperIsland.post(app, updated) { manager.notify(active.tag, active.id, updated) }
                    } catch (error: SecurityException) {
                        Log.w(TAG, "Notification permission changed during icon refresh", error)
                        break
                    }
                }
            }
        }
    }

    internal fun updatedLiveUpdateIcon(context: Context, notification: Notification): Notification? {
        val iconResId = currentLiveUpdateIconResId(context)
        val islandExtras = XiaomiSuperIsland.refreshedIconExtras(context, notification, iconResId)
        return notification.withUpdatedAppNotificationIcon(context, iconResId, islandExtras)
    }

    fun startLiveUpdateService(
        context: Context,
        name: String,
        timeText: String,
        location: String,
        showActions: Boolean,
        muteKey: String,
        muteUntil: String,
        chipTextMode: LiveUpdateChipTextMode
    ) {
        startLiveUpdateService(
            context,
            LiveUpdatePayload(
                name = name,
                timeText = timeText,
                location = location,
                showActions = showActions,
                muteKey = muteKey,
                muteUntil = muteUntil,
                chipTextMode = chipTextMode
            )
        )
    }

    internal fun startLiveUpdateService(context: Context, payload: LiveUpdatePayload): Boolean {
        if (!payload.isPreview() && payload.kind == LiveUpdateKind.COURSE &&
            ColorOSCourseExperiment.suppressesPreClassLiveUpdate(context) &&
            payload.statusAt().phase == LiveUpdatePhase.BEFORE_CLASS) return false
        val notification = liveUpdateNotification(context, payload)
        // Submit while the event receiver still holds its wake lock. Delivery must not wait
        // for the FGS (or its optional minute loop) to be scheduled by an OEM background policy.
        if (!canPostNotifications(context)) return false
        if (XiaomiSuperIsland.isEnabled(context)) {
            // A foreground service immediately reposts the focus notification as ongoing and
            // prevents the Xiaomi float from appearing.
            stopLiveUpdateService(context)
            try {
                if (!postLiveUpdateNotification(context, notification)) return false
                if (payload.isPreview()) {
                    XiaomiSuperIsland.markPreview(context, payload.startAtMillis() ?: 0L)
                }
            } catch (error: SecurityException) {
                Log.w(TAG, "super island rejected: notification permission revoked", error)
                return false
            }
            return true
        }
        try {
            postLiveUpdateNotification(context, notification)
        } catch (error: SecurityException) {
            Log.w(TAG, "live update rejected: notification permission revoked", error)
            return false
        }
        val intent = AppComponentNames.intentFor(context, AppComponentNames.LiveUpdateForegroundService)
            .setAction(ACTION_START_LIVE_UPDATE_SERVICE)
            .putExtra(EXTRA_LIVE_UPDATE_NOTIFICATION, notification)
            .let { putPayload(it, payload) }
        runCatching {
            ContextCompat.startForegroundService(context, intent)
            Log.d(TAG, "startForegroundService requested kind=${payload.kind}")
        }.onFailure {
            Log.w(TAG, "minute refresh service unavailable; event notification already posted", it)
        }
        return true
    }

    @SuppressLint("MissingPermission")
    internal fun postLiveUpdateNotification(
        context: Context,
        notification: Notification,
        attachForeground: ((Int, Notification) -> Unit)? = null
    ) = synchronized(liveUpdatePostLock) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return@synchronized false
        val active = manager.activeNotifications.filter {
            it.id == LIVE_UPDATE_ID || it.id == LIVE_UPDATE_ALTERNATE_ID ||
                it.id == SUPER_ISLAND_ID || it.id == SUPER_ISLAND_ALTERNATE_ID ||
                it.id == SUPER_ISLAND_TEST_ID || it.id == SUPER_ISLAND_TEST_ALTERNATE_ID
        }.sortedByDescending { it.postTime }
        val identity = notification.extras.getString(EXTRA_LIVE_UPDATE_IDENTITY).orEmpty()
        val island = XiaomiSuperIsland.isEnabled(context) &&
            notification.channelId == XiaomiSuperIsland.ChannelId
        val preview = island && notification.extras.getBoolean(EXTRA_ISLAND_PREVIEW)
        val id = if (preview) {
            liveUpdateNotificationSlot(active.filter {
                it.id == SUPER_ISLAND_TEST_ID || it.id == SUPER_ISLAND_TEST_ALTERNATE_ID
            }.map { it.id to it.notification.extras.getString(EXTRA_LIVE_UPDATE_IDENTITY) },
                identity, SUPER_ISLAND_TEST_ID, SUPER_ISLAND_TEST_ALTERNATE_ID)
        } else if (island) {
            liveUpdateNotificationSlot(
                active.filter { it.id == SUPER_ISLAND_ID || it.id == SUPER_ISLAND_ALTERNATE_ID }
                    .map { it.id to it.notification.extras.getString(EXTRA_LIVE_UPDATE_IDENTITY) },
                identity, SUPER_ISLAND_ID, SUPER_ISLAND_ALTERNATE_ID
            )
        } else {
            liveUpdateNotificationSlot(
                active.filter { it.id == LIVE_UPDATE_ID || it.id == LIVE_UPDATE_ALTERNATE_ID }
                    .map { it.id to it.notification.extras.getString(EXTRA_LIVE_UPDATE_IDENTITY) },
                identity, LIVE_UPDATE_ID, LIVE_UPDATE_ALTERNATE_ID
            )
        }
        // A notification built before the icon changed may reach this lock after the refresh.
        val currentNotification = updatedLiveUpdateIcon(context, notification) ?: notification
        logLiveUpdateIcon(context, currentNotification)
        // Post first. Reattach the running foreground service before removing its former slot.
        val delivered = XiaomiSuperIsland.post(context, currentNotification) {
            manager.notify(id, currentNotification)
            attachForeground?.invoke(id, currentNotification)
        }
        (if (preview) listOf(SUPER_ISLAND_TEST_ID, SUPER_ISLAND_TEST_ALTERNATE_ID)
            else listOf(LIVE_UPDATE_ID, LIVE_UPDATE_ALTERNATE_ID, SUPER_ISLAND_ID, SUPER_ISLAND_ALTERNATE_ID))
            .filter { it != id }.forEach(manager::cancel)
        delivered
    }

    internal fun cancelLiveUpdateNotifications(context: Context, includePreview: Boolean = true) = synchronized(liveUpdatePostLock) {
        val manager = NotificationManagerCompat.from(context)
        manager.cancel(LIVE_UPDATE_ID)
        manager.cancel(LIVE_UPDATE_ALTERNATE_ID)
        manager.cancel(SUPER_ISLAND_ID)
        manager.cancel(SUPER_ISLAND_ALTERNATE_ID)
        if (includePreview) {
            XiaomiSuperIsland.clearPreview(context)
            manager.cancel(SUPER_ISLAND_TEST_ID)
            manager.cancel(SUPER_ISLAND_TEST_ALTERNATE_ID)
        }
    }

    internal fun logLiveUpdateIcon(context: Context, notification: Notification) {
        val icon = notification.smallIcon
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            Log.d(TAG, "smallIcon=$icon, appPackage=${context.packageName}")
            return
        }
        val isResource = icon?.type == Icon.TYPE_RESOURCE
        val resId = if (isResource) icon?.resId else null
        val resourcePackage = if (isResource) icon?.resPackage else null
        val resource = resId?.let { runCatching { context.resources.getResourceName(it) }.getOrNull() }
        Log.d(TAG, "smallIcon type=${icon?.type}, resId=$resId, resPackage=$resourcePackage, " +
            "resource=$resource, appPackage=${context.packageName}")
    }

    internal fun canPostNotifications(context: Context): Boolean {
        val runtimePermissionGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!runtimePermissionGranted || !NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            return false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = context.getSystemService(NotificationManager::class.java)
                ?.getNotificationChannel(
                    if (XiaomiSuperIsland.isEnabled(context)) XiaomiSuperIsland.ChannelId else CHANNEL_ID
                )
            if (channel?.importance == NotificationManager.IMPORTANCE_NONE) return false
        }
        return true
    }

    fun notificationSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun canPostPromotedLiveUpdates(context: Context): Boolean? =
        LiveUpdateNotificationRenderer.canPostPromotedLiveUpdates(context)

    fun promotedNotificationSettingsIntent(context: Context): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) return null
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return intent.takeIf {
            context.packageManager.resolveActivity(it, PackageManager.MATCH_DEFAULT_ONLY) != null
        }
    }

    fun canScheduleExactCourseAlarms(context: Context): Boolean =
        ReminderAlarmContract.canScheduleExactCourseAlarms(context)

    fun exactAlarmSettingsIntent(context: Context): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || canScheduleExactCourseAlarms(context)) return null
        return Intent(
            Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun requestReschedule(context: Context) {
        requestRefresh(context, forceReschedule = true)
    }

    fun reopenCurrentIsland(context: Context) {
        if (XiaomiSuperIsland.isEnabled(context)) cancelLiveUpdateNotifications(context)
        requestRefresh(context)
    }

    fun requestRefresh(context: Context, forceReschedule: Boolean = false, onComplete: () -> Unit = {}) {
        val app = context.applicationContext
        if (app !is ApplicationScopeOwner || app !is ScheduleDataOwner) {
            onComplete()
            return
        }
        // Acquire before the receiver returns; goAsync alone does not keep the CPU awake.
        app.applicationScope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                withShortWakeLock(app, "live_update_refresh") {
                    refreshLatest(app, forceReschedule)
                }
            } finally {
                onComplete()
            }
        }
    }

    fun stopLiveUpdateService(context: Context) {
        context.getSharedPreferences(LiveUpdatePayload.PREFS, Context.MODE_PRIVATE)
            .edit {
                clear()
            }
        runCatching {
            context.stopService(AppComponentNames.intentFor(context, AppComponentNames.LiveUpdateForegroundService))
        }
    }

    fun notificationFromIntent(intent: Intent): android.app.Notification? {
        @Suppress("DEPRECATION")
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_LIVE_UPDATE_NOTIFICATION, android.app.Notification::class.java)
        } else {
            intent.getParcelableExtra(EXTRA_LIVE_UPDATE_NOTIFICATION)
        }
    }
}
