package com.xiaomanjun.sleepdownschedule.feature.importing.xiqueer

import com.xiaomanjun.sleepdownschedule.feature.importing.EduAdapter
import com.xiaomanjun.sleepdownschedule.feature.importing.EduAdapterSource
import com.xiaomanjun.sleepdownschedule.feature.importing.EduSchool

internal val XiqueerAdapter = EduAdapter(
    school = EduSchool("XIQUEER", "喜鹊儿课表", ""),
    adapterId = "XIQUEER",
    adapterName = "喜鹊儿",
    category = "GENERAL_TOOL",
    assetJsPath = "",
    importUrl = "",
    maintainer = "",
    description = "登录喜鹊儿账号获取学校课表",
    source = EduAdapterSource.XIQUEER
)

internal const val XiqueerRefreshTargetExtra = "xiqueer_refresh_target"
internal const val XiqueerReconnectBindingExtra = "xiqueer_reconnect_binding"
