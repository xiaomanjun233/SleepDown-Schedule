package com.xiaomanjun.sleepdownschedule.data.preferences

import com.xiaomanjun.sleepdownschedule.model.backup.BackupDayAgentPreferences
import com.xiaomanjun.sleepdownschedule.model.backup.BackupStableId

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.LocalDate

/**
 * Process-independent Agent preferences.
 *
 * The preference file and every key intentionally remain unchanged so existing installations keep
 * their consent, options, memory, and applied-action idempotency records after this refactor.
 */
object DayAgentPreferences {
    private const val Prefs = "day_agent_preferences"
    private const val MemoryMaxLength = 1200
    private const val MemoryTurnsBeforeUpdate = 3
    private val mutableChanges = MutableStateFlow(0L)
    val changes: Flow<Long> = mutableChanges

    fun isWeatherEnabled(context: Context): Boolean = prefs(context).getBoolean("weather_enabled", true)
    fun isMemoryEnabled(context: Context): Boolean = prefs(context).getBoolean("memory_enabled", false)
    fun memory(context: Context): String = prefs(context).getString("memory", null).orEmpty()

    fun backupPreferences(
        context: Context,
        scheduleStableIdsByRoomId: Map<Int, String>,
        messageStableIdsByRoomId: Map<Long, String> = emptyMap(),
    ): BackupDayAgentPreferences {
        val storage = prefs(context)
        val appliedActions = linkedMapOf<String, List<String>>()
        scheduleStableIdsByRoomId.forEach { (roomId, stableId) ->
            val rawActions = storage.getStringSet("applied_actions_$roomId", emptySet()).orEmpty()
            val mapped = if (messageStableIdsByRoomId.isEmpty()) {
                rawActions.toList().sorted()
            } else {
                rawActions.mapNotNull { entry ->
                    val prefix = entry.substringBefore(':')
                    val suffix = entry.substringAfter(':', "")
                    val roomMessageId = prefix.toLongOrNull()
                    when {
                        roomMessageId != null -> messageStableIdsByRoomId[roomMessageId]?.let { "$it:$suffix" }
                        prefix.startsWith(BackupStableId.MESSAGE_PREFIX) -> entry
                        else -> null
                    }
                }.distinct().sorted()
            }
            if (mapped.isNotEmpty()) appliedActions[stableId] = mapped
        }
        return BackupDayAgentPreferences(
            // Retired card visibility settings survive a backup round trip for older clients.
            hasDecision = storage.getBoolean("has_decision", false),
            enabled = storage.getBoolean("enabled", true),
            weekAssistantEnabled = storage.getBoolean("week_assistant_enabled", true),
            weatherEnabled = isWeatherEnabled(context),
            memoryEnabled = isMemoryEnabled(context),
            memory = memory(context),
            memoryTurnDay = storage.getString("memory_turn_day", null),
            memoryTurnCount = storage.getInt("memory_turn_count", 0),
            memoryLastAgentUpdateDay = storage.getString("memory_last_agent_update_day", null),
            appliedActionsBySchedule = appliedActions
        )
    }

    @Synchronized
    fun applyBackupPreferences(
        context: Context,
        backup: BackupDayAgentPreferences,
        scheduleRoomIdsByStableId: Map<String, Int>,
        messageRoomIdsByStableId: Map<String, Long> = emptyMap(),
        readOnlyMessageIdsBySchedule: Map<Int, Set<Long>> = emptyMap(),
    ) {
        backup.appliedActionsBySchedule.keys.forEach { stableId ->
            BackupStableId.requireValid(stableId, BackupStableId.SCHEDULE_PREFIX)
            require(stableId in scheduleRoomIdsByStableId) {
                "Day Agent applied action 引用了不存在的 schedule: $stableId"
            }
        }
        val storage = prefs(context)
        val editor = storage.edit()
        storage.all.keys
            .filter {
                it.startsWith("applied_actions_") ||
                    it.startsWith("readonly_actions_") ||
                    it.startsWith("readonly_legacy_watermark_") ||
                    it.startsWith("partial_action_steps_")
            }
            .forEach(editor::remove)
        editor
            .putBoolean("has_decision", backup.hasDecision)
            .putBoolean("enabled", backup.enabled)
            .putBoolean("week_assistant_enabled", backup.weekAssistantEnabled)
            .putBoolean("weather_enabled", backup.weatherEnabled)
            .putBoolean("memory_enabled", backup.memoryEnabled)
            .putString("memory", backup.memory.take(MemoryMaxLength))
            .putInt("memory_turn_count", backup.memoryTurnCount.coerceAtLeast(0))
        if (backup.memoryTurnDay == null) editor.remove("memory_turn_day")
        else editor.putString("memory_turn_day", backup.memoryTurnDay)
        if (backup.memoryLastAgentUpdateDay == null) editor.remove("memory_last_agent_update_day")
        else editor.putString("memory_last_agent_update_day", backup.memoryLastAgentUpdateDay)
        val maxRestoredMessageId = messageRoomIdsByStableId.values.maxOrNull() ?: Long.MAX_VALUE
        backup.appliedActionsBySchedule.forEach { (stableId, actions) ->
            val targetRoomId = scheduleRoomIdsByStableId.getValue(stableId)
            val remapped = linkedSetOf<String>()
            var hasUnmappableLegacyKey = false
            actions.forEach { entry ->
                val prefix = entry.substringBefore(':')
                val suffix = entry.substringAfter(':', "")
                if (prefix.startsWith(BackupStableId.MESSAGE_PREFIX)) {
                    val targetMessageId = messageRoomIdsByStableId[prefix]
                    if (targetMessageId != null) {
                        remapped += "$targetMessageId:$suffix"
                    }
                } else {
                    // Legacy backup stored numeric Room message IDs that cannot be safely matched
                    // after renumbering; keep restored historical actions read-only for this schedule.
                    hasUnmappableLegacyKey = true
                }
            }
            if (remapped.isNotEmpty()) {
                editor.putStringSet("applied_actions_$targetRoomId", remapped)
            }
            if (hasUnmappableLegacyKey) {
                editor.putLong("readonly_legacy_watermark_$targetRoomId", maxRestoredMessageId)
            }
        }
        readOnlyMessageIdsBySchedule.forEach { (targetRoomId, messageIds) ->
            if (messageIds.isNotEmpty()) {
                editor.putStringSet("readonly_actions_$targetRoomId", messageIds.map(Long::toString).toSet())
            }
        }
        check(editor.commit()) { "无法提交 Day Agent preferences" }
        mutableChanges.value += 1
    }

