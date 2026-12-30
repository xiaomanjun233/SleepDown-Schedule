package com.xiaomanjun.sleepdownschedule.core.lifecycle

import kotlinx.coroutines.CoroutineScope

/** Application lifetime only. UI work stays in the lifecycle that started it. */
internal interface ApplicationScopeOwner {
    val applicationScope: CoroutineScope
}

internal interface ScheduleSurfaceRefreshOwner {
    fun requestScheduleSurfaceRefresh()
}
