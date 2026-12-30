package com.xiaomanjun.sleepdownschedule.feature.backup

import com.xiaomanjun.sleepdownschedule.feature.importing.AiImportHistoryStore

import com.xiaomanjun.sleepdownschedule.feature.agent.*

import com.xiaomanjun.sleepdownschedule.core.identity.AppIconManager

import android.content.Context
import java.io.File
import com.xiaomanjun.sleepdownschedule.data.preferences.DayAgentPreferences
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.AiImportSettingsStore

/** Applies only the protocol's non-secret preference whitelist after the Room commit. */
object BackupPreferencesApplier {
    fun apply(
        context: Context,
        preferences: BackupPreferences,
        scheduleRoomIdsByStableId: Map<String, Int>,
        finalAssetFilesById: Map<String, File>,
        messageRoomIdsByStableId: Map<String, Long> = emptyMap(),
        readOnlyAgentMessageIdsBySchedule: Map<Int, Set<Long>> = emptyMap(),
    ) {
        preferences.materialLevel?.let {
            com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences.setLevel(context,
                com.xiaomanjun.sleepdownschedule.core.performance.restoredMaterialLevel(
                    com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences.level,
                    com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialLevel.valueOf(it)))
        }
        preferences.appIcon?.let { AppIconManager.applyBackupPreferences(context, it) }
        preferences.dayAgent?.let {
            DayAgentPreferences.applyBackupPreferences(
                context = context,
                backup = it,
                scheduleRoomIdsByStableId = scheduleRoomIdsByStableId,
                messageRoomIdsByStableId = messageRoomIdsByStableId,
                readOnlyMessageIdsBySchedule = readOnlyAgentMessageIdsBySchedule,
            )
        }
        preferences.aiImport?.let { AiImportSettingsStore.applyBackupPreferences(context, it) }
        // Scheme preferences from older backups are imported with the Room transaction. Replaying
        // preference finalization must not merge a second copy or resurrect removed schemes.
        preferences.courseQuietSettings?.let {
            com.xiaomanjun.sleepdownschedule.feature.reminder.CourseQuietPreferences.write(context, it)
        }
        AiImportHistoryStore.applyBackup(
            context = context,
            entries = preferences.aiImportHistory,
            contextFilesByAssetId = finalAssetFilesById,
            retentionDays = preferences.aiImportHistoryRetentionDays
        )
    }
}
