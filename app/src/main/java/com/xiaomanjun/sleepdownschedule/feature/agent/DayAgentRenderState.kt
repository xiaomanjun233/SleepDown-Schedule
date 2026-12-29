package com.xiaomanjun.sleepdownschedule.feature.agent

import android.content.Context
import com.xiaomanjun.sleepdownschedule.model.AppState
import java.time.LocalDate
import java.util.LinkedHashMap

/**
 * The day page is disposed while the week page is entering. Keep the expensive, immutable Agent
 * projection outside that short-lived composition so switching back does not scan and sort the
 * whole timetable inside the transition frame budget again.
 */
internal object DayAgentRenderCache {
    private data class FactsKey(
        val scheduleId: Int,
        val date: LocalDate,
        val coursesHash: Int,
        val periodsHash: Int,
        val timetableHash: Int,
        val configHash: Int,
        val scheduleName: String?,
        val weatherHash: Int,
        val schedulesHash: Int
    )

    private val facts = object : LinkedHashMap<FactsKey, DayAgentFacts>(6, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<FactsKey, DayAgentFacts>?): Boolean =
            size > 6
    }
    private var lastCleanupDate: LocalDate? = null

    @Synchronized
    fun facts(
        state: AppState,
        date: LocalDate,
        weather: AgentWeatherSnapshot?,
        scheduleName: String?,
        context: android.content.Context
    ): DayAgentFacts {
        val scheduleSummaries = state.schedules.map { profile ->
            AgentScheduleSummary(
                id = profile.id,
                name = profile.name,
                isActive = profile.isActive || profile.id == state.config.id
            )
        }
        val key = FactsKey(
            scheduleId = state.config.id,
            date = date,
            coursesHash = state.courses.hashCode(),
            periodsHash = state.periods.hashCode(),
            timetableHash = state.timetableCatalog.hashCode(),
            configHash = 31 * state.config.hashCode() + AgentSettingRegistry.snapshot(state.config, scheduleName, context, date).hashCode(),
            scheduleName = scheduleName,
            weatherHash = weather.hashCode(),
            schedulesHash = scheduleSummaries.hashCode()
        )
        return facts.getOrPut(key) {
            buildDayAgentFacts(
                state.courses,
                state.periods,
                state.config,
                date,
                weather,
                scheduleName,
                settingContext = context.applicationContext,
                timetableCatalog = state.timetableCatalog,
                schedules = scheduleSummaries
            )
        }
    }

    @Synchronized
    fun shouldCleanup(date: LocalDate): Boolean {
        if (lastCleanupDate == date) return false
        lastCleanupDate = date
        return true
    }
}