    fun noteConversationTurn(context: Context, date: LocalDate) {
        val today = date.toString()
        val storage = prefs(context)
        val previousDay = storage.getString("memory_turn_day", null)
        val nextCount = if (previousDay == today) {
            storage.getInt("memory_turn_count", 0) + 1
        } else {
            1
        }
        storage.edit {
                putString("memory_turn_day", today)
                .putInt("memory_turn_count", nextCount)
            }
    }

    fun shouldOfferMemoryUpdate(context: Context, date: LocalDate): Boolean {
        if (!isMemoryEnabled(context)) return false
        val storage = prefs(context)
        val today = date.toString()
        return storage.getString("memory_turn_day", null) == today &&
            storage.getInt("memory_turn_count", 0) >= MemoryTurnsBeforeUpdate &&
            storage.getString("memory_last_agent_update_day", null) != today
    }

    fun setWeatherEnabled(context: Context, weatherEnabled: Boolean) {
        prefs(context).edit {
            putBoolean("weather_enabled", weatherEnabled)
        }
        mutableChanges.value += 1
    }

    fun setMemoryEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit {
                putBoolean("memory_enabled", enabled)
            }
        mutableChanges.value += 1
    }

    @Synchronized
    fun saveMemory(context: Context, memory: String) {
        saveMemoryInternal(context, memory)
    }

    @Synchronized
    fun saveMemoryFromAgent(context: Context, memory: String, date: LocalDate, expectedMemory: String): Boolean {
        if (this.memory(context) != expectedMemory || memory.length > MemoryMaxLength) return false
        saveMemoryInternal(context, memory)
        prefs(context).edit {
                putString("memory_last_agent_update_day", date.toString())
            }
        return true
    }

    private fun saveMemoryInternal(context: Context, memory: String) {
        val normalized = memory
            .replace("\r\n", "\n")
            .replace(Regex("[ \t]+"), " ")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
            .take(MemoryMaxLength)
        prefs(context).edit {
                putString("memory", normalized)
            }
        mutableChanges.value += 1
    }

    @Synchronized
    fun clearMemory(context: Context) {
        prefs(context).edit {remove("memory")}
        mutableChanges.value += 1
    }

    fun getAppliedActions(context: Context, scheduleId: Int): Set<String> {
        return prefs(context).getStringSet("applied_actions_$scheduleId", emptySet()) ?: emptySet()
    }

    fun markActionApplied(context: Context, scheduleId: Int, actionKey: String) {
        val existing = getAppliedActions(context, scheduleId).toMutableSet()
        if (existing.add(actionKey)) {
            prefs(context).edit {
                    putStringSet("applied_actions_$scheduleId", existing)
                }
        }
    }

    fun unmarkActionApplied(context: Context, scheduleId: Int, actionKey: String) {
        val existing = getAppliedActions(context, scheduleId).toMutableSet()
        if (existing.remove(actionKey)) {
            prefs(context).edit {
                    putStringSet("applied_actions_$scheduleId", existing)
                }
        }
    }

    fun getReadOnlyActionMessages(context: Context, scheduleId: Int): Set<Long> =
        prefs(context).getStringSet("readonly_actions_$scheduleId", emptySet())
            .orEmpty()
            .mapNotNull(String::toLongOrNull)
            .toSet()

    fun getLegacyReadOnlyWatermark(context: Context, scheduleId: Int): Long =
        prefs(context).getLong("readonly_legacy_watermark_$scheduleId", 0L)

    fun isMessageActionReadOnly(context: Context, scheduleId: Int, messageId: Long): Boolean {
        val watermark = getLegacyReadOnlyWatermark(context, scheduleId)
        if (watermark > 0L && messageId <= watermark) return true
        return messageId in getReadOnlyActionMessages(context, scheduleId)
    }

    fun getCompletedActionSteps(context: Context, scheduleId: Int): Map<String, Int> {
        val prefix = "partial_action_steps_${scheduleId}_"
        val storage = prefs(context)
        return buildMap {
            storage.all.forEach { (key, value) ->
                if (key.startsWith(prefix) && value is Int && value > 0) {
                    put(key.removePrefix(prefix), value)
                }
            }
        }
    }

    fun setCompletedActionSteps(context: Context, scheduleId: Int, actionKey: String, completedCount: Int) {
        val key = "partial_action_steps_${scheduleId}_$actionKey"
        prefs(context).edit {
            if (completedCount <= 0) remove(key) else putInt(key, completedCount)
        }
    }

    private fun prefs(context: Context) = context.getSharedPreferences(Prefs, Context.MODE_PRIVATE)
}
