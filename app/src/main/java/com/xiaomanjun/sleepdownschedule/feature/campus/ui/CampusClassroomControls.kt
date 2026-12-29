package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.icons.CouiIcons
import com.itos.coui.picker.CalendarPicker
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.theme.CouiTheme
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusQueryOption
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusQueryParameter
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusQueryWidget
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusTimeSlot
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.CampusServiceFilters
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

internal val classroomAccent = Color(0xFF1683EB)

@Composable
private fun ClassroomChip(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    horizontalPadding: Int = 6,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val colors = CouiTheme.colorScheme
    Box(
        modifier.heightIn(min = 34.dp).clip(CouiCapsuleShape)
            .background(if (active) classroomAccent else colors.onSurface.copy(alpha = 0.10f))
            .semantics { selected = active }.clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = horizontalPadding.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (active) Color.White else colors.onSurface, fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold, lineHeight = 18.sp)
    }
}

@Composable
internal fun classroomDayLabel(day: LocalDate, today: LocalDate): String {
    val date = stringResource(R.string.campus_classrooms_day_label, day.monthValue, day.dayOfMonth)
    return if (day == today) stringResource(R.string.campus_classrooms_today_label, date) else date
}

@Composable
private fun ClassroomWeek(
    label: String,
    days: List<LocalDate>,
    today: LocalDate,
    current: String,
    onChange: (String) -> Unit,
) {
    val day = days.firstOrNull { it.toString() == current } ?: today
    val week = days.indexOf(day) / 7
    val weekLabel = stringResource(if (week == 0) R.string.campus_classrooms_this_week else R.string.campus_classrooms_next_week)
    val heading = "$weekLabel · ${classroomDayLabel(day, today)}"
    val colors = CouiTheme.colorScheme
    var calendar by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().animateContentSize(tween(190)).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(CouiCapsuleShape).clickable(role = Role.Button) { calendar = !calendar },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(CouiIcons.Calendar, label, tint = classroomAccent, modifier = Modifier.size(16.dp))
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Text(heading, color = colors.onSurface, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                    modifier = Modifier.weight(1f, fill = false))
                Icon(CouiIcons.Next, null, tint = colors.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp).size(12.dp).graphicsLayer { rotationZ = if (calendar) -90f else 90f })
            }
            Box(Modifier.size(34.dp).background(colors.onSurface.copy(alpha = 0.1f), CircleShape),
                contentAlignment = Alignment.Center) {
                Icon(CouiIcons.Calendar, null, tint = colors.onSurface, modifier = Modifier.size(18.dp))
            }
        }
        if (calendar) {
            CalendarPicker(
                modifier = Modifier.fillMaxWidth(), value = day, minDate = days.first(), maxDate = days.last(),
                today = today, dark = CouiTheme.isDark, accent = classroomAccent,
                onValueChange = { calendar = false; onChange(it.toString()) },
            )
        } else Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            for (date in days.drop(week * 7).take(7)) {
                val active = date == day
                val caption = classroomDayLabel(date, today)
                Column(
                    Modifier.weight(1f).clip(CouiCapsuleShape).semantics { selected = active; contentDescription = caption }
                        .clickable(role = Role.Button) { onChange(date.toString()) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                        fontSize = 12.sp, lineHeight = 17.sp, color = colors.onSurfaceVariant)
                    Box(Modifier.size(33.dp).background(if (active) classroomAccent else Color.Transparent, CircleShape),
                        contentAlignment = Alignment.Center) {
                        Text(date.dayOfMonth.toString(), color = when {
                            active -> Color.White
                            date.isBefore(today) -> colors.onSurfaceVariant
                            else -> colors.onSurface
                        }, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

// Day parts are visual groups only. An identifier and the hours for a section always come from the school.
private fun CampusTimeSlot.dayPart(): Int = when (start.substringBefore(':').toIntOrNull() ?: -1) {
    in 0..11 -> R.string.campus_classrooms_morning
    in 12..13 -> R.string.campus_classrooms_noon
    in 14..17 -> R.string.campus_classrooms_afternoon
    in 18..23 -> R.string.campus_classrooms_evening
    else -> R.string.campus_classrooms_periods
}

@Composable
internal fun classroomSpanLabel(span: IntRange?, periods: List<CampusTimeSlot>): String? {
    val start = periods.firstOrNull { it.number == span?.first } ?: return null
    val end = periods.firstOrNull { it.number == span?.last } ?: return null
    val label = if (start == end) stringResource(R.string.campus_classrooms_single_period, start.number)
        else stringResource(R.string.campus_classrooms_period_range, start.number, end.number)
    return "$label · ${start.start}–${end.end}"
}

@Composable
private fun ClassroomPeriods(
    field: CampusQueryParameter,
    current: String,
    periods: List<CampusTimeSlot>,
    onChange: (String) -> Unit,
) {
    var anchor by remember(field, periods) { mutableStateOf<Int?>(null) }
    var preview by remember(field, periods) { mutableStateOf<IntRange?>(null) }
    val selected = preview ?: current.takeIf { it.isNotBlank() }?.let(field::parseRange)
    val commit by rememberUpdatedState(onChange)
    val haptic = LocalHapticFeedback.current
    val chips = remember(field, periods) { mutableMapOf<Int, LayoutCoordinates>() }
    val container = remember { arrayOfNulls<LayoutCoordinates>(1) }
    // Measure the actual chips. Campus-specific breaks and font scaling can both wrap rows.
    val slide = Modifier.onGloballyPositioned { container[0] = it }.pointerInput(field, periods, haptic) {
        fun periodAt(point: Offset): Int? {
            val parent = container[0]?.takeIf { it.isAttached } ?: return null
            return chips.entries.firstOrNull { (_, chip) ->
                chip.isAttached && parent.localBoundingBoxOf(chip, clipBounds = false).contains(point)
            }?.key
        }
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val start = periodAt(down.position) ?: return@awaitEachGesture
            val first = awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                ?: return@awaitEachGesture
            fun extend(point: Offset) {
                val end = periodAt(point) ?: return
                val range = minOf(start, end)..maxOf(start, end)
                if (range == preview) return
                preview = range
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            preview = start..start
            extend(first.position)
            try {
                val released = drag(first.id) { change ->
                    change.consume()
                    extend(change.position)
                }
                if (released) preview?.let {
                    anchor = null
                    commit("${it.first}-${it.last}")
                }
            } finally {
                preview = null
            }
        }
    }
    val colors = CouiTheme.colorScheme
    Column(Modifier.fillMaxWidth().then(slide).padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(CouiIcons.Time, field.label.resolve(), tint = classroomAccent, modifier = Modifier.size(16.dp))
            Text(classroomSpanLabel(selected, periods) ?: stringResource(R.string.campus_classrooms_pick_period),
                fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = colors.onSurface, modifier = Modifier.weight(1f))
            Text(stringResource(R.string.campus_classrooms_all_day),
                color = if (selected == null) CampusControlTokens.AccentSchool else colors.onSurfaceVariant,
                fontSize = 13.sp, modifier = Modifier.clip(CouiCapsuleShape).semantics { this.selected = selected == null }
                    .clickable(role = Role.Button) { anchor = null; onChange("") }.padding(horizontal = 7.dp, vertical = 6.dp))
        }
        val groups = remember(periods) { periods.groupBy { it.dayPart() } }
        for ((label, slots) in groups) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.width(76.dp)) {
                    Text(stringResource(label), color = colors.onSurface, fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold, lineHeight = 15.sp)
                    Text("${slots.first().start}–${slots.last().end}", color = colors.onSurfaceVariant,
                        fontSize = 10.sp, lineHeight = 13.sp)
                }
                BoxWithConstraints(Modifier.weight(1f)) {
                    val gap = 6.dp
                    val minWidth = (36.dp * LocalDensity.current.fontScale).coerceAtLeast(36.dp)
                    val count = ((maxWidth + gap) / (minWidth + gap)).toInt().coerceIn(1, 5)
                    val width = (maxWidth - gap * (count - 1)) / count
                    FlowRow(
                        Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap),
                        verticalArrangement = Arrangement.spacedBy(gap),
                    ) {
                        for (slot in slots) {
                            val number = slot.number
                            val description = stringResource(R.string.campus_classrooms_period, number, slot.start, slot.end)
                            ClassroomChip(number.toString(), selected?.contains(number) == true,
                                Modifier.width(width).onGloballyPositioned { chips[number] = it }
                                    .semantics { contentDescription = description }) {
                                val first = anchor?.takeIf { selected?.first == it && selected.last == it }
                                if (first == null) {
                                    anchor = number
                                    onChange("$number-$number")
                                } else {
                                    anchor = null
                                    onChange(if (first == number) "" else "${minOf(first, number)}-${maxOf(first, number)}")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun CampusQueryParameter.choices(values: Map<String, String>, filters: CampusServiceFilters) =
    (available(values) + filters.options[key].orEmpty()).distinctBy { it.value }

internal fun CampusQueryParameter.inClassroomPicker() = widget == CampusQueryWidget.DATE ||
    widget == CampusQueryWidget.TIME || (widget == CampusQueryWidget.CHOICE && key in setOf("campus", "building", "floor"))

@Composable
internal fun ClassroomFilters(
    fields: List<CampusQueryParameter>,
    days: List<LocalDate>,
    today: LocalDate,
    values: Map<String, String>,
    filters: CampusServiceFilters,
    loading: Set<String>,
    backdrop: Backdrop?,
    change: (String, String) -> Unit,
) {
    val dates = fields.filter { it.widget == CampusQueryWidget.DATE }
    val times = fields.filter { it.widget == CampusQueryWidget.TIME && filters.periods.any { slot -> slot.number in it.bounds } }
    if (dates.isNotEmpty() || times.isNotEmpty()) {
        CampusCouiGroup(backdrop, title = stringResource(R.string.campus_classrooms_select_time), topSpacing = 4.dp) {
            for (field in dates) key(field.key) {
                ClassroomWeek(field.label.resolve(), days, today, values[field.key].orEmpty()) { change(field.key, it) }
            }
            for (field in times) key(field.key) {
                if (dates.isNotEmpty() || field != times.first()) CampusCouiDivider()
                ClassroomPeriods(field, values[field.key].orEmpty(), filters.periods.filter { it.number in field.bounds }) {
                    change(field.key, it)
                }
            }
        }
    }
    val places = fields.filter { it.widget == CampusQueryWidget.CHOICE && it.inClassroomPicker() }
    if (places.isEmpty()) return
    val campus = places.firstOrNull { it.key == "campus" }
    val building = places.firstOrNull { it.key == "building" }
    val headerCampus = campus?.takeIf { building != null && it.choices(values, filters).isNotEmpty() }
    CampusCouiGroup(
        backdrop, topSpacing = 8.dp,
        title = if (building != null) stringResource(R.string.campus_classrooms_select_building) else places.first().label.resolve(),
        headerActions = {
            if (headerCampus != null) {
                val choices = headerCampus.choices(values, filters)
                CampusCouiDropdownItem(
                    title = headerCampus.label.resolve(), summary = null, backdrop = backdrop,
                    items = choices.map(CampusQueryOption::label), selectedIndex = choices.indexOfFirst { it.value == values[headerCampus.key] },
                    enabled = headerCampus.key !in loading, inline = true,
                    onSelectedIndexChange = { change(headerCampus.key, choices[it].value) },
                )
            }
        },
    ) {
        for ((index, field) in (places - listOfNotNull(headerCampus)).withIndex()) key(field.key) {
            val choices = field.choices(values, filters)
            if (index > 0) CampusCouiDivider()
            if (choices.isEmpty()) {
                CampusCouiItem(title = field.label.resolve(), enabled = false)
            } else Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)) {
                if (index > 0) Text(field.label.resolve(), color = CouiTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                FlowRow(
                    Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (option in choices) {
                        ClassroomChip(option.label, option.value == values[field.key].orEmpty(),
                            horizontalPadding = 13, enabled = field.key !in loading) {
                            change(field.key, option.value)
                        }
                    }
                }
            }
        }
    }
}
