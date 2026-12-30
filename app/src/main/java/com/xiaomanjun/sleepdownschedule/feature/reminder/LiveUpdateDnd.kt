package com.xiaomanjun.sleepdownschedule.feature.reminder

import android.app.AutomaticZenRule
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.service.notification.Condition
import android.util.Log
import androidx.core.content.edit
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.identity.AppComponentNames

/** Manual notification action. The automatic class rule has a separate owner and condition. */
internal object LiveUpdateDnd {
    private const val TAG = "SleepDownLiveUpdate"
    private const val KEY_DND_ENABLED_BY_APP = "dnd_enabled_by_app"
    private const val KEY_DND_RULE_ID = "dnd_rule_id"
    private const val KEY_DND_RULE_MIGRATED = "dnd_rule_migrated"
    private const val KEY_DND_PREVIOUS_FILTER = "dnd_previous_filter"
    private const val KEY_DND_APPLIED_FILTER = "dnd_applied_filter"
    private const val KEY_DND_BOOT_COUNT = "dnd_boot_count"
    private const val KEY_DND_OVERRIDDEN = "dnd_overridden"
    private const val DND_RULE_NAME = "SleepDown 课程勿扰"

    fun toggle(context: Context, onChanged: () -> Unit) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager?.isNotificationPolicyAccessGranted == true) {
            val prefs = context.getSharedPreferences(COURSE_ALARM_PREFS, Context.MODE_PRIVATE)
            val enable = !isEnabled(context)
            val changed = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                    runCatching { setApplicationDndRuleState(context, manager, prefs, enable) }
                        .recoverCatching { ruleError ->
                            // Android 15+ scopes this fallback to the app's implicit rule.
                            Log.w(TAG, "Explicit DND rule failed; using platform compatibility rule", ruleError)
                            manager.setInterruptionFilter(
                                if (enable) NotificationManager.INTERRUPTION_FILTER_PRIORITY
                                else NotificationManager.INTERRUPTION_FILTER_ALL
                            )
                        }.getOrThrow()
                } else {
                    setLegacyDndState(context, manager, prefs, enable)
                }
            }.onFailure { Log.w(TAG, "Unable to change course DND state", it) }.isSuccess
            if (changed) {
                prefs.edit { putBoolean(KEY_DND_ENABLED_BY_APP, enable) }
                onChanged()
            }
        } else {
            // Non-notification callers still get a safe fallback. The notification itself uses a
            // direct Activity PendingIntent so it is not subject to trampoline restrictions.
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                )
            }.onFailure { Log.w(TAG, "Unable to open DND access settings", it) }
        }
    }

    private fun legacyDndSession(prefs: android.content.SharedPreferences): LegacyDndSession? {
        if (!prefs.contains(KEY_DND_PREVIOUS_FILTER) || !prefs.contains(KEY_DND_APPLIED_FILTER) ||
            !prefs.contains(KEY_DND_BOOT_COUNT)) return null
        return LegacyDndSession(
            previousFilter = prefs.getInt(KEY_DND_PREVIOUS_FILTER, NotificationManager.INTERRUPTION_FILTER_UNKNOWN),
            appliedFilter = prefs.getInt(KEY_DND_APPLIED_FILTER, NotificationManager.INTERRUPTION_FILTER_UNKNOWN),
            bootCount = prefs.getInt(KEY_DND_BOOT_COUNT, -1),
            overridden = prefs.getBoolean(KEY_DND_OVERRIDDEN, false)
        )
    }

    private fun setLegacyDndState(
        context: Context,
        manager: NotificationManager,
        prefs: android.content.SharedPreferences,
        enabled: Boolean
    ) {
        val currentFilter = manager.currentInterruptionFilter
        val bootCount = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
        if (enabled) {
            val session = LegacyDndSession.start(currentFilter, bootCount)
            // Persist ownership before changing system state so process death cannot lose the snapshot.
            check(prefs.edit()
                .putInt(KEY_DND_PREVIOUS_FILTER, session.previousFilter)
                .putInt(KEY_DND_APPLIED_FILTER, session.appliedFilter)
                .putInt(KEY_DND_BOOT_COUNT, session.bootCount)
                .putBoolean(KEY_DND_OVERRIDDEN, false)
                .putBoolean(KEY_DND_ENABLED_BY_APP, true)
                .commit()) { "Unable to save the previous DND mode" }
            if (currentFilter != session.appliedFilter) manager.setInterruptionFilter(session.appliedFilter)
        } else {
            val restore = legacyDndSession(prefs)?.filterToRestore(currentFilter, bootCount)
            if (restore != null && restore != currentFilter) manager.setInterruptionFilter(restore)
            // Older builds have no snapshot: release ownership without guessing an original mode.
            prefs.edit(commit = true) {
                putBoolean(KEY_DND_ENABLED_BY_APP, false)
                remove(KEY_DND_PREVIOUS_FILTER)
                remove(KEY_DND_APPLIED_FILTER)
                remove(KEY_DND_BOOT_COUNT)
                remove(KEY_DND_OVERRIDDEN)
            }
        }
    }

    fun observeLegacyState(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) return
        val prefs = context.getSharedPreferences(COURSE_ALARM_PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_DND_ENABLED_BY_APP, false)) return
        val session = legacyDndSession(prefs) ?: return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val bootCount = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
        if (session.observe(manager.currentInterruptionFilter, bootCount).overridden) {
            // Once relinquished, returning manually to the same filter does not regain ownership.
            prefs.edit(commit = true) { putBoolean(KEY_DND_OVERRIDDEN, true) }
        }
    }

    fun isEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(COURSE_ALARM_PREFS, Context.MODE_PRIVATE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            val manager = context.getSystemService(NotificationManager::class.java)
            val ruleId = prefs.getString(KEY_DND_RULE_ID, null)
            if (manager?.isNotificationPolicyAccessGranted == true && !ruleId.isNullOrBlank()) {
                val state = runCatching { manager.getAutomaticZenRuleState(ruleId) }.getOrNull()
                when (state) {
                    Condition.STATE_TRUE -> return true
                    Condition.STATE_FALSE -> return false
                }
            }
        }
        return prefs.getBoolean(KEY_DND_ENABLED_BY_APP, false)
    }

    private fun dndConditionId(context: Context): Uri =
        Condition.newId(context).appendPath("live-update-button").build()

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun setApplicationDndRuleState(
        context: Context,
        manager: NotificationManager,
        prefs: android.content.SharedPreferences,
        enabled: Boolean
    ) {
        // Deactivate the implicit rule left by pre-migration builds once. Android 15+ maps this
        // call to the app's own compatibility rule rather than changing the user's global mode.
        if (!prefs.getBoolean(KEY_DND_RULE_MIGRATED, false)) {
            runCatching {
                manager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
            }
            prefs.edit { putBoolean(KEY_DND_RULE_MIGRATED, true) }
        }

        val conditionId = dndConditionId(context)
        val storedRuleId = prefs.getString(KEY_DND_RULE_ID, null)
        val storedRule = storedRuleId?.let { id ->
            runCatching { manager.getAutomaticZenRule(id) }.getOrNull()
        }
        val localizedRuleName = context.getString(R.string.notification_course_dnd_rule_name)
        val existingEntry = if (storedRule != null) {
            storedRuleId to storedRule
        } else {
            runCatching { manager.automaticZenRules.entries }
                .getOrNull()
                ?.firstOrNull { (_, rule) ->
                    rule.conditionId == conditionId || rule.name == DND_RULE_NAME || rule.name == localizedRuleName
                }
                ?.let { it.key to it.value }
        }
        val ruleId = existingEntry?.first ?: manager.addAutomaticZenRule(
            AutomaticZenRule.Builder(localizedRuleName, conditionId)
                .setConfigurationActivity(AppComponentNames.componentName(context, AppComponentNames.MainActivity))
                .setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                .setEnabled(true)
                .setManualInvocationAllowed(true)
                .setType(AutomaticZenRule.TYPE_OTHER)
                .setTriggerDescription(context.getString(R.string.notification_course_dnd_trigger_desc))
                .setIconResId(R.drawable.ic_moon_light)
                .build()
        ) ?: error("System did not create the SleepDown DND rule")
        prefs.edit { putString(KEY_DND_RULE_ID, ruleId) }

        val ruleConditionId = existingEntry?.second?.conditionId ?: conditionId
        manager.setAutomaticZenRuleState(
            ruleId,
            Condition(
                ruleConditionId,
                if (enabled) context.getString(R.string.notification_course_dnd_state_on)
                else context.getString(R.string.notification_course_dnd_state_off),
                "",
                "",
                R.drawable.ic_moon_light,
                if (enabled) Condition.STATE_TRUE else Condition.STATE_FALSE,
                Condition.FLAG_RELEVANT_NOW,
                Condition.SOURCE_USER_ACTION
            )
        )
    }
}
