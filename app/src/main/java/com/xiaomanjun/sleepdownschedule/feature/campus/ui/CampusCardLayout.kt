package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.util.lerp
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.LauncherDragMotion
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCacheStore
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusPack

internal fun academicServices(pack: CampusPack): List<CampusServiceId> = buildList {
    val grades = pack.recordsCapability(CampusCacheStore.CapabilityGrades)
    if (pack.recordsCapability(CampusCacheStore.CapabilityExams) != null) add(CampusServiceId.Exams)
    if (grades != null) add(CampusServiceId.Grades)
    val credits = pack.recordsCapability(CampusCacheStore.CapabilityCredits) != null ||
        grades?.columns?.any { it.key == "credits" } == true
    if (credits) add(CampusServiceId.Credits)
    if (pack.timetableCapability() != null) add(minOf(size, 2), CampusServiceId.Update)
}

// One horizontal step covers two logical columns. Single-column buttons are never valid.
internal enum class CampusCardSize(val wide: Boolean, val tall: Boolean) {
    Compact(false, false), Row(true, false), Tile(false, true), Panel(true, true);

    val cornerWeight get() = if (tall) CampusControlTokens.CardCornerWeight else CampusControlTokens.CapsuleWeight

    // During a page expansion the radius has its own trajectory. Start at a round
    // end and move towards the page corner, without stretching a full-height pill.
    fun pageCornerWeight(progress: Float) =
        lerp(cornerWeight.coerceAtLeast(2f), CampusControlTokens.CardCornerWeight, progress)

    companion object {
        fun from(wide: Boolean, tall: Boolean) = entries.first { it.wide == wide && it.tall == tall }
    }
}

internal data class CampusItem(
    val id: CampusServiceId,
    val size: CampusCardSize,
    val hidden: Boolean = false,
)

internal data class CampusSlot(val item: CampusItem, val column: Int, val row: Int) {
    val endRow get() = row + if (item.size.tall) 2 else 1
}

internal fun campusDefaults(available: List<CampusServiceId>): List<CampusItem> {
    val metrics = available.filter { it == CampusServiceId.Exams || it == CampusServiceId.Grades }
    val shortcuts = available - metrics.toSet() - CampusServiceId.Login - CampusServiceId.Assistant
    return available.distinct().map { id ->
        val size = when (id) {
            CampusServiceId.Login, CampusServiceId.Assistant -> CampusCardSize.Row
            in metrics -> if (metrics.size == 1 && shortcuts.size < 2) CampusCardSize.Row else CampusCardSize.Tile
            else -> if (shortcuts.size % 2 == 1 && id == shortcuts.last()) CampusCardSize.Row else CampusCardSize.Compact
        }
        CampusItem(id, size)
    }
}

/** First free rectangle in reading order. Tall tiles reserve both rows before the next item. */
internal fun campusSlots(items: List<CampusItem>): List<CampusSlot> {
    val occupied = IntArray(items.size * 2)
    return items.filterNot { it.hidden }.map { item ->
        val rows = if (item.size.tall) 2 else 1
        val mask = if (item.size.wide) 3 else 1
        var cell = 0
        while (true) {
            val col = cell % 2
            val row = cell / 2
            val bits = mask shl col
            if (bits <= 3 && (row until row + rows).all { occupied[it] and bits == 0 }) break
            cell++
        }
        val row = cell / 2
        val col = cell % 2
        for (y in row until row + rows) occupied[y] = occupied[y] or (mask shl col)
        CampusSlot(item, col, row)
    }
}

internal fun List<CampusItem>.moveCard(from: CampusServiceId, to: CampusServiceId): List<CampusItem> {
    val a = indexOfFirst { it.id == from }
    val b = indexOfFirst { it.id == to }
    if (a == b || a < 0 || b < 0) return this
    return toMutableList().apply { add(b, removeAt(a)) }
}

/** A candidate is a complete, legal layout. Compare the held card's visual centre with its
 * possible centres, so moving a large card by its edge cannot skip a row or oscillate. */
internal class CampusReorder(private val original: List<CampusItem>, source: CampusSlot, pitch: Offset) {
    private val targets = original.filterNot { it.hidden }.map { item ->
        val order = original.moveCard(source.item.id, item.id)
        val dest = campusSlots(order).first { it.item.id == source.item.id }
        val delta = Offset((dest.column - source.column) * pitch.x, (dest.row - source.row) * pitch.y)
        delta to order
    }.sortedBy { it.second != original }.distinctBy { it.first }
    private val margin = pitch.y * 0.12f
    private var current = targets.first()

