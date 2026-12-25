package com.xiaomanjun.sleepdownschedule.data.repository

import android.content.Context
import com.xiaomanjun.sleepdownschedule.AppDatabase

/** Process-owned Room and repository instances shared by Android entrypoints. */
internal interface ScheduleDataOwner {
    val database: AppDatabase
    val repository: ScheduleRepository
}

internal val Context.scheduleData: ScheduleDataOwner
    get() = applicationContext as ScheduleDataOwner

internal val Context.scheduleDataOrNull: ScheduleDataOwner?
    get() = applicationContext as? ScheduleDataOwner
