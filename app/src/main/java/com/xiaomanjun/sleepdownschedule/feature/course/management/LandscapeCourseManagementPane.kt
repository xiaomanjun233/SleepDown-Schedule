package com.xiaomanjun.sleepdownschedule.feature.course.management

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.domain.schedule.effectiveWeekPeriods
import com.xiaomanjun.sleepdownschedule.ui.designsystem.CardDeleteBottomSpace
import com.xiaomanjun.sleepdownschedule.ui.designsystem.CardDeletionSelection
import com.xiaomanjun.sleepdownschedule.ui.designsystem.CardSelectionChrome
import com.xiaomanjun.sleepdownschedule.ui.designsystem.CourseManagementCardShape
import com.xiaomanjun.sleepdownschedule.ui.designsystem.cardSelectionInteraction
import com.xiaomanjun.sleepdownschedule.ui.interaction.LandscapePageTransition
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.animateScrollToTop
import com.xiaomanjun.sleepdownschedule.ui.settings.settingsCouiPageBackground
import com.xiaomanjun.sleepdownschedule.ui.environment.settingsVisualConfig
import com.xiaomanjun.sleepdownschedule.ui.settings.CouiSettingsTheme
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassLayerBackdrop
import com.xiaomanjun.sleepdownschedule.glass.ui.appPanelForegroundColor

