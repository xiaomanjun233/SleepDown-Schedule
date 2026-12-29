package com.xiaomanjun.sleepdownschedule.feature.course.management

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items as staggeredItems
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.icons.CouiIcons
import com.kyant.shapes.Capsule
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.CourseCardColorMode
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.core.locale.weekdayName
import com.xiaomanjun.sleepdownschedule.core.wallpaper.rememberHomeWallpaperImages
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.animateScrollToTop
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.domain.schedule.effectiveWeekPeriods
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassLayerBackdrop
import com.xiaomanjun.sleepdownschedule.glass.ui.LocalAdaptiveGlass
import com.xiaomanjun.sleepdownschedule.glass.ui.LocalCourseCardColorAssignments
import com.xiaomanjun.sleepdownschedule.glass.ui.LocalCourseCardPalette
import com.xiaomanjun.sleepdownschedule.glass.ui.appPanelForegroundColor
import com.xiaomanjun.sleepdownschedule.glass.ui.buildCourseCardColorAssignments
import com.xiaomanjun.sleepdownschedule.glass.ui.courseCardBaseColor
import com.xiaomanjun.sleepdownschedule.glass.ui.courseCardColorKey
import com.xiaomanjun.sleepdownschedule.glass.ui.rememberFallbackAdaptiveGlassState
import com.xiaomanjun.sleepdownschedule.glass.ui.resolvedCourseCardPalette
import com.xiaomanjun.sleepdownschedule.transition.legacy.AnchoredMorphSnapshots
import com.xiaomanjun.sleepdownschedule.ui.designsystem.CardDeleteBottomSpace
import com.xiaomanjun.sleepdownschedule.ui.designsystem.CardDeletionSelection
import com.xiaomanjun.sleepdownschedule.ui.designsystem.CardSelectionCheck
import com.xiaomanjun.sleepdownschedule.ui.designsystem.CardSelectionChrome
import com.xiaomanjun.sleepdownschedule.ui.designsystem.CourseManagementCardShape
import com.xiaomanjun.sleepdownschedule.ui.designsystem.cardSelectionInteraction
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentBottomPadding
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentTopPadding
import com.xiaomanjun.sleepdownschedule.ui.scaffold.settingsPageBackground
import com.xiaomanjun.sleepdownschedule.ui.environment.settingsVisualConfig
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@Composable
internal fun CourseManagementColorProvider(
    state: AppState,
    content: @Composable () -> Unit
) {
    // Course management is hosted in its own Activity, so it does not inherit the Home
    // CompositionLocal that normally carries the adaptive glass foreground.  Supplying the
    // same config-derived fallback here keeps root-hosted overlay pickers (whose PopupHost is a
    // separate composition) on the same light/dark side as the page instead of the default
    // luminance=1 state, which renders all picker text black on a dark glass surface.
    val adaptiveGlass = rememberFallbackAdaptiveGlassState(state.config)
    val wallpaperImages by rememberHomeWallpaperImages(state.config, appUsesDarkTheme(state.config))
    val colorSignature = remember(state.config.id, state.courses) {
        state.courses.map(::courseCardColorKey).distinct().sorted()
    }
    val coursePalette = remember(
        state.config.courseCardColorMode,
        state.config.cardColorArgb,
        state.config.courseCardPalette,
        wallpaperImages.representativeColors
    ) {
        resolvedCourseCardPalette(state.config, wallpaperImages.representativeColors)
    }
    val assignments = remember(
        state.config.id,
        state.config.courseCardColorMode,
        state.config.cardColorArgb,
        state.config.courseCardPalette,
        colorSignature,
        coursePalette
    ) {
        buildCourseCardColorAssignments(
            state.courses,
            coursePalette,
            tonalFamily = state.config.courseCardColorMode == CourseCardColorMode.GRADIENT
        )
    }
    CompositionLocalProvider(
        LocalAdaptiveGlass provides adaptiveGlass,
        LocalCourseCardPalette provides coursePalette,
        LocalCourseCardColorAssignments provides assignments,
        content = content
    )
}

