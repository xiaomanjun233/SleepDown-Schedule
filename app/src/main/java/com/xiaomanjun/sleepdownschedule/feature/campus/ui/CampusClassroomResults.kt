package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.icons.CouiIcons
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.theme.CouiTheme
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusQueryParameter
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusQueryWidget
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusRecord
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusTimeSlot
import java.time.LocalDate

private data class ClassroomLocation(val campus: String, val building: String, val floor: String)

private fun CampusRecord.location(): ClassroomLocation {
    fun read(key: String) = fields[key].orEmpty().trim().takeUnless { it == "—" }.orEmpty()
    return ClassroomLocation(read("campus"), read("building"), read("floor"))
}

internal fun LazyListScope.classroomResults(
    records: List<CampusRecord>,
    backdrop: Backdrop?,
    columnLabels: Map<String, String>,
    parameters: List<CampusQueryParameter>,
    values: Map<String, String>,
    periods: List<CampusTimeSlot>,
    today: LocalDate,
    onRoomClick: ((CampusRecord) -> Unit)? = null,
    onAdjust: (() -> Unit)? = null,
) {
    val groups = records.groupBy { it.location() }
    val campus = groups.keys.map { it.campus }.distinct().singleOrNull().orEmpty()
    item("room-count") {
        val date = parameters.firstOrNull { it.widget == CampusQueryWidget.DATE }?.let { values[it.key] }
            ?.takeIf { it.isNotEmpty() }?.let(LocalDate::parse)
        val time = parameters.firstOrNull { it.widget == CampusQueryWidget.TIME }
        val span = time?.let { values[it.key]?.takeIf(String::isNotBlank)?.let(it::parseRange) }
        val subtitle = listOfNotNull(
            date?.let { classroomDayLabel(it, today) },
            if (time == null) null else classroomSpanLabel(span, periods) ?: stringResource(R.string.campus_classrooms_all_day),
        ).joinToString("  ")
        val colors = CouiTheme.colorScheme
        CampusCouiGroup(backdrop, topSpacing = 12.dp) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(records.size.toString(), color = colors.onSurface, fontWeight = FontWeight.Bold, fontSize = 28.sp,
                    modifier = Modifier.alignByBaseline())
                Text(stringResource(R.string.campus_classrooms_count), color = colors.onSurface, fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f).alignByBaseline())
                if (campus.isNotEmpty()) Text(campus, color = colors.onSurfaceVariant, fontSize = 12.sp,
                    textAlign = TextAlign.End, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(0.65f).alignByBaseline())
            }
            if (subtitle.isNotEmpty()) {
                CampusCouiDivider()
                val adjust = if (onAdjust == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onAdjust)
                Row(Modifier.fillMaxWidth().then(adjust).padding(horizontal = 16.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(CouiIcons.Calendar, null, tint = classroomAccent, modifier = Modifier.size(16.dp))
                    Text(subtitle, fontSize = 13.sp, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f))
                    if (onAdjust != null) {
                        Text(stringResource(R.string.campus_classrooms_adjust), color = CampusControlTokens.AccentSchool, fontSize = 13.sp)
                        Icon(CouiIcons.Next, null, tint = CampusControlTokens.AccentSchool, modifier = Modifier.size(12.dp))
                    }
                }
            }
        }
    }
    for ((location, rooms) in groups) {
        item(key = "rooms:${location.campus}:${location.building}:${location.floor}") {
            val floor = if (location.floor.toIntOrNull() == null) location.floor
                else stringResource(R.string.campus_classrooms_floor, location.floor)
            val heading = listOf(location.campus.takeUnless { it == campus }, location.building, floor)
                .filterNotNull().filter { it.isNotBlank() }.joinToString(" · ")
            ClassroomRoomGrid(heading, rooms, columnLabels, backdrop, onRoomClick)
        }
    }
}

@Composable
private fun classroomDetails(room: CampusRecord, labels: Map<String, String>): String {
    // Keep custom details, including unkeyed columns. Strip only a single matching label and value.
    val rest = room.details.toMutableList()
    for (key in listOf("campus", "building", "floor", "capacity", "usage")) {
        val value = room.fields[key] ?: continue
        val label = labels[key] ?: continue
        rest.remove(if (label.isEmpty()) value else "$label: $value")
    }
    val capacity = room.fields["capacity"]?.takeIf { it.isNotBlank() }?.let {
        if (it.toIntOrNull() == null) it else stringResource(R.string.campus_classrooms_seats, it)
    }
    return (listOfNotNull(capacity, room.fields["usage"]) + rest).filter { it.isNotBlank() && it != "—" }
        .joinToString(" · ")
}

@Composable
private fun ClassroomRoomGrid(
    title: String,
    rooms: List<CampusRecord>,
    labels: Map<String, String>,
    backdrop: Backdrop?,
    onRoomClick: ((CampusRecord) -> Unit)?,
) {
    var open by rememberSaveable(title, rooms) { mutableStateOf(true) }
    var limit by remember(rooms) { mutableStateOf(18) }
    val colors = CouiTheme.colorScheme
    val badge = CampusControlTokens.StatusSuccess
    CampusCouiGroup(backdrop, topSpacing = 13.dp) {
        Column(Modifier.fillMaxWidth().animateContentSize(tween(190))) {
            if (title.isNotEmpty()) {
                val action = stringResource(if (open) R.string.campus_classrooms_collapse else R.string.campus_classrooms_expand)
                Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = action) { open = !open }
                    .padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(title, color = colors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f))
                    Text(stringResource(R.string.campus_classrooms_rooms, rooms.size), color = badge, fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.background(badge.copy(alpha = 0.16f), CouiCapsuleShape)
                            .padding(horizontal = 8.dp, vertical = 2.dp))
                    Icon(CouiIcons.Next, null, tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(13.dp).graphicsLayer { rotationZ = if (open) -90f else 90f })
                }
            }
            if (open) BoxWithConstraints(Modifier.fillMaxWidth()) {
                val minWidth = 106.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
                val columns = (maxWidth / minWidth).toInt().coerceIn(1, 3)
                val line = colors.onSurface.copy(alpha = 0.16f)
                Column {
                    for ((index, row) in rooms.take(limit).chunked(columns).withIndex()) {
                        if (index > 0 || title.isNotEmpty()) Spacer(Modifier.fillMaxWidth().height(0.5.dp).background(line))
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                            for (i in 0 until columns) {
                                if (i > 0) Spacer(Modifier.width(0.5.dp).fillMaxHeight().background(line))
                                val room = row.getOrNull(i)
                                val tap = if (room == null || onRoomClick == null) Modifier else Modifier.clickable(
                                    role = Role.Button, onClickLabel = stringResource(R.string.campus_classrooms_day_open),
                                ) { onRoomClick(room) }
                                Column(Modifier.weight(1f).fillMaxHeight().then(tap).padding(vertical = 12.dp, horizontal = 11.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)) cell@{
                                    if (room == null) return@cell
                                    Text(room.title, fontSize = 16.sp, lineHeight = 21.sp,
                                        fontWeight = FontWeight.Bold, color = colors.onSurface)
                                    val info = classroomDetails(room, labels)
                                    if (info.isNotBlank()) Text(info, fontSize = 11.sp, lineHeight = 16.sp,
                                        color = colors.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    if (limit < rooms.size) {
                        CampusCouiDivider()
                        Text(stringResource(R.string.campus_classrooms_more, rooms.size - limit),
                            modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { limit += 18 }.padding(16.dp),
                            color = CampusControlTokens.AccentSchool, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}