    fun at(delta: Offset): List<CampusItem> {
        val next = targets.minBy { (it.first - delta).getDistanceSquared() }
        if (next !== current && (next.first - delta).getDistance() + margin < (current.first - delta).getDistance()) {
            current = next
        }
        return current.second
    }
}

// Filter impossible travel before deciding between an axial and a diagonal drag.
// Map the short outward stroke at the screen edge onto the same range as the preview.
internal fun CampusCardSize.resizeDisplacement(travel: Offset, pitch: Offset, rightColumn: Boolean): Offset {
    val axes = LauncherDragMotion.axes(Offset(
        if (wide) travel.x.coerceAtMost(0f) else travel.x.coerceAtLeast(0f),
        if (tall) travel.y.coerceAtMost(0f) else travel.y.coerceAtLeast(0f),
    ))
    val widthStep = if (rightColumn) minOf(pitch.x, pitch.y * 0.7f) else pitch.x
    return Offset(axes.x * (pitch.x / widthStep.coerceAtLeast(1f)), axes.y)
}

internal fun CampusCardSize.resized(
    travel: Offset,
    pitch: Offset,
    rightColumn: Boolean,
    velocity: Velocity = Velocity.Zero,
    preview: CampusCardSize = this,
): CampusCardSize {
    val delta = resizeDisplacement(travel, pitch, rightColumn)
    fun expand(large: Boolean, present: Boolean, distance: Float, step: Float, speed: Float): Boolean {
        // Crossing back to the source requires a deliberate reversal, even at finger-up.
        val ratio = if (large != present) 0.40f else LauncherDragMotion.resizeThreshold(distance, speed)
        val threshold = step * ratio
        return if (large) distance >= -threshold else distance > threshold
    }
    return CampusCardSize.from(
        expand(wide, preview.wide, delta.x, pitch.x, velocity.x),
        expand(tall, preview.tall, delta.y, pitch.y, velocity.y),
    )
}

// Only stable UI identifiers are stored. A temporarily missing school capability must
// neither become visible nor lose its position when the user edits the remaining cards.
internal class CampusCardEditor(context: Context, private val school: String) {
    private val prefs = context.applicationContext.getSharedPreferences("campus_card_layout_v1", Context.MODE_PRIVATE)
    private var saved by mutableStateOf(decode(prefs.getString(school, null).orEmpty()))
    private var draft by mutableStateOf<List<CampusItem>?>(null)
    val galleryVisible = mutableStateOf(false)
    val editing get() = draft != null

    fun items(available: List<CampusServiceId>): List<CampusItem> {
        val selected = draft ?: saved
        val defaults = campusDefaults(available)
        return selected.filter { it.id in available } + defaults.filter { item -> selected.none { it.id == item.id } }
    }

    fun begin(available: List<CampusServiceId>) {
        // Keep inactive entries in their original slots across a partial edit.
        draft = saved + campusDefaults(available).filter { item -> saved.none { it.id == item.id } }
    }

    fun showGallery(show: Boolean) { galleryVisible.value = show && editing }

    fun update(id: CampusServiceId, size: CampusCardSize? = null, hidden: Boolean? = null) {
        draft = draft?.map { item ->
            if (item.id != id) item else item.copy(
                size = size ?: item.size,
                hidden = id != CampusServiceId.Login && (hidden ?: item.hidden),
            )
        }
    }

    fun arrange(order: List<CampusItem>) {
        val next = order.iterator()
        val visible = order.mapTo(mutableSetOf()) { it.id }
        draft = draft?.map { if (it.id in visible) next.next() else it }
    }

    fun reset(available: List<CampusServiceId>) {
        draft = campusDefaults(available) + saved.filter { it.id !in available }
        galleryVisible.value = false
    }

    fun close(save: Boolean) {
        if (save) {
            saved = draft ?: return
            prefs.edit().putString(school, saved.joinToString(",") { "${it.id.name}/${it.size.name}/${it.hidden}" }).apply()
        }
        galleryVisible.value = false
        draft = null
    }

    private fun decode(raw: String) = raw.split(',').mapNotNull { token ->
        val fields = token.split('/')
        val id = CampusServiceId.entries.find { it.name == fields.first() } ?: return@mapNotNull null
        val size = CampusCardSize.entries.find { it.name == fields.getOrNull(1) } ?: return@mapNotNull null
        CampusItem(id, size, id != CampusServiceId.Login && fields.getOrNull(2) == "true")
    }.distinctBy { it.id }
}