/** Selection keeps the original group snapshot until its draft has been saved or discarded. */
@Composable
internal fun LandscapeCourseManagementPane(
    state: AppState,
    visible: Boolean,
    onSave: (List<CourseEntity>, List<CourseEntity>, (Boolean) -> Unit) -> Unit,
    onDelete: suspend (List<CourseEntity>) -> Unit,
    onExitHandlerChange: (((() -> Unit) -> Unit)?) -> Unit,
    modifier: Modifier = Modifier
) {
    val groups = remember(state.courses) { buildManagedCourseGroups(state.courses) }
    val listState = rememberLazyStaggeredGridState()
    var selected by remember(state.config.id) { mutableStateOf(groups.firstOrNull()) }
    // The home host retains this pane. Release the editor only once the last outgoing frame
    // is gone, keeping the list position and resolving a renamed group by its surviving rows.
    if (!visible) {
        LaunchedEffect(groups) {
            val previous = selected ?: return@LaunchedEffect
            val ids = previous.courses.mapTo(hashSetOf()) { it.id }
            selected = groups.firstOrNull { group -> group.courses.any { it.id in ids } }
        }
        return
    }
    val effectivePeriods = remember(state.config, state.periods, state.timetableCatalog) {
        state.effectiveWeekPeriods()
    }
    val selection = remember(state.config.id) { CardDeletionSelection() }
    var exitHandler by remember { mutableStateOf<((() -> Unit) -> Unit)?>(null) }
    var selectionMoving by remember { mutableStateOf(false) }
    val latestExitHandler by rememberUpdatedState(exitHandler)
    val latestSelectionMoving by rememberUpdatedState(selectionMoving)
    val latestOnExitHandlerChange by rememberUpdatedState(onExitHandlerChange)
    val requestExit = remember(selection) {
        { action: () -> Unit ->
            if (!latestSelectionMoving && !selection.deleting) latestExitHandler?.invoke(action) ?: action()
        }
    }
    DisposableEffect(requestExit) {
        latestOnExitHandlerChange(requestExit)
        onDispose { latestOnExitHandlerChange(null) }
    }
    fun selectGroup(group: ManagedCourseGroup?) {
        exitHandler = null
        selected = group
    }
    val ink = appPanelForegroundColor(state.config)
    val pageConfig = settingsVisualConfig(state.config)
    val dark = appUsesDarkTheme(pageConfig)
    val pageColor = settingsCouiPageBackground(dark)
    val listBackdrop = rememberGlassLayerBackdrop(GlassBackdropDomain.Content, "landscape-course-management-list") {
        drawRect(pageColor)
        drawContent()
    }
    BoxWithConstraints(modifier.fillMaxSize().background(pageColor)) {
        val listWidth = (maxWidth * 0.48f).coerceIn(280.dp, 520.dp).coerceAtMost(maxWidth * 0.52f)
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.width(listWidth).fillMaxHeight()) {
                val insets = WindowInsets.safeDrawing.asPaddingValues()
                val bottomSpace = if (selection.active) CardDeleteBottomSpace else 12.dp
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Fixed(2), state = listState,
                    modifier = Modifier.fillMaxSize().glassBackdropProducer(listBackdrop).animateScrollToTop {
                        if (listState.canScrollBackward) listState.animateScrollToItem(0)
                    },
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp,
                        top = insets.calculateTopPadding() + 12.dp,
                        bottom = insets.calculateBottomPadding() + bottomSpace),
                    verticalItemSpacing = 10.dp, horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item(span = StaggeredGridItemSpan.FullLine) {
                        val title = if (selection.active) Modifier.graphicsLayer { alpha = 0f }.clearAndSetSemantics { }
                            else Modifier
                        Text(stringResource(com.xiaomanjun.sleepdownschedule.R.string.course_management_title), color = ink, style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold, modifier = title.padding(vertical = 12.dp))
                    }
                    items(groups, key = { it.key }) { group ->
                        val active = selected?.courses?.any { course -> group.courses.any { it.id == course.id } } == true
                        val gesture = Modifier.fillMaxWidth().clip(CourseManagementCardShape)
                            .cardSelectionInteraction(selection, group.key, !selectionMoving, dark, onLongClick = {
                                val startSelection = {
                                    selectGroup(null)
                                    selection.start(group.key)
                                }
                                exitHandler?.invoke(startSelection) ?: startSelection()
                            }) {
                                if (!active) {
                                    val open = { selectGroup(group) }
                                    exitHandler?.invoke(open) ?: open()
                                }
                            }
                        ManagedCourseListCardContent(group, state.config, effectivePeriods, gesture,
                            selected = active,
                            checkedForDeletion = if (selection.active) group.key in selection.selectedKeys else null,
                            selectionEnabled = !selection.deleting)
                    }
                    if (groups.isEmpty()) item(span = StaggeredGridItemSpan.FullLine) {
                        Text(stringResource(com.xiaomanjun.sleepdownschedule.R.string.course_management_empty), color = ink.copy(alpha = 0.64f))
                    }
                }
                val resources = LocalContext.current.resources
                CouiSettingsTheme(pageConfig) {
                    CardSelectionChrome(
                        selection = selection,
                        cards = remember(groups) { groups.associateBy(ManagedCourseGroup::key) },
                        config = pageConfig,
                        backdrop = listBackdrop,
                        confirmationTitle = stringResource(com.xiaomanjun.sleepdownschedule.R.string.course_management_delete_title),
                        confirmationMessage = { count -> resources.getString(com.xiaomanjun.sleepdownschedule.R.string.course_management_delete_message, count) },
                        onDelete = { checked -> onDelete(checked.flatMap(ManagedCourseGroup::courses)) }
                    )
                }
            }
            Box(Modifier.padding(vertical = 28.dp).width(0.5.dp).fillMaxHeight().background(ink.copy(alpha = 0.10f)))
            LandscapePageTransition(selected, Modifier.weight(1f).fillMaxHeight(), onMovingChange = { selectionMoving = it }) { group ->
                if (group == null) {
                    Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                        Text(stringResource(com.xiaomanjun.sleepdownschedule.R.string.course_management_select_hint), color = ink.copy(alpha = 0.60f))
                    }
                } else key(state.config.id, group.key) {
                    CourseManagementDetailPage(group = group, state = state,
                        onBack = { selectGroup(null) }, onSave = onSave,
                        onExitHandlerChange = { handler ->
                            if (selected?.key == group.key) exitHandler = handler
                        })
                }
            }
        }
    }
}
