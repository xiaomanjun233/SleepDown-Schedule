package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCacheStore
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusPack
import kotlinx.coroutines.launch

internal fun academicServices(pack: CampusPack): List<CampusServiceId> = buildList {
    val grades = pack.recordsCapability(CampusCacheStore.CapabilityGrades)
    if (pack.recordsCapability(CampusCacheStore.CapabilityExams) != null) add(CampusServiceId.Exams)
    if (grades != null) add(CampusServiceId.Grades)
    val credits = pack.recordsCapability(CampusCacheStore.CapabilityCredits) != null ||
        grades?.columns?.any { it.key == "credits" } == true
    // When three entries are available the update row spans the full width below the metrics.
    if (credits) add(CampusServiceId.Credits)
    if (pack.timetableCapability() != null) add(minOf(size, 2), CampusServiceId.Update)
}

private fun CampusGridMetrics.serviceHeight(count: Int) = when (count) {
    1 -> rowHeight
    2 -> tileSide
    3 -> tileSide + gap + rowHeight
    else -> tileSide * 2 + gap
}

@Composable
internal fun CampusServicePager(
    academicCount: Int,
    extensionCount: Int,
    modifier: Modifier,
    grid: CampusGridMetrics,
    pull: CampusPullState,
    content: @Composable (Int) -> Unit,
) {
    val spacing = Arrangement.spacedBy(grid.gap, Alignment.CenterVertically)
    if (extensionCount == 0) {
        Column(modifier, verticalArrangement = spacing) { content(0) }
        return
    }
    val pager = rememberPagerState { 2 }
    val scope = rememberCoroutineScope()
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxWidth().height(grid.serviceHeight(maxOf(academicCount, extensionCount))),
            pageSpacing = grid.gap,
            userScrollEnabled = pull.phase == CampusControlPhase.Expanded,
        ) { page ->
            Column(Modifier.fillMaxSize(), verticalArrangement = spacing) { content(page) }
        }
        Row(
            Modifier.height(22.dp).padding(top = 6.dp).graphicsLayer { alpha = pull.rowRevealProgress(3) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (index in 0..1) {
                val selected = index == pager.currentPage
                val name = stringResource(if (index == 0) R.string.campus_page_academic else R.string.campus_page_services)
                Box(
                    modifier = Modifier.width(40.dp).height(20.dp)
                        .semantics { contentDescription = name }
                        .selectable(selected, role = Role.Tab) { scope.launch { pager.animateScrollToPage(index) } },
                    contentAlignment = if (index == 0) Alignment.CenterEnd else Alignment.CenterStart,
                ) {
                    Box(
                        Modifier.padding(horizontal = 4.dp)
                            .size(width = if (selected) 17.dp else 6.dp, height = 6.dp)
                            .background(CampusControlTokens.TextPrimary.copy(alpha = if (selected) 0.95f else 0.4f), CircleShape)
                    )
                }
            }
        }
    }
}
