package com.xiaomanjun.sleepdownschedule.feature.home.overlay

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.catalog.components.LiquidButton
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import com.xiaomanjun.sleepdownschedule.CourseEntity
import com.xiaomanjun.sleepdownschedule.PeriodEntity
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.HomeHeaderGlassBlur
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.HomeHeaderGlassLensAmount
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.HomeHeaderGlassLensHeight
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.HomeLightGlassSurfaceColor
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.homeChromeBlur
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.homeChromeGlassSurfaceAlpha
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalNativeMaterialSurfaceRenderer
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.NativeMaterialSurfaceRequest
import com.xiaomanjun.sleepdownschedule.domain.schedule.courseTimeLabel
import com.xiaomanjun.sleepdownschedule.feature.course.card.CourseAdjustmentBadge
import com.xiaomanjun.sleepdownschedule.feature.course.card.courseBadgeCornerAnchor
import com.xiaomanjun.sleepdownschedule.feature.course.card.homeCourseTextColor
import com.xiaomanjun.sleepdownschedule.feature.course.card.homeForegroundColor
import com.xiaomanjun.sleepdownschedule.glass.ui.CourseGlassCard
import com.xiaomanjun.sleepdownschedule.glass.ui.GlassPill
import com.xiaomanjun.sleepdownschedule.glass.ui.LocalAdaptiveGlass
import com.xiaomanjun.sleepdownschedule.glass.ui.glassUsesLightStyle

