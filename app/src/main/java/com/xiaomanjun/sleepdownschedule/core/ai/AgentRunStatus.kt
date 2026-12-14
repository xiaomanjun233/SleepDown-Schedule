package com.xiaomanjun.sleepdownschedule.core.ai

import kotlinx.serialization.Serializable

@Serializable
@kotlinx.serialization.SerialName("com.xiaomanjun.sleepdownschedule.feature.agent.AgentRunStatus")
data class AgentRunStatus(
    val icon: AgentRunStatusIcon,
    val text: String,
    val detail: String? = null
)

@Serializable
@kotlinx.serialization.SerialName("com.xiaomanjun.sleepdownschedule.feature.agent.AgentRunStatusIcon")
enum class AgentRunStatusIcon {
    OVERVIEW,
    SEARCH,
    SCHEDULE,
    PERIOD,
    SETTINGS,
    THINKING
}