@Composable
internal fun CourseManagementScreen(
    state: AppState,
    onBack: () -> Unit,
    onDelete: suspend (List<CourseEntity>) -> Unit,
    transitionActivity: ComponentActivity? = null,
    captureTransitionFrame: suspend () -> Bitmap? = { null },
    transitionRootPosition: Offset = Offset.Zero,
    onOpenCourse: suspend (
        Long,
        Rect,
        () -> Rect?,
        AnchoredMorphSnapshots?,
        () -> Unit,
        () -> Unit
    ) -> Boolean
) {
    val groups = remember(state.courses) { buildManagedCourseGroups(state.courses) }
    val effectivePeriods = remember(state.config, state.periods, state.timetableCatalog) {
        state.effectiveWeekPeriods()
    }
    val currentGroups by rememberUpdatedState(groups)
    val resources = LocalContext.current.resources
    val foreground = appPanelForegroundColor(state.config)
    val scope = rememberCoroutineScope()
    val activity = transitionActivity
    val selection = remember(state.config.id) { CardDeletionSelection() }
    val pageConfig = settingsVisualConfig(state.config)
    val pageColor = settingsPageBackground(pageConfig)
    val listBackdrop = rememberGlassLayerBackdrop(GlassBackdropDomain.Content, "course-management-list") {
        drawRect(pageColor)
        drawContent()
    }
    var hiddenGroupKey by remember { mutableStateOf<String?>(null) }

    BackHandler(onBack = onBack)
    Box(
        Modifier.fillMaxSize()
    ) {
        if (groups.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.course_management_empty_current), color = foreground.copy(alpha = 0.62f))
            }
        } else {
            val listState = rememberLazyStaggeredGridState()
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(2),
                state = listState,
                modifier = Modifier.fillMaxSize().glassBackdropProducer(listBackdrop).animateScrollToTop {
                    if (listState.canScrollBackward) listState.animateScrollToItem(0)
                },
                contentPadding = PaddingValues(
                    start = 12.dp,
                    top = detailContentTopPadding() + 8.dp,
                    end = 12.dp,
                    bottom = if (selection.active) detailContentBottomPadding() + CardDeleteBottomSpace else 16.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalItemSpacing = 8.dp
            ) {
                staggeredItems(groups, key = ManagedCourseGroup::key) { group ->
                    ManagedCourseListCard(
                        group = group,
                        config = state.config,
                        periods = effectivePeriods,
                        selection = selection,
                        enabled = hiddenGroupKey == null,
                        sourceHidden = hiddenGroupKey == group.key,
                        onClick = { sourceBounds, currentBounds ->
                            if (hiddenGroupKey != null || selection.active) return@ManagedCourseListCard
                            scope.launch {
                                val fullFrame = captureTransitionFrame()
                                if (selection.active || hiddenGroupKey != null) return@launch
                                val sourceSnapshot = fullFrame?.cropToCourseManagementBounds(
                                    sourceBounds,
                                    transitionRootPosition
                                )
                                val sourceActivity = activity ?: return@launch
                                val sourceOverlay = sourceActivity.window.decorView.overlay
                                if (sourceSnapshot == null) return@launch
                                val openingSourcePlaceholder = BitmapDrawable(
                                    sourceActivity.resources,
                                    sourceSnapshot
                                ).apply {
                                    setBounds(
                                        sourceBounds.left.roundToInt(),
                                        sourceBounds.top.roundToInt(),
                                        sourceBounds.right.roundToInt(),
                                        sourceBounds.bottom.roundToInt()
                                    )
                                }
                                val sourceHandoffReleased = AtomicBoolean(false)
                                val releaseOpeningSource = {
                                    if (sourceHandoffReleased.compareAndSet(false, true)) {
                                        sourceOverlay.remove(openingSourcePlaceholder)
                                    }
                                }
                                val sourceHandoffAttached = runCatching {
                                    sourceOverlay.add(openingSourcePlaceholder)
                                    true
                                }.getOrDefault(false)
                                if (!sourceHandoffAttached) return@launch
                                hiddenGroupKey = group.key
                                withFrameNanos { }
                                withFrameNanos { }
                                val cleanBackground = captureTransitionFrame()
                                if (cleanBackground == null) {
                                    releaseOpeningSource()
                                    hiddenGroupKey = null
                                    return@launch
                                }
                                val launched = onOpenCourse(
                                    group.representative.id,
                                    sourceBounds,
                                    {
                                        currentBounds().takeIf {
                                            currentGroups.any { current -> current.key == group.key &&
                                                current.courses.any { it.id == group.representative.id } }
                                        }
                                    },
                                    AnchoredMorphSnapshots(
                                        background = cleanBackground,
                                        source = sourceSnapshot
                                    ),
                                    releaseOpeningSource,
                                    { hiddenGroupKey = null }
                                )
                                if (!launched) {
                                    releaseOpeningSource()
                                    hiddenGroupKey = null
                                }
                            }
                        }
                    )
                }
            }
        }
        CardSelectionChrome(
            selection = selection,
            cards = remember(groups) { groups.associateBy(ManagedCourseGroup::key) },
            config = pageConfig,
            backdrop = listBackdrop,
            confirmationTitle = stringResource(R.string.course_management_delete_title),
            confirmationMessage = { count -> resources.getString(R.string.course_management_delete_message, count) },
            onDelete = { selected -> onDelete(selected.flatMap(ManagedCourseGroup::courses)) }
        )
    }

}

