package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.shape.CouiShape
import com.itos.coui.theme.CouiTheme
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusQueryParameter
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusRecord
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusTimeSlot
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.CampusServiceFilters
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.ClassroomKey
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.classroomKey
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownPickerDialog
import kotlinx.coroutines.CancellationException

// Scoped to a single foreground result. Closing the sheet cancels the fetch, and
// changing any filter, refreshing or leaving the page drops every cached period.
internal class ClassroomDayState {
    var room by mutableStateOf<CampusRecord?>(null)
        private set
    var visible by mutableStateOf(false)
        private set
    private var scope: Map<String, String>? = null
    private var known = emptyMap<Int, Set<ClassroomKey>>()

    fun open(record: CampusRecord) {
        room = record
        visible = true
    }

    fun close() { visible = false }
    fun finished() { if (!visible) room = null }

    suspend fun load(
        room: CampusRecord,
        input: Map<String, String>,
        periods: List<CampusTimeSlot>,
        query: suspend (List<Int>) -> Map<Int, Set<ClassroomKey>>,
    ): Map<Int, Boolean> {
        if (scope != input) {
            scope = input
            known = emptyMap()
        }
        val missing = periods.map { it.number }.filterNot(known::containsKey)
        if (missing.isNotEmpty()) {
            val results = query(missing)
            if (scope == input && visible && room == this.room) known = known + results
        }
        val key = room.classroomKey()
        return known.mapValues { (_, rooms) -> key in rooms }
    }
}

@Composable
internal fun ClassroomDayDialog(
    state: ClassroomDayState,
    time: CampusQueryParameter,
    values: Map<String, String>,
    filters: CampusServiceFilters,
    query: suspend (Map<String, String>, List<Int>) -> Map<Int, Set<ClassroomKey>>,
) {
    val room = state.room ?: return
    val key = room.classroomKey()
    val periods = filters.periods.filter { it.number in time.bounds }
    val span = values[time.key]?.takeIf { it.isNotBlank() }?.let(time::parseRange)
    // Only narrow an all-buildings request with an unambiguous identifier from this school.
    val building = filters.options["building"]?.singleOrNull { it.label == key.building }
    val input = if (building != null && values["building"].isNullOrBlank() && values["floor"].isNullOrBlank())
        values + ("building" to building.value) else values
    var retry by remember(room) { mutableIntStateOf(0) }
    var loading by remember(room) { mutableStateOf(true) }
    var status by remember(room) { mutableStateOf(emptyMap<Int, Boolean>()) }
    LaunchedEffect(state.visible, room, retry) {
        if (!state.visible) return@LaunchedEffect
        loading = true
        try {
            status = state.load(room, input, periods) { query(input, it) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Retain completed periods. The remaining cells stay unknown and can be retried.
        }
        loading = false
    }

    val embedded = LocalCampusEmbeddedSettings.current
    val dark = !embedded || CouiTheme.isDark
    val config = remember(dark) { defaultConfig().copy(followSystemDarkMode = false, darkMode = dark) }
    val actions = buildList {
        if (!loading && status.size < periods.size) add(LiquidAlertAction(
            label = stringResource(R.string.campus_action_retry), style = LiquidAlertActionStyle.Primary,
            dismissOnClick = false, onClick = { retry++ },
        ))
        add(LiquidAlertAction(
            label = stringResource(R.string.campus_classrooms_close), style = LiquidAlertActionStyle.Secondary,
            onClick = state::close,
        ))
    }
    SleepDownPickerDialog(
        show = state.visible, title = listOf(key.building, room.title).filter { it.isNotBlank() }.joinToString(" · "),
        config = config, onDismissRequest = state::close, onDismissFinished = state::finished,
        scrollableContent = true, actions = actions, contentSpacing = 10.dp,
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
    ) {
        val colors = CouiTheme.colorSchemeFor(dark)
        val floor = if (key.floor.toIntOrNull() == null) key.floor else stringResource(R.string.campus_classrooms_floor, key.floor)
        val place = listOf(key.campus, floor).filter { it.isNotBlank() }.joinToString(" · ")
        val info = listOf(
            R.string.campus_classrooms_location to place,
            R.string.campus_classrooms_usage to room.fields["usage"].orEmpty(),
            R.string.campus_classrooms_capacity to room.fields["capacity"].orEmpty(),
        )
        for ((label, value) in info) {
            if (value.isBlank() || value == "—") continue
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(label), color = colors.onSurfaceVariant, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text(value, color = colors.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                    textAlign = TextAlign.End, modifier = Modifier.weight(1.6f))
            }
        }
        ClassroomDayGrid(periods, span, status, loading, dark)
        Spacer(Modifier.fillMaxWidth().heightIn(min = 0.5.dp).background(colors.outlineVariant))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            if (loading) CircularProgressIndicator(Modifier.padding(end = 8.dp).size(14.dp), strokeWidth = 1.5.dp, color = classroomAccent)
            Text(stringResource(when {
                loading -> R.string.campus_classrooms_day_loading
                status.isEmpty() -> R.string.campus_classrooms_day_failed
                else -> R.string.campus_classrooms_day_hint
            }), color = colors.onSurfaceVariant, fontSize = 12.sp, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun ClassroomDayGrid(
    periods: List<CampusTimeSlot>,
    span: IntRange?,
    status: Map<Int, Boolean>,
    loading: Boolean,
    dark: Boolean,
) {
    val colors = CouiTheme.colorSchemeFor(dark)
    val green = if (dark) CampusControlTokens.AccentGrades else Color(0xFF007947)
    val unknown = if (loading) colors.onSurfaceVariant else if (dark) Color(0xFFFFBF55) else Color(0xFF985700)
    val free = stringResource(R.string.campus_classrooms_free)
    val busy = stringResource(R.string.campus_classrooms_busy)
    val missing = stringResource(R.string.campus_classrooms_unknown)
    val chosen = stringResource(R.string.campus_classrooms_selected)
    val shape = CouiShape(6.dp)
    val muted = colors.onSurface.copy(alpha = 0.1f)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        for (line in periods.chunked(7)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                for (slot in line) {
                    val selected = span?.contains(slot.number) == true
                    val state = status[slot.number]
                    val label = when (state) { true -> free; false -> busy; null -> missing }
                    val tint = when (state) { true -> green; false -> colors.onSurfaceVariant; null -> unknown }
                    val caption = stringResource(R.string.campus_classrooms_period, slot.number, slot.start, slot.end) +
                        " · " + label + if (selected) " · $chosen" else ""
                    Box(Modifier.weight(1f).heightIn(min = 28.dp)
                        .background(if (state == false) muted else tint.copy(alpha = 0.16f), shape)
                        .then(if (selected) Modifier.border(1.5.dp, classroomAccent, shape) else Modifier)
                        .semantics { contentDescription = caption }, contentAlignment = Alignment.Center) {
                        Text(slot.number.toString(), color = tint, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    }
                }
                repeat(7 - line.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val legend = buildList {
            add(free to green.copy(alpha = 0.24f))
            add(busy to muted)
            if (status.size < periods.size && !loading) add(missing to unknown.copy(alpha = 0.4f))
            if (span != null) add(chosen to Color.Transparent)
        }
        for ((label, color) in legend) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                val box = Modifier.size(10.dp)
                Spacer(if (label == chosen) box.border(1.dp, classroomAccent, shape) else box.background(color, shape))
                Text(label, fontSize = 11.sp, color = colors.onSurfaceVariant)
            }
        }
    }
}
