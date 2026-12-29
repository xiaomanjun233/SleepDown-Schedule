package com.xiaomanjun.sleepdownschedule.feature.experimental

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.res.Resources
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.core.os.BundleCompat
import com.xiaomanjun.sleepdownschedule.BuildConfig
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.identity.currentLiveUpdateIconResId
import com.xiaomanjun.sleepdownschedule.core.identity.matchesAppNotificationIcon
import com.xiaomanjun.sleepdownschedule.domain.reminder.LiveUpdateKind
import com.xiaomanjun.sleepdownschedule.domain.reminder.LiveUpdatePayload
import com.xiaomanjun.sleepdownschedule.domain.reminder.LiveUpdatePhase
import com.xiaomanjun.sleepdownschedule.domain.reminder.LiveUpdateStatus
import com.xiaomanjun.sleepdownschedule.domain.reminder.LiveUpdateTransitionKind
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicLong

/** Xiaomi focus notification metadata, isolated from the ordinary notification path. */
internal object XiaomiSuperIsland {
    private const val Prefs = "experimental_notification_modes"
    private const val Enabled = "xiaomi_super_island_enabled"
    private const val PreviewUntil = "xiaomi_island_preview_until"
    private const val LeftMode = "xiaomi_island_left_mode"
    private const val RightMode = "xiaomi_island_right_mode"
    private const val AodMode = "xiaomi_island_aod_mode"
    private const val ExpandGlow = "xiaomi_island_expand_glow"
    private const val Sequence = "xiaomi_island_sequence"
    const val ChannelId = "course_reminder_island"
    private const val FocusParameter = "miui.focus.param"
    private const val FocusPictures = "miui.focus.pics"
    private const val SmallPicture = "miui.focus.pic_small"
    const val DndActionKey = "miui.focus.action_dnd"
    private val sequence = AtomicLong(System.currentTimeMillis())
    private val appIconPictureKeys = listOf(
        "miui.focus.pic_app_icon", "miui.focus.pic_app_icon_dark", SmallPicture, "miui.focus.pic_small_dark"
    )

    fun isXiaomiDevice(manufacturer: String, brand: String): Boolean =
        listOf(manufacturer, brand).any { value ->
            value.equals("xiaomi", true) || value.equals("redmi", true) || value.equals("poco", true)
        }

    fun isSystemSupported(): Boolean = runCatching {
        val systemProperties = Class.forName("android.os.SystemProperties")
        systemProperties.getMethod("getBoolean", String::class.java, Boolean::class.javaPrimitiveType)
            .invoke(null, "persist.sys.feature.island", false) as Boolean
    }.getOrDefault(false)

    /** Xiaomi exposes this switch separately from Android's notification permission. */
    fun focusPermission(context: Context): Boolean? = runCatching {
        val extras = Bundle().apply { putString("package", context.packageName) }
        context.contentResolver.call(
            Uri.parse("content://miui.statusbar.notification.public"),
            "canShowFocus", null, extras
        )?.takeIf { it.containsKey("canShowFocus") }?.getBoolean("canShowFocus")
    }.getOrNull()

    fun isSelected(context: Context): Boolean = BuildConfig.SLEEPDOWN_EXPERIMENTAL_FEATURES &&
        isXiaomiDevice(Build.MANUFACTURER.orEmpty(), Build.BRAND.orEmpty()) &&
        context.getSharedPreferences(Prefs, Context.MODE_PRIVATE).getBoolean(Enabled, false)

    fun isEnabled(context: Context): Boolean = isSelected(context) && hasPrivilege(context)

    fun hasPrivilege(context: Context): Boolean =
        XiaomiShizukuBridge.isAuthorized() || XiaomiRootBridge.isAuthorized(context)

    internal data class Options(
        val left: Int = 0,
        val right: Int = 1,
        val aod: Int = 0,
        val expandGlow: Boolean = true
    )

    fun options(context: Context): Options = context.getSharedPreferences(Prefs, Context.MODE_PRIVATE).run {
        Options(
            left = getInt(LeftMode, 0).coerceIn(0, 2),
            right = getInt(RightMode, 1).coerceIn(0, 2),
            aod = getInt(AodMode, 0).coerceIn(0, 1),
            expandGlow = getBoolean(ExpandGlow, true)
        )
    }