@Composable
private fun ManagedCourseListCard(
    group: ManagedCourseGroup,
    config: ScheduleConfigEntity,
    periods: List<PeriodEntity>,
    selection: CardDeletionSelection,
    enabled: Boolean,
    sourceHidden: Boolean,
    onClick: (Rect, () -> Rect?) -> Unit
) {
    var sourceBounds by remember(group.key) { mutableStateOf<Rect?>(null) }
    var coordinates by remember(group.key) { mutableStateOf<LayoutCoordinates?>(null) }
    DisposableEffect(group.key) { onDispose { coordinates = null } }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { coordinates = it; sourceBounds = it.boundsInWindow() }
            .clip(CourseManagementCardShape)
            .cardSelectionInteraction(selection, group.key, enabled, appUsesDarkTheme(config)) {
                sourceBounds?.let { bounds ->
                    onClick(bounds) {
                        coordinates?.takeIf { it.isAttached }?.let { current ->
                            val visible = current.boundsInWindow()
                            // A clipped/recycled lazy item is not a reliable system return target.
                            visible.takeIf { it.width >= current.size.width - 1f &&
                                it.height >= current.size.height - 1f }
                        }
                    }
                }
            }
    ) {
        ManagedCourseListCardContent(
            group = group,
            config = config,
            periods = periods,
            checkedForDeletion = if (selection.active) group.key in selection.selectedKeys else null,
            selectionEnabled = enabled && !selection.deleting,
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = if (sourceHidden) 0f else 1f }
        )
    }
}

/** Opaque host selected only after ColorOS accepts the Home → course-management session. */
private fun Bitmap.cropToCourseManagementBounds(bounds: Rect, rootPosition: Offset): Bitmap? =
    runCatching {
        val left = (bounds.left - rootPosition.x).roundToInt().coerceIn(0, width - 1)
        val top = (bounds.top - rootPosition.y).roundToInt().coerceIn(0, height - 1)
        val cropWidth = bounds.width.roundToInt().coerceIn(1, width - left)
        val cropHeight = bounds.height.roundToInt().coerceIn(1, height - top)
        Bitmap.createBitmap(this, left, top, cropWidth, cropHeight)
    }.getOrNull()

/** Shared by the painted card and its native transition; course chips have a separate tint. */
internal fun managedCourseCardSurfaceColor(surface: Color, selected: Boolean = false): Color {
    val fill = surface.copy(alpha = 0.86f)
    return if (selected) Color.Black.copy(alpha = 0.08f).compositeOver(fill) else fill
}

