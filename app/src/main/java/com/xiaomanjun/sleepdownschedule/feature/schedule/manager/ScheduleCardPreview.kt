package com.xiaomanjun.sleepdownschedule.feature.schedule.manager

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.catalog.components.LiquidButton
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import com.xiaomanjun.sleepdownschedule.*
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.*
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.core.wallpaper.*
import com.xiaomanjun.sleepdownschedule.feature.course.card.homeForegroundColor
import com.xiaomanjun.sleepdownschedule.feature.home.readableOn
import com.xiaomanjun.sleepdownschedule.feature.home.day.*
import com.xiaomanjun.sleepdownschedule.glass.ui.*
import com.xiaomanjun.sleepdownschedule.model.DefaultCourseCardPalette
import com.xiaomanjun.sleepdownschedule.transition.legacy.*
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownDesignTokens
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val SnapshotSchoolWeekdays = (1..5).toList()
private val SnapshotFullWeekdays = (1..7).toList()

@Composable
fun ScheduleCarouselCard(
    profile: ScheduleProfileEntity,
    config: ScheduleConfigEntity,
    courses: List<CourseEntity>,
    periods: List<PeriodEntity>,
    backdrop: Backdrop?,
    snapshot: Bitmap?,
    selected: Boolean,
    isCentered: Boolean,
    deleteReveal: Float,
    snapshotFallbackOnly: Boolean = false,
    modifier: Modifier,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onDeleteReveal: (Float) -> Unit,
    onDeleteClick: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val dark = appUsesDarkTheme(config)
    var bitmap by remember(config.wallpaperUri, dark) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(config.wallpaperUri, dark) {
        bitmap = withContext(Dispatchers.IO) { loadWallpaperBitmap(context, config, dark) }
    }
    val deleteVisible = deleteReveal > 0.05f
    val animatedDepthScale by animateFloatAsState(
        targetValue = if (deleteVisible) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 480f),
        label = "schedule-delete-depth"
    )
    val overlayAlpha by animateFloatAsState(
        targetValue = if (deleteVisible) 0.46f else 0f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 520f),
        label = "schedule-delete-overlay"
    )
    val shape = RoundedRectangle(34.dp)
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = animatedDepthScale
                scaleY = animatedDepthScale
            }
            .clip(shape)
            .background(Color(0xFF111111))
            .then(
                if (deleteVisible) {
                    Modifier
                } else {
                    Modifier.pointerInput(isCentered) {
                        detectTapGestures(
                            onLongPress = {
                                if (isCentered) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onLongPress()
                                }
                            },
                            onTap = { onTap() }
                        )
                    }
                }
            )
    ) {
        if (snapshot != null) {
            Image(
                bitmap = snapshot.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.FillBounds
            )
        } else if (!snapshotFallbackOnly) {
            ScheduleHomeSnapshotPreview(
                config = config,
                courses = courses,
                periods = periods,
                wallpaperBitmap = bitmap,
                selected = selected,
                modifier = Modifier.fillMaxSize()
            )
        } else if (bitmap != null) {
            Image(
                bitmap = bitmap!!.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(if (dark) Color(0xFF09090B) else SleepDownDesignTokens.LightPageBackground)
            )
        }
        if (overlayAlpha > 0.01f) {
            Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = overlayAlpha)))
        }
        AnimatedVisibility(
            visible = deleteVisible,
            enter = fadeIn(animationSpec = spring(dampingRatio = 0.72f, stiffness = 560f)) +
                    scaleIn(initialScale = 0.64f, animationSpec = spring(dampingRatio = 0.55f, stiffness = 560f)),
            exit = fadeOut(animationSpec = spring(dampingRatio = 0.86f, stiffness = 620f)) +
                    scaleOut(targetScale = 0.72f, animationSpec = spring(dampingRatio = 0.82f, stiffness = 620f)),
            modifier = Modifier.align(Alignment.Center)
        ) {
            if (backdrop != null) {
                LiquidButton(
                    onClick = onDeleteClick,
                    backdrop = backdrop,
                    modifier = Modifier.size(66.dp),
                    height = 66.dp,
                    tint = Color(0xFFFF453A),
                    surfaceColor = Color(0xFFFF453A).copy(alpha = 0.38f),
                    blurRadius = 12.dp,
                    lensHeight = 34.dp,
                    lensAmount = 46.dp,
                    chromaticAberration = false,
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Icon(
                        painterResource(R.drawable.ic_trash),
                        contentDescription = "删除课表",
                        modifier = Modifier.size(26.dp),
                        tint = Color.White
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(66.dp)
                        .clip(Capsule())
                        .background(Color(0xFFFF453A).copy(alpha = 0.88f))
                        .clickable(onClick = onDeleteClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painterResource(R.drawable.ic_trash),
                        contentDescription = "删除课表",
                        modifier = Modifier.size(26.dp),
                        tint = Color.White
                    )
                }
            }
        }
    }
}