    fun setLeft(context: Context, mode: Int) {
        context.getSharedPreferences(Prefs, Context.MODE_PRIVATE).edit().putInt(LeftMode, mode.coerceIn(0, 2)).apply()
    }

    fun setRight(context: Context, mode: Int) {
        context.getSharedPreferences(Prefs, Context.MODE_PRIVATE).edit().putInt(RightMode, mode.coerceIn(0, 2)).apply()
    }

    fun setAod(context: Context, mode: Int) {
        context.getSharedPreferences(Prefs, Context.MODE_PRIVATE).edit().putInt(AodMode, mode.coerceIn(0, 1)).apply()
    }

    fun setExpandGlow(context: Context, enabled: Boolean) {
        context.getSharedPreferences(Prefs, Context.MODE_PRIVATE).edit().putBoolean(ExpandGlow, enabled).apply()
    }

    fun setEnabled(context: Context, enabled: Boolean): Boolean {
        val accepted = enabled && BuildConfig.SLEEPDOWN_EXPERIMENTAL_FEATURES &&
            isXiaomiDevice(Build.MANUFACTURER.orEmpty(), Build.BRAND.orEmpty())
        context.getSharedPreferences(Prefs, Context.MODE_PRIVATE).edit()
            .putBoolean(Enabled, accepted)
            .apply { if (!accepted) remove(PreviewUntil) }
            .apply()
        return accepted
    }

