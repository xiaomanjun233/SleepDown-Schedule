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
import android.content.res.Resources
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import com.xiaomanjun.sleepdownschedule.core.ai.AgentGenerating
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
    strings: Resources, statuses: List<AgentRunStatus>, active: Boolean, failed: Boolean, stopped: Boolean
): String {
    val count = statuses.count { it.phase != AgentItemPhase.COMMENT && it.phase != AgentItemPhase.WORKING }
    val failures = statuses.count { it.phase == AgentItemPhase.FAILED }
    val outcome = when {
        stopped -> strings.getString(R.string.ai_stopped)
        failed -> strings.getString(R.string.ai_incomplete)
        active -> statuses.lastOrNull()?.takeUnless { it.phase == AgentItemPhase.COMMENT }
            ?.displayText(strings) ?: strings.getString(R.string.ai_processing)
        statuses.lastOrNull()?.phase == AgentItemPhase.PREVIEW -> strings.getString(R.string.ai_changes_ready)
        else -> strings.getString(R.string.ai_activity)
    }
    return listOfNotNull(
        outcome,
        if (count > 0) strings.getQuantityString(R.plurals.ai_steps, count, count) else null,
        if (failures > 0) strings.getQuantityString(R.plurals.ai_failed_steps, failures, failures) else null
    ).joinToString(" · ")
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
    val strings = LocalContext.current.resources
    val title = agentTraceLabel(strings, statuses, active, failed, stopped)
    val muted = appearance?.text ?: foreground.copy(alpha = 0.72f)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val emphasis by animateFloatAsState(
        when { pressed -> 0.64f; expanded -> 0.82f; else -> 1f },
        animationSpec = tween(120), label = "agent-disclosure"
    )
    val icon = when {
        stopped -> R.drawable.ic_agent_stopped
        failed -> R.drawable.ic_agent_failed
        active -> statuses.lastOrNull()?.let(::agentRunStatusIcon) ?: R.drawable.ic_agent_thinking
        statuses.lastOrNull()?.phase == AgentItemPhase.PREVIEW -> R.drawable.ic_agent_preview
        else -> R.drawable.ic_history
    }
    val canExpand = statuses.any { it.phase != AgentItemPhase.WORKING }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            Modifier.then(if (!canExpand) Modifier else Modifier
                .semantics {
                    stateDescription = strings.getString(if (expanded) R.string.ai_expanded else R.string.ai_collapsed)
                }
                .clickable(
                    interactionSource = interaction, indication = null, role = Role.Button,
                    onClickLabel = strings.getString(if (expanded) R.string.ai_collapse else R.string.ai_expand),
                    onClick = onToggle
                ))
                .heightIn(min = if (canExpand) 30.dp else 24.dp).padding(end = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(painterResource(icon), contentDescription = null, tint = appearance?.icon ?: muted,
                modifier = Modifier.size(16.dp))
            AgentStatusText(title, muted.copy(alpha = muted.alpha * emphasis), active && (!expanded || !canExpand),
                appearance?.textStyle ?: MaterialTheme.typography.labelMedium, appearance?.highlight ?: foreground)
        }
        if (expanded && canExpand) {
            statuses.forEachIndexed { index, status ->
                if (status.phase == AgentItemPhase.COMMENT && !status.detail.isNullOrBlank()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(painterResource(R.drawable.ic_agent_comment), null,
                            tint = appearance?.icon ?: muted, modifier = Modifier.size(16.dp))
                        AgentMarkdownText(status.detail, appearance?.detail ?: foreground.copy(alpha = 0.88f),
                            appearance?.detailStyle ?: MaterialTheme.typography.bodyMedium)
                    }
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

internal fun agentStepLabel(strings: Resources, status: AgentRunStatus): String {
    val outcome = when (status.phase) {
        AgentItemPhase.RUNNING -> R.string.ai_running
        AgentItemPhase.DONE -> R.string.action_done
        AgentItemPhase.RETRIEVED -> R.string.ai_reused
        AgentItemPhase.FAILED -> R.string.ai_failed
        AgentItemPhase.STOPPED -> R.string.ai_stopped
        AgentItemPhase.PREVIEW -> R.string.ai_preview_ready
        else -> null
    }?.let { strings.getString(it) }
    val elapsed = status.elapsedMillis?.takeIf { it >= 1_000 }?.let {
        strings.getString(R.string.ai_seconds, it / 1_000)
    }
    return listOfNotNull(status.displayText(strings), outcome, elapsed).joinToString(" · ")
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
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.size(16.dp), contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(agentRunStatusIcon(status)),
                    contentDescription = null,
                    tint = appearance?.icon ?: foreground.copy(alpha = 0.66f),
                    modifier = Modifier.size(15.dp)
                )
            }
            AgentStatusText(
                text = agentStepLabel(LocalContext.current.resources, status),
                baseColor = appearance?.text ?: foreground.copy(alpha = 0.75f),
                shimmer = shimmer,
                style = appearance?.textStyle ?: MaterialTheme.typography.labelMedium,
                highlight = appearance?.highlight ?: Color.White.copy(alpha = 0.96f)
            )
        }
        status.detail?.takeIf(String::isNotBlank)?.let { note ->
            Text(
                text = note,
                modifier = Modifier.padding(start = 22.dp, end = 6.dp),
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

internal fun agentRunStatusIcon(status: AgentRunStatus): Int = when (status.phase) {
    AgentItemPhase.DONE -> R.drawable.ic_agent_done
    AgentItemPhase.RETRIEVED -> R.drawable.ic_agent_reused
    AgentItemPhase.FAILED -> R.drawable.ic_agent_failed
    AgentItemPhase.STOPPED -> R.drawable.ic_agent_stopped
    AgentItemPhase.PREVIEW -> R.drawable.ic_agent_preview
    AgentItemPhase.COMMENT -> R.drawable.ic_agent_comment
    AgentItemPhase.WORKING -> if (status == AgentGenerating) R.drawable.ic_agent_generating else toolIcon(status.icon)
    AgentItemPhase.LEGACY, AgentItemPhase.RUNNING -> toolIcon(status.icon)
}

private fun toolIcon(icon: AgentRunStatusIcon): Int = when (icon) {
    AgentRunStatusIcon.OVERVIEW -> R.drawable.ic_agent_overview
    AgentRunStatusIcon.SEARCH -> R.drawable.ic_agent_search
    AgentRunStatusIcon.SCHEDULE -> R.drawable.ic_agent_schedule
    AgentRunStatusIcon.PERIOD -> R.drawable.ic_agent_period
    AgentRunStatusIcon.SETTINGS -> R.drawable.ic_agent_settings
    AgentRunStatusIcon.THINKING -> R.drawable.ic_agent_thinking
}

// Stored tool labels are also used to correlate live events with their results.
// Translate only known status labels at the UI boundary, leaving model prose intact.
internal fun AgentRunStatus.displayText(strings: Resources): String {
    val tool = text.startsWith("工具调用 · ")
    val label = text.removePrefix("工具调用 · ")
    val res = when (label) {
        "正在思考" -> R.string.ai_thinking
        "正在生成结果" -> R.string.ai_generating
        "正在准备" -> R.string.ai_preparing
        "放大核对图片细节" -> R.string.ai_import_zoom
        "读取导入 JSON 草稿" -> R.string.ai_import_read
        "编辑并校验导入草稿" -> R.string.ai_import_edit
        "确认操作能力" -> R.string.ai_action_guide
        "准备变更预览" -> R.string.ai_actions
        "修正工具调用" -> R.string.ai_retry
        "读取当前日程" -> R.string.ai_agenda
        "查找课程" -> R.string.ai_lookup
        "读取本周课表" -> R.string.ai_week
        "读取学期课表" -> R.string.ai_term
        "读取节次时间" -> R.string.ai_period
        "读取应用设置" -> R.string.ai_settings
        "读取调休安排" -> R.string.ai_adjustments
        "读取课表列表" -> R.string.ai_schedules
        "读取考试安排" -> R.string.ai_campus_exams
        "读取成绩记录" -> R.string.ai_campus_grades
        "读取学分进度" -> R.string.ai_campus_credits
        "更新助手记忆", "更新助理记忆" -> R.string.ai_memory
        "正在切换备用配置" -> R.string.ai_fallback
        "核对操作意图" -> R.string.ai_verify
        "联网搜索" -> R.string.ai_web
        "准备下一步" -> R.string.ai_next
        else -> null
    }
    val translated = res?.let { strings.getString(it) } ?: label
    return if (tool) strings.getString(R.string.ai_tool, translated) else translated
}
