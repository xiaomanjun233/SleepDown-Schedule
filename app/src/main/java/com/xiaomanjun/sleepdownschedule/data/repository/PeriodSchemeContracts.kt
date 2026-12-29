package com.xiaomanjun.sleepdownschedule.data.repository

import com.xiaomanjun.sleepdownschedule.domain.schedule.CourseAlignmentImpact
import com.xiaomanjun.sleepdownschedule.domain.schedule.PeriodSchemeDraft
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.PeriodAlignmentMode
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity

data class PeriodSchemeSwitchPreview(
    val config: ScheduleConfigEntity,
    val courses: List<CourseEntity>,
    val periods: List<PeriodEntity>,
    val target: PeriodSchemeDraft,
    val mode: PeriodAlignmentMode,
    val impact: CourseAlignmentImpact
)