    fun ensureChannel(context: Context) {
        if (!isEnabled(context)) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(NotificationChannel(
            ChannelId, context.getString(R.string.notification_channel_super_island), NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notification_channel_super_island_desc)
            setShowBadge(true)
            // An app-managed course DND rule must not suppress its own island.
            if (manager.isNotificationPolicyAccessGranted) setBypassDnd(true)
        })
    }

    fun markPreview(context: Context, expiresAtMillis: Long) {
        context.getSharedPreferences(Prefs, Context.MODE_PRIVATE).edit()
            .putLong(PreviewUntil, expiresAtMillis).apply()
    }

    fun hasActivePreview(context: Context): Boolean = isEnabled(context) &&
        context.getSharedPreferences(Prefs, Context.MODE_PRIVATE)
            .getLong(PreviewUntil, 0L) > System.currentTimeMillis()

    fun clearPreview(context: Context) {
        context.getSharedPreferences(Prefs, Context.MODE_PRIVATE).edit().remove(PreviewUntil).apply()
    }

    fun isShizukuRunning(): Boolean = XiaomiShizukuBridge.isRunning()
    fun isShizukuAuthorized(): Boolean = XiaomiShizukuBridge.isAuthorized()
    fun observeShizukuState(onChanged: () -> Unit): () -> Unit = XiaomiShizukuBridge.observeState(onChanged)
    fun requestShizukuPermission(onResult: (Boolean) -> Unit) = XiaomiShizukuBridge.requestPermission(onResult)
    fun restoreInterruptedBypass(context: Context): Boolean {
        val shizukuRestored = XiaomiShizukuBridge.restoreIfInterrupted(context)
        val rootRestored = XiaomiRootBridge.restoreIfInterrupted(context)
        return shizukuRestored && rootRestored
    }
    fun isRootAuthorized(context: Context): Boolean = XiaomiRootBridge.isAuthorized(context)
    fun requestRootAuthorization(context: Context): Boolean = XiaomiRootBridge.requestAuthorization(context)

    fun post(context: Context, notification: Notification, action: () -> Unit): Boolean {
        return if (isEnabled(context) && notification.extras.containsKey(FocusParameter)) {
            if (XiaomiShizukuBridge.isAuthorized()) XiaomiShizukuBridge.postWithTemporaryBypass(context, action)
            else XiaomiRootBridge.postWithTemporaryBypass(context, action)
        } else { action(); true }
    }

    fun decorate(
        context: Context,
        notification: Notification,
        payload: LiveUpdatePayload,
        status: LiveUpdateStatus,
        shortText: String,
        actionTitle: String = context.getString(R.string.notification_live_dnd_on)
    ) {
        if (!isEnabled(context)) return
        notification.extras.putString(FocusParameter, parameters(
            payload, status, shortText, System.currentTimeMillis(), options(context), actionTitle,
            nextSequence(context), context.resources
        ))
        notification.extras.putBundle(FocusPictures, iconPictures(context, currentLiveUpdateIconResId(context)))
    }

    internal fun refreshedIconExtras(context: Context, notification: Notification, iconResId: Int): Bundle? {
        if (!BuildConfig.SLEEPDOWN_EXPERIMENTAL_FEATURES || notification.channelId != ChannelId) return null
        val extras = notification.extras
        val raw = extras.getString(FocusParameter) ?: return null
        val pictures = extras.getBundle(FocusPictures)
        if (pictures != null && appIconPictureKeys.all { key ->
                BundleCompat.getParcelable(pictures, key, Icon::class.java).matchesAppNotificationIcon(context, iconResId)
            }) return null
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        val parameters = root.optJSONObject("param_v2") ?: return null
        parameters.put("sequence", nextSequence(context, parameters.optLong("sequence")))
        return Bundle().apply {
            putBundle(FocusPictures, iconPictures(context, iconResId, pictures))
            putString(FocusParameter, root.toString())
        }
    }

    private fun iconPictures(context: Context, iconResId: Int, previous: Bundle? = null): Bundle {
        val icon = Icon.createWithResource(context, iconResId)
        return (previous?.let(::Bundle) ?: Bundle()).apply {
            appIconPictureKeys.forEach { key -> putParcelable(key, icon) }
        }
    }

    private fun nextSequence(context: Context, after: Long = 0L): Long = synchronized(sequence) {
        val prefs = context.getSharedPreferences(Prefs, Context.MODE_PRIVATE)
        val next = maxOf(sequence.get(), prefs.getLong(Sequence, 0L), System.currentTimeMillis(), after) + 1L
        sequence.set(next)
        prefs.edit().putLong(Sequence, next).commit()
        next
    }

    internal fun parameters(
        payload: LiveUpdatePayload,
        status: LiveUpdateStatus,
        shortText: String,
        nowMillis: Long = System.currentTimeMillis(),
        options: Options = Options(),
        actionTitle: String = "开启勿扰",
        sequenceValue: Long = sequence.incrementAndGet(),
        resources: Resources? = null
    ): String {
        val beforeClass = status.phase == LiveUpdatePhase.BEFORE_CLASS
        val timerAt = status.nextTransitionAtMillis?.takeIf {
            it > nowMillis && status.phase in setOf(
                LiveUpdatePhase.BEFORE_CLASS, LiveUpdatePhase.IN_CLASS, LiveUpdatePhase.BREAK
            )
        }
        val timerTarget = when (status.phase) {
            LiveUpdatePhase.BEFORE_CLASS -> when (payload.kind) {
                LiveUpdateKind.EXAM -> resources?.getString(R.string.notification_island_target_exam) ?: "开考"
                LiveUpdateKind.TODO -> resources?.getString(R.string.notification_island_target_todo) ?: "开始"
                else -> resources?.getString(R.string.notification_island_target_class) ?: "上课"
            }
            LiveUpdatePhase.BREAK ->
                resources?.getString(R.string.notification_island_target_class) ?: "上课"
            LiveUpdatePhase.IN_CLASS -> when {
                payload.kind == LiveUpdateKind.EXAM || payload.kind == LiveUpdateKind.TODO ->
                    resources?.getString(R.string.notification_island_target_end) ?: "结束"
                status.transitionKind == LiveUpdateTransitionKind.BREAK_START ||
                    (status.transitionKind == null && timerAt != payload.endAtMillis()) ->
                    resources?.getString(R.string.notification_island_target_break) ?: "课间"
                else ->
                    resources?.getString(R.string.notification_island_target_dismiss) ?: "下课"
            }
            else -> ""
        }
        val tomorrow = payload.kind == LiveUpdateKind.TOMORROW
        val courseName = when {
            tomorrow && resources != null && payload.tomorrowCourseCount > 0 ->
                resources.getString(R.string.notification_live_tomorrow_title, payload.tomorrowCourseCount)
            else -> payload.name.ifBlank { shortText }
        }
        val localizedTimeText = if (tomorrow && resources != null) {
            payload.tomorrowStartTimeText()?.let { resources.getString(R.string.notification_live_starts_at, it) }
                ?: payload.timeText
        } else {
            payload.timeText
        }
        val location = payload.location.takeUnless { tomorrow && payload.tomorrowFirstCourseName == null }.orEmpty()
        val inClass = status.phase == LiveUpdatePhase.IN_CLASS
        val rightTimer = timerAt != null && (inClass || options.right == 2)
        val islandStatus = when (status.phase) {
            LiveUpdatePhase.BEFORE_CLASS -> location
            LiveUpdatePhase.IN_CLASS -> when (payload.kind) {
                LiveUpdateKind.EXAM -> resources?.getString(R.string.notification_live_in_exam) ?: "考试中"
                LiveUpdateKind.TODO -> resources?.getString(R.string.notification_live_in_todo) ?: "进行中"
                else -> resources?.getString(R.string.notification_live_in_class) ?: "已上课"
            }
            LiveUpdatePhase.BREAK -> resources?.getString(R.string.notification_live_break) ?: "课间"
            LiveUpdatePhase.FINISHED -> when (payload.kind) {
                LiveUpdateKind.EXAM -> resources?.getString(R.string.notification_live_exam_finished) ?: "考试已结束"
                LiveUpdateKind.TODO -> resources?.getString(R.string.notification_live_todo_finished) ?: "待办已结束"
                else -> resources?.getString(R.string.notification_live_finished) ?: "已下课"
            }
            LiveUpdatePhase.TOMORROW -> resources?.getString(R.string.notification_live_tomorrow_chip) ?: "明日课程"
        }
        // The left text component cannot run a system timer. Show the next milestone there;
        // the expanded card and optional right digit component own the live countdown.
        val nextMilestoneText = if (timerAt != null) {
            resources?.getString(R.string.notification_island_until_prefix, timerTarget) ?: "距$timerTarget"
        } else {
            islandStatus
        }
        val islandText: (Int) -> String = { mode -> when (mode) {
            0 -> courseName
            1 -> location.ifBlank { courseName }
            else -> nextMilestoneText
        } }
        val leftText = if (inClass) courseName else islandText(options.left)
        val rightText = if (tomorrow) localizedTimeText else islandText(options.right)
        val aodText = if (options.aod == 1) location.ifBlank { courseName } else courseName
        val left = JSONObject().put("type", 1).put("textInfo", JSONObject()
            .put("title", leftText).put("content", "")
            .put("showHighlightColor", false).put("narrowFont", false))
        val bigIsland = JSONObject().put("templateNo", if (rightTimer) 6 else 2)
            .put("imageTextInfoLeft", left)
            .put("textInfo", JSONObject().put("frontTitle", "")
                .put("title", if (rightTimer) "" else rightText)
                .put("content", "")
                .put("showHighlightColor", false).put("narrowFont", false))
        if (rightTimer) {
            val digitLabel = if (inClass) {
                resources?.getString(R.string.notification_island_after_prefix, timerTarget) ?: "后$timerTarget"
            } else {
                timerTarget
            }
            bigIsland.put("sameWidthDigitInfo", JSONObject()
                .put("content", digitLabel)
                .put("showHighlightColor", false)
                .put("timerInfo", timerInfo(timerAt, nowMillis)))
        }
        val island = JSONObject()
            .put("islandProperty", 1)
            .put("islandTimeout", payload.expiresAtMillis.takeIf { it > nowMillis }
                ?.let { ((it - nowMillis + 999L) / 1000L).coerceIn(60L, 43_200L).toInt() }
                ?: 3600)
            .put("bigIslandArea", bigIsland)
            .put("smallIslandArea", JSONObject().put("picInfo", JSONObject()
                .put("type", 1).put("pic", SmallPicture)
                .put("picDark", "miui.focus.pic_small_dark")))
        val detail = if (tomorrow) {
            val firstCourseText = payload.tomorrowFirstCourseName?.let {
                resources?.getString(R.string.notification_live_first_class, it) ?: "第一节：$it"
            } ?: payload.location
            listOf(firstCourseText, localizedTimeText)
        } else {
            listOf(payload.timeText, location)
        }.filter(String::isNotBlank).joinToString(" · ")
        val card = JSONObject()
            .put("type", 2).put("title", courseName).put("content", detail)
            .put("subTitle", "").put("extraTitle", "").put("specialTitle", "")
            .put("subContent", "").put("picFunction", "")
            .put("showDivider", true).put("showContentDivider", false)
            .put("colorTitle", "#111111").put("colorTitleDark", "#ffffff")
            .put("colorContent", "#333333").put("colorContentDark", "#cccccc")
        val hintStatusText = when {
            resources == null -> status.statusText
            status.phase == LiveUpdatePhase.TOMORROW -> resources.getString(R.string.notification_live_tomorrow_status)
            beforeClass -> when (payload.kind) {
                LiveUpdateKind.EXAM -> if (status.minutesToTransition <= 0) {
                    resources.getString(R.string.notification_live_ready_for_exam)
                } else {
                    resources.getString(R.string.notification_live_minutes_until_exam, status.minutesToTransition)
                }
                LiveUpdateKind.TODO -> if (status.minutesToTransition <= 0) {
                    resources.getString(R.string.notification_live_ready_for_todo)
                } else {
                    resources.getString(R.string.notification_live_minutes_until_todo, status.minutesToTransition)
                }
                else -> if (status.minutesToTransition <= 0) {
                    resources.getString(R.string.notification_live_ready_for_class)
                } else {
                    resources.getString(R.string.notification_live_minutes_until_class, status.minutesToTransition)
                }
            }
            else -> status.statusText
        }
        val hint = JSONObject()
            .put("type", 2)
            .put("content", when {
                timerAt != null -> if (beforeClass) {
                    when (payload.kind) {
                        LiveUpdateKind.EXAM -> resources?.getString(R.string.notification_island_hint_exam_soon) ?: "即将开考"
                        LiveUpdateKind.TODO -> resources?.getString(R.string.notification_island_hint_todo_soon) ?: "即将开始"
                        else -> resources?.getString(R.string.notification_island_hint_soon) ?: "即将上课"
                    }
                } else {
                    resources?.getString(R.string.notification_island_hint_until, timerTarget) ?: "距离$timerTarget"
                }
                status.phase == LiveUpdatePhase.TOMORROW -> hintStatusText
                beforeClass -> hintStatusText
                else -> resources?.getString(R.string.notification_island_hint_now) ?: "现在"
            })
            .put("title", if (timerAt != null) "" else islandStatus)
            .put("subContent", if (location.isBlank()) "" else {
                resources?.getString(R.string.notification_island_location_label) ?: "地点"
            })
            .put("subTitle", location)
            .put("colorContent", "#666666").put("colorContentDark", "#aaaaaa")
            .put("colorTitle", "#222222").put("colorTitleDark", "#eeeeee")
            .put("colorSubContent", "#666666").put("colorSubContentDark", "#aaaaaa")
            .put("colorSubTitle", "#222222").put("colorSubTitleDark", "#eeeeee")
            .put("actionInfo", JSONObject()
                .put("actionTitle", actionTitle)
                .put("action", DndActionKey))
            .put("timerInfo", timerInfo(timerAt, nowMillis))
        val parameters = JSONObject()
            .put("protocol", 1)
            .put("business", "course_reminder")
            .put("enableFloat", beforeClass)
            .put("updatable", true)
            .put("outEffectSrc", if (options.expandGlow) "outer_glow" else "")
            .put("aodTitle", aodText)
            .put("reopen", "reopen")
            .put("sequence", sequenceValue)
            .put("baseInfo", card)
            .put("picInfo", JSONObject().put("type", 1).put("pic", ""))
            .put("hintInfo", hint)
            .put("param_island", island)
        if (!beforeClass) parameters.put("islandFirstFloat", true)
        return JSONObject().put("param_v2", parameters).toString()
    }

    private fun timerInfo(timerAt: Long?, nowMillis: Long): JSONObject = JSONObject().apply {
        put("timerType", if (timerAt != null) -1 else 0)
        put("timerWhen", timerAt ?: 0L)
        put("timerTotal", 0L)
        put("timerSystemCurrent", if (timerAt != null) nowMillis else 0L)
    }
}

/** Binder getters return an effective ALLOW/DENY rule; DEFAULT is retained for OEM variants. */
internal fun isKnownIslandFirewallRule(rule: Int?): Boolean = rule != null && rule in 0..2
