package com.xiaomanjun.sleepdownschedule.feature.importing

import com.xiaomanjun.sleepdownschedule.feature.importing.shiguang.CanonicalScheduleJson
import com.xiaomanjun.sleepdownschedule.model.ImportDraft
import org.json.JSONArray
import org.json.JSONObject

internal fun draftToPayload(draft: ImportDraft): JSONObject = JSONObject(CanonicalScheduleJson.encode(draft))

/** Old patch paths remain an internal compatibility adapter, never the new public JSON. */
internal fun draftToLegacyPayload(draft: ImportDraft): JSONObject = JSONObject()
    .put("schemaVersion", 1)
    .put(
        "scheduleConfig",
        JSONObject()
            .put("totalWeeks", draft.config.totalWeeks)
            .put("periodAlignmentMode", draft.config.periodAlignmentMode.name)
            .put("periods", JSONArray().apply {
                draft.periods.sortedBy { it.periodIndex }.forEach { period ->
                    put(
                        JSONObject()
                            .put("index", period.periodIndex)
                            .put("startTime", period.startTime)
                            .put("endTime", period.endTime)
                    )
                }
            })
    )
    .put("courses", JSONArray().apply {
        draft.courses.forEach { course ->
            put(
                JSONObject()
                    .put("name", course.name)
                    .put("teacher", course.teacher ?: JSONObject.NULL)
                    .put("location", course.location ?: JSONObject.NULL)
                    .put("weekday", course.weekday)
                    .put("periods", JSONArray(course.periods))
                    .put("weeks", JSONArray(course.weeks))
                    .put("weekParity", course.weekParity.name)
                    .put("note", course.note ?: JSONObject.NULL)
                    .put("customStartTime", course.customStartTime ?: JSONObject.NULL)
                    .put("customEndTime", course.customEndTime ?: JSONObject.NULL)
                    .put("customPeriodTimes", course.customPeriodTimes ?: JSONObject.NULL)
                    .put("originalPeriodTimes", course.originalPeriodTimes ?: JSONObject.NULL)
                    .put("customColorArgb", course.customColorArgb ?: JSONObject.NULL)
            )
        }
    })