@Composable
internal fun CourseOverlapBadge(
    count: Int,
    cardCorner: Dp,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    modifier: Modifier = Modifier
) {
    val label = "${count}门"
    val outerCorner = cardCorner.coerceAtLeast(0.dp)
    val innerCorner = if (cardCorner <= 4.dp) cardCorner else 5.dp
    val shape = remember(outerCorner, innerCorner) {
        RoundedCornerShape(
            topStart = innerCorner,
            topEnd = outerCorner,
            bottomEnd = innerCorner,
            bottomStart = innerCorner
        )
    }
    val native = LocalNativeMaterialSurfaceRenderer.current
    val dark = !glassUsesLightStyle(config)
    if (native?.invoke(
            NativeMaterialSurfaceRequest(
                modifier = modifier,
                shape = RoundedRectangle(innerCorner),
                dark = dark,
                followTouch = false
            )
        ) {
            Box(
                Modifier
                    .sizeIn(minWidth = 22.dp, minHeight = 16.dp)
                    .padding(horizontal = 4.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    fontSize = 9.sp,
                    lineHeight = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (dark) Color.White else Color.Black,
                    maxLines = 1,
                    softWrap = false
                )
            }
        } == true
    ) {
        return
    }
    val pillBase = if (dark) Color(0xFF1A1D24).copy(alpha = 0.72f) else Color.Black.copy(alpha = 0.28f)
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(listOf(lerp(pillBase, Color.White, 0.14f), pillBase)),
                shape
            )
            .border(0.5.dp, Color.White.copy(alpha = 0.34f), shape)
            .padding(horizontal = 5.dp, vertical = 1.5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 9.sp,
            lineHeight = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
internal fun OverlapCloseButton(
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val lightGlass = LocalAdaptiveGlass.current.lightGlass
    val native = LocalNativeMaterialSurfaceRenderer.current
    val contentTint = if (lightGlass) Color.Black.copy(alpha = 0.85f) else Color.White
    if (native?.invoke(
            NativeMaterialSurfaceRequest(
                modifier = modifier,
                shape = Capsule(),
                dark = !lightGlass,
                followTouch = true,
                onClick = onClick
            )
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "关闭重叠课程预览",
                    tint = contentTint,
                    modifier = Modifier.size(20.dp)
                )
            }
        } == true
    ) {
        return
    }
    val baseSurfaceColor = if (lightGlass) HomeLightGlassSurfaceColor else Color(0xFF121212)
    val buttonSurfaceColor = baseSurfaceColor.copy(alpha = homeChromeGlassSurfaceAlpha(lightGlass))
    if (backdrop != null) {
        LiquidButton(
            onClick = onClick,
            backdrop = backdrop,
            modifier = modifier,
            height = 40.dp,
            surfaceColor = buttonSurfaceColor,
            contentPadding = PaddingValues(0.dp),
            blurRadius = homeChromeBlur(HomeHeaderGlassBlur, config),
            lensHeight = HomeHeaderGlassLensHeight,
            lensAmount = HomeHeaderGlassLensAmount,
            chromaticAberration = false,
            shadowEnabled = lightGlass,
            shadowStyle = com.xiaomanjun.sleepdownschedule.core.ui.chrome.LightTopBarButtonShadow,
            pressExpansion = 3.dp
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "关闭重叠课程预览",
                    tint = LocalAdaptiveGlass.current.contentColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    } else {
        GlassPill(
            backdrop = null,
            config = config,
            modifier = modifier,
            onClick = onClick
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "关闭重叠课程预览",
                    tint = contentTint,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
internal fun ExpandedOverlapCard(
    entry: ScheduleOverlapEntry,
    periods: List<PeriodEntity>,
    config: ScheduleConfigEntity,
    cardBackdrop: Backdrop?,
    cardWidth: Dp,
    cardHeight: Dp,
    cornerRadius: Dp,
    onClick: (() -> Unit)?
) {
    CourseGlassCard(
        backdrop = cardBackdrop,
        config = config,
        course = entry.course,
        modifier = Modifier.fillMaxSize(),
        shape = RoundedRectangle(cornerRadius),
        expandedOutlineLight = true,
        nativeEdgeEffects = true,
        nativeCaustic = false,
        followTouch = onClick != null,
        muted = entry.muted,
        onClick = onClick
    ) {
        ExpandedOverlapCardBody(
            entry = entry,
            periods = periods,
            config = config,
            backdrop = cardBackdrop,
            cardWidth = cardWidth,
            cardHeight = cardHeight,
            cardCorner = cornerRadius
        )
    }
}

@Composable
internal fun ExpandedOverlapCardBody(
    entry: ScheduleOverlapEntry,
    periods: List<PeriodEntity>,
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    cardWidth: Dp,
    cardHeight: Dp,
    cardCorner: Dp,
    courseOverride: CourseEntity? = null
) {
    val course = courseOverride ?: entry.course
    val pageForeground = homeForegroundColor(config)
    val textColor = homeCourseTextColor(config, course, pageForeground, entry.muted)
    val secondaryColor = textColor.copy(alpha = 0.80f)
    val compactVertical = cardHeight < 108.dp
    val compactHorizontal = cardWidth < 136.dp
    val narrowCard = cardWidth < 96.dp
    val timeText = remember(course, periods) {
        courseTimeLabel(course, periods)
    }
    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    horizontal = if (narrowCard) 6.dp else if (compactHorizontal) 10.dp else 12.dp,
                    vertical = if (compactVertical) 8.dp else 12.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = course.name,
                color = textColor,
                fontSize = if (narrowCard) 13.sp else if (compactVertical || compactHorizontal) 14.sp else 16.sp,
                lineHeight = if (compactVertical || compactHorizontal) 18.sp else 20.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = if (compactVertical) 2 else 3,
                overflow = TextOverflow.Ellipsis
            )
            if (!course.location.isNullOrBlank()) {
                Spacer(Modifier.height(if (compactVertical) 2.dp else 4.dp))
                Text(
                    text = course.location.orEmpty(),
                    color = secondaryColor,
                    fontSize = if (compactHorizontal) 11.5.sp else 12.5.sp,
                    lineHeight = 15.sp,
                    textAlign = TextAlign.Center,
                    maxLines = if (compactVertical) 1 else 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!compactVertical && !course.teacher.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = course.teacher.orEmpty(),
                    color = secondaryColor,
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (timeText.isNotBlank()) {
                Spacer(Modifier.height(if (compactVertical) 3.dp else 6.dp))
                Text(
                    text = timeText,
                    color = textColor.copy(alpha = 0.74f),
                    fontSize = if (narrowCard) 10.sp else 11.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        entry.adjustmentLabel?.let { label ->
            CourseAdjustmentBadge(
                label = label,
                backdrop = backdrop,
                config = config,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .courseBadgeCornerAnchor(cardCorner)
            )
        }
    }
}
