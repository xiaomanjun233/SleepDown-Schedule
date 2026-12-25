package com.xiaomanjun.sleepdownschedule.feature.home.day

import com.xiaomanjun.sleepdownschedule.core.locale.weekdayName
import com.xiaomanjun.sleepdownschedule.R
import androidx.compose.ui.platform.LocalContext
import com.xiaomanjun.sleepdownschedule.feature.home.HomeReadableText

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.get
import com.xiaomanjun.sleepdownschedule.AppState
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.excludeParentPullGesture
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.rememberMotionBlur
import com.xiaomanjun.sleepdownschedule.feature.home.HomeHeaderMotionSpec
import com.xiaomanjun.sleepdownschedule.feature.home.HomeHeaderText
import com.xiaomanjun.sleepdownschedule.feature.home.HomeHeaderWeather
import com.xiaomanjun.sleepdownschedule.model.HomeMode
import com.xiaomanjun.sleepdownschedule.toChineseWeekday
import com.xiaomanjun.sleepdownschedule.weekdayLabel
import java.time.LocalDate
import com.xiaomanjun.sleepdownschedule.feature.course.card.homeForegroundColor

private data class HomeTitleFrame(
    val mode: HomeMode,
    val caption: String,
    val dateLabel: String
)

@Composable
internal fun HomeDateTitle(
    state: AppState,
    mode: HomeMode,
    displayDate: LocalDate,
    displayWeek: Int,
    dateRangeEnd: LocalDate?,
    beforeScheduleTerm: Boolean,
    afterScheduleTerm: Boolean,
    showWeather: Boolean = true,
    onReturnToday: () -> Unit
) {
    val strings = LocalContext.current.resources
    val color = homeForegroundColor(state.config)
    val caption = when {
        beforeScheduleTerm -> strings.getString(R.string.home_before)
        afterScheduleTerm -> strings.getString(R.string.home_after)
        else -> strings.getString(R.string.home_week_number, displayWeek)
    }
    val dateLabel = if (dateRangeEnd == null) {
        strings.getString(R.string.home_full_date, displayDate.monthValue, displayDate.dayOfMonth,
            strings.weekdayName(displayDate.dayOfWeek.value))
    } else {
        val format = if (dateRangeEnd.month == displayDate.month) R.string.home_same_month else R.string.home_date_range
        strings.getString(format, displayDate.monthValue, displayDate.dayOfMonth, dateRangeEnd.monthValue, dateRangeEnd.dayOfMonth)
    }
    val title = updateTransition(HomeTitleFrame(mode, caption, dateLabel), label = "home-title")
    val blur = rememberMotionBlur(TileMode.Decal)
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = if (mode == HomeMode.Day) Modifier.excludeParentPullGesture()
            .clickable(interactionSource = interaction, indication = null, onClick = onReturnToday) else Modifier,
        verticalArrangement = Arrangement.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            title.HomeTitleLine(HomeTitleFrame::caption, blur, 3.5.dp, Modifier.weight(1f, fill = false)) { text ->
                HomeReadableText(
                    text, style = MaterialTheme.typography.labelMedium.copy(fontSize = 16.sp, lineHeight = 18.sp),
                    fontWeight = FontWeight.Medium, color = color.copy(alpha = 0.68f),
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
                )
            }
            title.AnimatedVisibility(
                visible = { showWeather && it.mode == HomeMode.Week },
                enter = fadeIn(HomeHeaderMotionSpec),
                exit = fadeOut(HomeHeaderMotionSpec)
            ) {
                HomeHeaderWeather(color.copy(alpha = 0.68f))
            }
        }
        title.HomeTitleLine(HomeTitleFrame::dateLabel, blur, 5.dp) { text ->
            HomeReadableText(
                text,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 19.sp,
                    lineHeight = 21.sp
                ),
                fontWeight = FontWeight.Bold,
                color = color,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** The title rows share a transition; unchanged strings keep their node when the other row moves. */
@Composable
private fun Transition<HomeTitleFrame>.HomeTitleLine(
    label: (HomeTitleFrame) -> String,
    blur: (Float) -> RenderEffect?,
    peakBlur: Dp,
    modifier: Modifier = Modifier,
    content: @Composable (String) -> Unit
) {
    HomeHeaderText(
        modifier = modifier,
        contentKey = label,
        contentAlignment = Alignment.CenterStart,
        origin = TransformOrigin(0f, 0.5f),
        blur = blur,
        peakBlur = peakBlur,
    ) { frame ->
        Box(Modifier.padding(vertical = 2.dp)) { content(label(frame)) }
    }
}
