package com.xiaomanjun.sleepdownschedule.feature.backup

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

internal data class RestoredAgentMessageActions(
    val content: String,
    val readOnlyActions: Boolean,
)

/**
 * Translates local Room schedule/course IDs embedded inside assistant action JSON blocks to and
 * from backup-stable IDs. Legacy backups without stable target references are marked read-only so
 * renumbered Room IDs can never redirect a historical delete/update onto another schedule or course.
 */
internal object BackupAgentActionRemapper {
    private const val KeyBackupScheduleStableId = "backupScheduleStableId"
    private const val KeyBackupCourseStableId = "backupCourseStableId"
    private const val KeyBackupTargetUnresolved = "backupTargetUnresolved"

    private val lenientJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val actionMarkerRegex = Regex(
        "(<agent_actions\\s*>)([\\s\\S]*?)(</agent_actions\\s*>)",
        RegexOption.IGNORE_CASE,
    )
    private val looseActionHintRegex = Regex(
        "\"type\"\\s*:\\s*\"(?:ADD_COURSE|UPDATE_COURSE|REPLACE_COURSE|DELETE_COURSE|OPEN_SETTINGS|OPEN_IMPORT|SET_SETTING|SET_PERIOD_SETTINGS|SET_ADJUSTMENTS|CREATE_SCHEDULE|ACTIVATE_SCHEDULE|DELETE_SCHEDULE)\"",
        RegexOption.IGNORE_CASE,
    )
    private val legacyCourseDraftRegex = Regex(
        "<course_draft>[\\s\\S]*?</course_draft>",
        RegexOption.IGNORE_CASE,
    )

    fun annotateForBackup(
        text: String,
        scheduleStableIds: Map<Int, String>,
        courseStableIds: Map<Long, String>,
    ): String {
        val match = actionMarkerRegex.find(text) ?: return text
        val openTag = match.groupValues[1]
        val rawBody = match.groupValues[2]
        val closeTag = match.groupValues[3]
        val unfenced = stripCodeFence(rawBody)
        val parsed = runCatching { lenientJson.parseToJsonElement(unfenced) }.getOrNull() ?: return text
        val transformed = transformContainer(parsed) { obj ->
            annotateActionObject(obj, scheduleStableIds, courseStableIds)
        } ?: return text
        return text.replaceRange(match.range, "$openTag\n${transformed}\n$closeTag")
    }

    fun restoreFromBackup(
        text: String,
        scheduleRoomIds: Map<String, Int>,
        courseRoomIds: Map<String, Long>,
    ): RestoredAgentMessageActions {
        val match = actionMarkerRegex.find(text)
        if (match == null) {
            // Loose JSON action blocks or legacy <course_draft> lack stable target remapping.
            val hasUnmappedActions = looseActionHintRegex.containsMatchIn(text) ||
                legacyCourseDraftRegex.containsMatchIn(text)
            return RestoredAgentMessageActions(content = text, readOnlyActions = hasUnmappedActions)
        }
        val openTag = match.groupValues[1]
        val rawBody = match.groupValues[2]
        val closeTag = match.groupValues[3]
        val unfenced = stripCodeFence(rawBody)
        val parsed = runCatching { lenientJson.parseToJsonElement(unfenced) }.getOrNull()
            ?: return RestoredAgentMessageActions(content = text, readOnlyActions = true)

        var readOnly = false
        val transformed = transformContainer(parsed) { obj ->
            val (nextObj, itemReadOnly) = restoreActionObject(obj, scheduleRoomIds, courseRoomIds)
            if (itemReadOnly) readOnly = true
            nextObj
        } ?: return RestoredAgentMessageActions(content = text, readOnlyActions = true)

        val rewritten = text.replaceRange(match.range, "$openTag\n${transformed}\n$closeTag")
        return RestoredAgentMessageActions(content = rewritten, readOnlyActions = readOnly)
    }

    private fun stripCodeFence(raw: String): String = raw.trim()
        .removePrefix("```json")
        .removePrefix("```JSON")
        .removePrefix("```")
        .removeSuffix("```")
        .trim()

    private fun transformContainer(
        root: JsonElement,
        transformAction: (JsonObject) -> JsonObject,
    ): JsonElement? = when (root) {
        is JsonArray -> JsonArray(root.map { element ->
            (element as? JsonObject)?.let(transformAction) ?: element
        })
        is JsonObject -> {
            val actions = root["actions"]
            when (actions) {
                is JsonArray -> JsonObject(root.toMutableMap().apply {
                    put("actions", JsonArray(actions.map { element ->
                        (element as? JsonObject)?.let(transformAction) ?: element
                    }))
                })
                is JsonObject -> JsonObject(root.toMutableMap().apply {
                    put("actions", transformAction(actions))
                })
                null -> transformAction(root)
                else -> null
            }
        }
        else -> null
    }

    private fun annotateActionObject(
        obj: JsonObject,
        scheduleStableIds: Map<Int, String>,
        courseStableIds: Map<Long, String>,
    ): JsonObject {
        val mutable = obj.toMutableMap()
        val scheduleId = (obj["scheduleId"] as? JsonPrimitive)?.intOrNull
        if (scheduleId != null) {
            val stableId = scheduleStableIds[scheduleId]
            if (stableId != null) {
                mutable[KeyBackupScheduleStableId] = JsonPrimitive(stableId)
            } else {
                mutable[KeyBackupTargetUnresolved] = JsonPrimitive(true)
            }
        }
        val courseId = (obj["courseId"] as? JsonPrimitive)?.longOrNull
        if (courseId != null) {
            val stableId = courseStableIds[courseId]
            if (stableId != null) {
                mutable[KeyBackupCourseStableId] = JsonPrimitive(stableId)
            } else {
                mutable[KeyBackupTargetUnresolved] = JsonPrimitive(true)
            }
        }
        return JsonObject(mutable)
    }

    private fun restoreActionObject(
        obj: JsonObject,
        scheduleRoomIds: Map<String, Int>,
        courseRoomIds: Map<String, Long>,
    ): Pair<JsonObject, Boolean> {
        val mutable = obj.toMutableMap()
        var readOnly = (mutable.remove(KeyBackupTargetUnresolved) as? JsonPrimitive)?.booleanOrNull == true
        val scheduleStableId = (mutable.remove(KeyBackupScheduleStableId) as? JsonPrimitive)?.contentOrNull
        val courseStableId = (mutable.remove(KeyBackupCourseStableId) as? JsonPrimitive)?.contentOrNull

        if ("scheduleId" in mutable) {
            val remapped = scheduleStableId?.let(scheduleRoomIds::get)
            if (remapped != null) {
                mutable["scheduleId"] = JsonPrimitive(remapped)
            } else {
                readOnly = true
            }
        }
        if ("courseId" in mutable) {
            val remapped = courseStableId?.let(courseRoomIds::get)
            if (remapped != null) {
                mutable["courseId"] = JsonPrimitive(remapped)
            } else {
                readOnly = true
            }
        }
        return JsonObject(mutable) to readOnly
    }
}