@Composable
internal fun ManagedCourseListCardContent(
    group: ManagedCourseGroup,
    config: ScheduleConfigEntity,
    periods: List<PeriodEntity>,
    modifier: Modifier,
    selected: Boolean = false,
    checkedForDeletion: Boolean? = null,
    selectionEnabled: Boolean = true,
) {
    val resources = LocalContext.current.resources
    val representative = group.representative
    val cardColor = courseCardBaseColor(config, representative)
    val textColor = appPanelForegroundColor(config)
    val summaryColor = textColor.copy(alpha = 0.78f)
    val locations = remember(group.courses) {
        group.courses.mapNotNull { it.location?.trim()?.takeIf(String::isNotEmpty) }
            .distinct().joinToString(" · ")
    }
    val teachers = remember(group.courses) {
        group.courses.mapNotNull { it.teacher?.trim()?.takeIf(String::isNotEmpty) }
            .distinct().joinToString(" · ")
    }
    val daySummaries = remember(group.courses, periods, config.weekStartsOnSunday) {
        buildManagedCourseDaySummaries(group.courses, periods, config.weekStartsOnSunday)
    }
    Column(
        modifier = modifier
            .background(
                managedCourseCardSurfaceColor(MaterialTheme.colorScheme.surfaceContainerHigh, selected),
                CourseManagementCardShape
            )
            .padding(horizontal = 14.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .width(3.dp)
                    .height(24.dp)
                    .clip(Capsule())
                    .background(cardColor)
            )
            if (group.isExam) {
                Text(
                    text = stringResource(R.string.schedule_item_exam),
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 8.dp)
                        .background(MaterialTheme.colorScheme.secondaryContainer, Capsule())
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }
            Text(
                representative.name,
                color = textColor,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp, lineHeight = 22.sp),
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                softWrap = true,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 8.dp)
            )
            if (checkedForDeletion != null) {
                CardSelectionCheck(checkedForDeletion, selectionEnabled, appUsesDarkTheme(config))
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_left),
                    contentDescription = null,
                    tint = textColor.copy(alpha = 0.70f),
                    modifier = Modifier.size(16.dp).graphicsLayer { rotationZ = 180f }
                )
            }
        }
        if (locations.isNotEmpty() || teachers.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (locations.isNotEmpty()) {
                    ManagedCourseCardMetadata(CouiIcons.Filled.Location, stringResource(R.string.course_management_location), locations, summaryColor)
                }
                if (teachers.isNotEmpty()) {
                    ManagedCourseCardMetadata(CouiIcons.Filled.UserCircle, stringResource(R.string.course_management_teacher), teachers, summaryColor)
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            daySummaries.take(4).forEach { day ->
                ManagedCourseArrangementChip(resources.weekdayName(day.weekday), day.times, cardColor, summaryColor)
            }
            if (daySummaries.size > 4) {
                ManagedCourseArrangementChip(null, listOf(stringResource(R.string.course_management_day_count, daySummaries.size - 4)), cardColor, summaryColor)
            }
        }
    }
}

@Composable
private fun ManagedCourseCardMetadata(icon: ImageVector, label: String, value: String, textColor: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = label, tint = textColor.copy(alpha = 0.62f), modifier = Modifier.size(15.dp))
        Text(
            value,
            color = textColor,
            style = MaterialTheme.typography.bodySmall.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
            lineHeight = 20.sp,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ManagedCourseArrangementChip(day: String?, times: List<String>, courseColor: Color, textColor: Color) {
    val style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 17.sp,
        platformStyle = PlatformTextStyle(includeFontPadding = false))
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(courseColor.copy(alpha = 0.10f))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Outlined.Schedule, contentDescription = stringResource(R.string.course_management_arrangement_label), tint = textColor.copy(alpha = 0.68f),
            modifier = Modifier.size(13.dp))
        if (day != null) Text(day, color = textColor, style = style, maxLines = 1, softWrap = false)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            times.forEach { time ->
                Text(time, color = textColor, style = style, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
internal fun HomeMenuActivitySourceFallback(
    config: ScheduleConfigEntity,
    highlightedRowIndex: Int
) {
    val foreground = appPanelForegroundColor(config)
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f), CourseManagementCardShape)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        listOf(
            stringResource(R.string.home_menu_day_week), stringResource(R.string.home_menu_add_single),
            stringResource(R.string.home_menu_course_management), stringResource(R.string.home_menu_import_code_file),
            stringResource(R.string.home_menu_edu_import), stringResource(R.string.home_menu_schedule_settings),
            stringResource(R.string.home_menu_schedule_manager)
        )
            .forEachIndexed { index, label ->
                Row(
                    Modifier.fillMaxWidth().height(42.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .width(3.dp)
                            .height(24.dp)
                            .clip(Capsule())
                            .background(
                                if (index == highlightedRowIndex) foreground.copy(alpha = 0.34f)
                                else Color.Transparent
                            )
                    )
                    Text(
                        label,
                        color = foreground.copy(
                            alpha = if (index == highlightedRowIndex) 1f else 0.74f
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(start = 10.dp)
                    )
                }
            }
    }
}