@Composable
fun ScheduleHomeSnapshotPreview(
    config: ScheduleConfigEntity,
    courses: List<CourseEntity>,
    periods: List<PeriodEntity>,
    wallpaperBitmap: Bitmap?,
    selected: Boolean,
    modifier: Modifier = Modifier
) {
    val week = effectiveCurrentWeek(config)
    val previewState = remember(config, courses, periods) {
        AppState(
            courses = courses,
            allCourses = courses,
            config = config,
            periods = periods.ifEmpty { defaultPeriods(config.id) },
            loaded = true
        )
    }
    val previewBaseColor = if (courseCardUsesAssignments(config)) {
        Color(DefaultCourseCardPalette.first().toInt())
    } else {
        Color(config.cardColorArgb.toInt())
    }
    val cardColor = previewBaseColor.copy(alpha = if (config.courseCardGlassEnabled) 0.66f else config.cardAlpha)
    val textColor = homeForegroundColor(config)
    val previewPalette = remember(
        config.courseCardColorMode,
        config.cardColorArgb,
        config.courseCardPalette,
        wallpaperBitmap
    ) {
        resolvedCourseCardPalette(
            config,
            if (wallpaperBitmap == null) {
                DefaultCourseCardPalette
            } else {
                emptyList()
            }
        )
    }
    val previewAssignments = remember(courses, previewPalette, config.courseCardColorMode) {
        buildCourseCardColorAssignments(
            courses,
            previewPalette,
            tonalFamily = config.courseCardColorMode == CourseCardColorMode.GRADIENT
        )
    }
    Box(modifier = modifier.background(if (appUsesDarkTheme(config)) Color(0xFF050505) else Color.White)) {
        if (wallpaperBitmap != null) {
            Image(
                bitmap = wallpaperBitmap.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (appUsesDarkTheme(config)) 0.20f else 0.04f)))
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(if (appUsesDarkTheme(config)) Color(0xFF111111) else Color.White)
            )
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = 0.985f
                    scaleY = 0.985f
                }
                .padding(horizontal = 6.dp, vertical = 10.dp)
        ) {
            CompositionLocalProvider(
                LocalCourseCardPalette provides previewPalette,
                LocalCourseCardColorAssignments provides previewAssignments
            ) {
                StaticWeekSnapshotGrid(
                    state = previewState,
                    displayWeek = week,
                    cardColor = cardColor,
                    textColor = textColor,
                    modifier = Modifier.weight(1f)
                )
            }
            if (selected) {
                Spacer(Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .clip(Capsule())
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.82f))
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text("正在使用", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
fun StaticWeekSnapshotGrid(
    state: AppState,
    displayWeek: Int,
    cardColor: Color,
    textColor: Color,
    modifier: Modifier = Modifier
) {
    val rowHeaderWidth = 40.dp
    val today = LocalDate.now()
    val weekStart = scheduleWeekStartDate(state.config, displayWeek, today)
    val visibleCourses = remember(state.courses, displayWeek) {
        state.courses.filter { course ->
            displayWeek in course.weeks && parityMatches(course.weekParity, displayWeek)
        }
    }
    val coursesByWeekday = remember(visibleCourses) { visibleCourses.groupBy { it.weekday } }
    val weekdays = remember(visibleCourses, state.config.hideEmptyWeekends, state.config.weekStartsOnSunday) {
        val weekendHasCourse = visibleCourses.any { it.weekday == 6 || it.weekday == 7 }
        if (state.config.hideEmptyWeekends && !weekendHasCourse) SnapshotSchoolWeekdays
        else if (state.config.weekStartsOnSunday) listOf(7, 1, 2, 3, 4, 5, 6) else SnapshotFullWeekdays
    }
    val periods = remember(state.periods, state.config.id) {
        state.periods.take(10).ifEmpty { defaultPeriods(state.config.id).take(10) }
    }
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            SnapshotRoundButton("<", textColor)
            Text(
                text = "第${displayWeek}周",
                modifier = Modifier.padding(horizontal = 8.dp),
                style = MaterialTheme.typography.titleSmall,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                color = textColor
            )
            SnapshotRoundButton(">", textColor)
        }
        Box(
            modifier = Modifier
                .height(38.dp)
                .fillMaxWidth()
                .padding(horizontal = 2.dp, vertical = 3.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(Capsule())
                    .background(Color.White.copy(alpha = if (appUsesDarkTheme(state.config)) 0.12f else 0.42f)),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "节次",
                    modifier = Modifier.width(rowHeaderWidth),
                    fontSize = 7.sp,
                    lineHeight = 8.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = textColor,
                    textAlign = TextAlign.Center
                )
                weekdays.forEach { day ->
                    val isToday = day == today.dayOfWeek.toChineseWeekday()
                    val date = weekStart.plusDays(com.xiaomanjun.sleepdownschedule.domain.schedule.scheduleWeekdayOffset(state.config, day))
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "周${scheduleWeekdayLabel(day)}",
                            fontSize = 7.sp,
                            lineHeight = 8.sp,
                            fontWeight = if (isToday) FontWeight.Bold else FontWeight.SemiBold,
                            color = textColor,
                            maxLines = 1
                        )
                        Text(
                            text = "${date.monthValue}/${date.dayOfMonth}",
                            fontSize = 6.sp,
                            lineHeight = 7.sp,
                            fontWeight = FontWeight.Medium,
                            color = textColor.copy(alpha = 0.72f),
                            maxLines = 1
                        )
                    }
                }
            }
        }
        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Column(modifier = Modifier.width(rowHeaderWidth)) {
                periods.forEach { period ->
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Text(period.periodIndex.toString(), fontSize = 7.sp, lineHeight = 8.sp, fontWeight = FontWeight.Bold, color = textColor)
                            Text(period.startTime, fontSize = 5.5.sp, lineHeight = 6.sp, color = textColor.copy(alpha = 0.78f), maxLines = 1)
                            Text(period.endTime, fontSize = 5.5.sp, lineHeight = 6.sp, color = textColor.copy(alpha = 0.78f), maxLines = 1)
                        }
                    }
                }
            }
            Row(Modifier.weight(1f).fillMaxHeight()) {
                weekdays.forEach { day ->
                    Column(modifier = Modifier.weight(1f)) {
                        SnapshotWeekDayColumn(
                            courses = coursesByWeekday[day].orEmpty(),
                            periods = periods,
                            cardColor = cardColor,
                            emptyBackground = Color.Transparent,
                            config = state.config
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SnapshotRoundButton(label: String, textColor: Color) {
    Box(
        modifier = Modifier
            .size(24.dp)
            .clip(Capsule())
            .background(Color.White.copy(alpha = 0.22f)),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = textColor, fontSize = 10.sp, lineHeight = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun ColumnScope.SnapshotWeekDayColumn(
    courses: List<CourseEntity>,
    periods: List<PeriodEntity>,
    cardColor: Color,
    emptyBackground: Color,
    config: ScheduleConfigEntity
) {
    val periodIndexes = remember(periods) { periods.map { it.periodIndex } }
    val startingCoursesByPeriod = remember(courses, periods) {
        periods.associate { period ->
            period.periodIndex to courses
                .filter { snapshotCourseStartsAt(it, period.periodIndex) }
                .sortedBy { it.name }
        }
    }
    var periodCursor = 0
    while (periodCursor < periods.size) {
        val period = periods[periodCursor]
        val startingCourses = startingCoursesByPeriod[period.periodIndex].orEmpty()
        if (startingCourses.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(1.dp)
                    .background(emptyBackground)
            )
            periodCursor += 1
        } else {
            val span = startingCourses.maxOf { snapshotContinuousSpanFrom(it, period.periodIndex, periodIndexes) }.coerceAtLeast(1)
            Box(
                modifier = Modifier
                    .weight(span.toFloat())
                    .fillMaxWidth()
                    .padding(1.dp)
                    .background(emptyBackground)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    startingCourses.take(2).forEach { course ->
                        SnapshotCourseBlock(
                            course = course,
                            cardColor = cardColor,
                            config = config,
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        )
                    }
                }
            }
            periodCursor += span
        }
    }
}

@Composable
fun SnapshotCourseBlock(
    course: CourseEntity,
    cardColor: Color,
    config: ScheduleConfigEntity,
    modifier: Modifier = Modifier
) {
    CourseGlassCard(
        backdrop = null,
        config = config,
        course = course,
        modifier = modifier,
        shape = RoundedRectangle(7.dp)
    ) {
        val textColor = readableOn(courseCardBaseColor(config, course))
        BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 3.dp, vertical = 2.dp)) {
            val tiny = maxHeight < 28.dp
            Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                Text(
                    course.name,
                    fontSize = if (tiny) 5.7.sp else 6.4.sp,
                    lineHeight = if (tiny) 6.1.sp else 6.8.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = textColor,
                    maxLines = if (tiny) 2 else 3,
                    overflow = TextOverflow.Ellipsis
                )
                course.location?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        it,
                        fontSize = 5.4.sp,
                        lineHeight = 5.9.sp,
                        fontWeight = FontWeight.Medium,
                        color = textColor.copy(alpha = 0.90f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun snapshotCourseStartsAt(course: CourseEntity, periodIndex: Int): Boolean =
    periodIndex in course.periods && course.periods.minOrNull() == periodIndex

private fun snapshotContinuousSpanFrom(course: CourseEntity, start: Int, periodIndexes: List<Int>): Int {
    var span = 0
    var current = start
    while (current in course.periods && current in periodIndexes) {
        span += 1
        current += 1
    }
    return span.coerceAtLeast(1)
}

private fun scheduleWeekdayLabel(weekday: Int): String =
    listOf("一", "二", "三", "四", "五", "六", "日")[(weekday - 1).coerceIn(0, 6)]
