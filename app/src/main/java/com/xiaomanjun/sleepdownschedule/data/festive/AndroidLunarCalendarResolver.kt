package com.xiaomanjun.sleepdownschedule.data.festive

import android.icu.util.ChineseCalendar
import com.xiaomanjun.sleepdownschedule.domain.festive.LunarCalendarResolver
import com.xiaomanjun.sleepdownschedule.domain.festive.LunarDate
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap

/** Native Android ICU (`minSdk = 26`) Chinese lunar calendar resolver with per-date memoization. */
object AndroidLunarCalendarResolver : LunarCalendarResolver {
    private val cache = ConcurrentHashMap<LocalDate, LunarDate>()

    override fun toLunar(date: LocalDate): LunarDate? = cache.getOrPut(date) {
        val cal = ChineseCalendar()
        cal.timeInMillis = date.atTime(12, 0).atZone(ZoneId.of("Asia/Shanghai")).toInstant().toEpochMilli()
        val month = cal.get(ChineseCalendar.MONTH) + 1
        val day = cal.get(ChineseCalendar.DAY_OF_MONTH)
        val isLeap = cal.get(ChineseCalendar.IS_LEAP_MONTH) == 1
        LunarDate(month = month, day = day, isLeapMonth = isLeap)
    }
}
