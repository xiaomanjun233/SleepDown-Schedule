package com.xiaomanjun.sleepdownschedule.feature.conversation

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.xiaomanjun.sleepdownschedule.core.ai.AgentItemPhase
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.ai.AgentRunStatus
import com.xiaomanjun.sleepdownschedule.core.ai.AgentRunStatusIcon

internal data class AgentRunTraceAppearance(val text: Color, val detail: Color, val icon: Color,
    val highlight: Color, val textStyle: TextStyle, val detailStyle: TextStyle)

internal fun agentTraceLabel(
    statuses: List<AgentRunStatus>, active: Boolean, failed: Boolean, stopped: Boolean
): String {
    val count = statuses.count { it.phase != AgentItemPhase.COMMENT && it.phase != AgentItemPhase.WORKING }
    val failures = statuses.count { it.phase == AgentItemPhase.FAILED }
    val outcome = when {
        stopped -> "已停止"
        failed -> "本轮未完成"
        active -> statuses.lastOrNull()?.takeUnless { it.phase == AgentItemPhase.COMMENT }?.text ?: "正在处理"
        statuses.lastOrNull()?.phase == AgentItemPhase.PREVIEW -> "已生成变更预览"
        else -> "处理记录"
    }
    return listOfNotNull(outcome, if (count > 0) "$count 步" else null,
        if (failures > 0) "$failures 步未完成" else null).joinToString(" · ")
}

@Composable
internal fun AgentRunTrace(
    statuses: List<AgentRunStatus>,
    expanded: Boolean,
    foreground: Color,
    active: Boolean,
    onToggle: () -> Unit,
    appearance: AgentRunTraceAppearance? = null,
    failed: Boolean = false,
    stopped: Boolean = false
) {
    val title = agentTraceLabel(statuses, active, failed, stopped)
    val muted = appearance?.text ?: foreground.copy(alpha = 0.72f)
    val rotation by animateFloatAsState(if (expanded) 90f else 0f, label = "agent-disclosure")
    val canExpand = statuses.any { it.phase != AgentItemPhase.WORKING }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            Modifier.then(if (!canExpand) Modifier else Modifier
                .semantics { stateDescription = if (expanded) "已展开" else "已折叠" }
                .clickable(role = Role.Button, onClickLabel = if (expanded) "收起处理记录" else "展开处理记录",
                    onClick = onToggle))
                .heightIn(min = if (canExpand) 44.dp else 24.dp).padding(end = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(painterResource(if (canExpand) R.drawable.ic_chevron_right else R.drawable.ic_agent_thinking),
                contentDescription = null, tint = appearance?.icon ?: muted,
                modifier = Modifier.size(16.dp).graphicsLayer { rotationZ = if (canExpand) rotation else 0f })
            AgentStatusText(title, muted, active && (!expanded || !canExpand),
                appearance?.textStyle ?: MaterialTheme.typography.labelMedium, appearance?.highlight ?: foreground)
        }
        if (expanded && canExpand) {
            statuses.forEachIndexed { index, status ->
                if (status.phase == AgentItemPhase.COMMENT && !status.detail.isNullOrBlank()) {
                    AgentMarkdownText(status.detail, appearance?.detail ?: foreground.copy(alpha = 0.88f),
                        appearance?.detailStyle ?: MaterialTheme.typography.bodyMedium)
                } else {
                    AgentRunStatusRow(status, foreground, active && index == statuses.lastIndex, appearance)
                }
            }
        } else if (active) {
            statuses.lastOrNull { it.phase == AgentItemPhase.COMMENT }?.detail?.let {
                AgentMarkdownText(it, appearance?.detail ?: foreground.copy(alpha = 0.86f),
                    appearance?.detailStyle ?: MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

internal fun agentStepLabel(status: AgentRunStatus): String {
    val outcome = when (status.phase) {
        AgentItemPhase.RUNNING -> "进行中"
        AgentItemPhase.DONE -> "完成"
        AgentItemPhase.RETRIEVED -> "已复用"
        AgentItemPhase.FAILED -> "未完成"
        AgentItemPhase.STOPPED -> "已停止"
        AgentItemPhase.PREVIEW -> "预览已就绪"
        else -> null
    }
    val elapsed = status.elapsedMillis?.takeIf { it >= 1_000 }?.let { "${it / 1_000} 秒" }
    return listOfNotNull(status.text, outcome, elapsed).joinToString(" · ")
}

@Composable
internal fun AgentRunStatusRow(
    status: AgentRunStatus,
    foreground: Color,
    shimmer: Boolean = false,
    appearance: AgentRunTraceAppearance? = null
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.size(16.dp), contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(agentRunStatusIcon(status.icon)),
                    contentDescription = null,
                    tint = appearance?.icon ?: foreground.copy(alpha = 0.66f),
                    modifier = Modifier.size(15.dp)
                )
            }
            AgentStatusText(
                text = agentStepLabel(status),
                baseColor = appearance?.text ?: foreground.copy(alpha = 0.75f),
                shimmer = shimmer,
                style = appearance?.textStyle ?: MaterialTheme.typography.labelMedium,
                highlight = appearance?.highlight ?: Color.White.copy(alpha = 0.96f)
            )
        }
        status.detail?.takeIf(String::isNotBlank)?.let { note ->
            Text(
                text = note,
                modifier = Modifier.padding(start = 19.dp, end = 6.dp),
                color = appearance?.detail ?: foreground.copy(alpha = 0.84f),
                style = appearance?.detailStyle ?: MaterialTheme.typography.bodyMedium,
                lineHeight = appearance?.detailStyle?.lineHeight ?: 20.sp
            )
        }
    }
}

@Composable
private fun AgentStatusText(
    text: String,
    baseColor: Color,
    shimmer: Boolean,
    style: TextStyle,
    highlight: Color
) {
    if (!shimmer) {
        Text(
            text = text,
            color = baseColor,
            style = style
        )
        return
    }
    var textWidth by remember(text) { mutableIntStateOf(1) }
    val transition = rememberInfiniteTransition(label = "agent-status-shimmer")
    val phase by transition.animateFloat(
        initialValue = -0.85f,
        targetValue = 1.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = 1_550,
                delayMillis = 180,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "agent-status-shimmer-phase"
    )
    val width = textWidth.coerceAtLeast(1).toFloat()
    val brush = Brush.linearGradient(
        colors = listOf(
            baseColor,
            baseColor,
            highlight,
            baseColor,
            baseColor
        ),
        start = Offset((phase - 0.42f) * width, 0f),
        end = Offset((phase + 0.42f) * width, 0f)
    )
    Text(
        text = text,
        modifier = Modifier.onSizeChanged { textWidth = it.width.coerceAtLeast(1) },
        color = Color.Unspecified,
        style = style.copy(brush = brush)
    )
}

private fun agentRunStatusIcon(icon: AgentRunStatusIcon): Int = when (icon) {
    AgentRunStatusIcon.OVERVIEW -> R.drawable.ic_agent_overview
    AgentRunStatusIcon.SEARCH -> R.drawable.ic_agent_search
    AgentRunStatusIcon.SCHEDULE -> R.drawable.ic_agent_schedule
    AgentRunStatusIcon.PERIOD -> R.drawable.ic_agent_period
    AgentRunStatusIcon.SETTINGS -> R.drawable.ic_agent_settings
    AgentRunStatusIcon.THINKING -> R.drawable.ic_agent_thinking
}
