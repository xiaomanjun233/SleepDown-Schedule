package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import android.app.Application
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Velocity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CampusCardLayoutTest {
    private val login = CampusServiceId.Login
    private val assistant = CampusServiceId.Assistant
    private val classrooms = CampusServiceId.Classrooms
    private val cards = listOf(login, classrooms, assistant)

    @Test fun accountIsMandatoryAndSchoolPreferencesSurviveMissingCapabilitiesAndCancel() {
        val context = RuntimeEnvironment.getApplication()
        val editor = CampusCardEditor(context, "school")
        editor.begin(cards)
        editor.update(login, size = CampusCardSize.Compact, hidden = true)
        editor.update(classrooms, size = CampusCardSize.Panel)
        editor.arrange(editor.items(cards).moveCard(login, classrooms))
        editor.update(assistant, hidden = true)
        editor.close(true)
        val restored = CampusCardEditor(context, "school")
        assertEquals(listOf(classrooms, login, assistant), restored.items(cards).map { it.id })
        assertFalse(restored.items(cards)[1].hidden)
        assertTrue(restored.items(cards).last().hidden)
        val limited = listOf(login, assistant)
        restored.begin(limited)
        restored.update(assistant, hidden = false)
        restored.close(false)
        assertTrue(restored.items(limited).last().hidden)
        restored.begin(limited)
        restored.update(assistant, hidden = false)
        restored.close(true)
        assertEquals(CampusCardSize.Panel, restored.items(cards).first().size)
        assertFalse(restored.items(cards).last().hidden)
        assertEquals(campusDefaults(cards), CampusCardEditor(context, "other-school").items(cards))
        restored.begin(cards)
        restored.reset(cards)
        restored.close(true)
        assertEquals(campusDefaults(cards), restored.items(cards))
    }

    @Test fun minimumCannotGrowFromAnInwardDragAndFlingOnlyAssistsItsOwnAxis() {
        val pitch = Offset(200f, 100f)
        val small = CampusCardSize.Compact
        for (right in listOf(false, true)) {
            assertEquals(small, small.resized(Offset(-165f, -90f), pitch, right, Velocity(-2000f, -1700f)))
            assertEquals(small, small.resized(Offset(0f, 40f), pitch, right))
            assertEquals(small, small.resized(Offset(0f, 40f), pitch, right, Velocity(1800f, -1500f)))
            assertEquals(CampusCardSize.Tile, small.resized(Offset(0f, 40f), pitch, right, Velocity(0f, 1300f)))
            assertEquals(CampusCardSize.Row, small.resized(Offset(172f, 51f), pitch, right))
            assertEquals(CampusCardSize.Panel, small.resized(Offset(150f, 93f), pitch, right))
        }
    }

    @Test fun rightEdgePreviewUsesTheSameTravelAsTheSnapAndBlockedAxesCannotSteer() {
        val small = CampusCardSize.Compact
        val pitch = Offset(200f, 100f)
        assertEquals(100f, small.resizeDisplacement(Offset(35f, 0f), pitch, true).x, 0.01f)
        assertEquals(CampusCardSize.Row, small.resized(Offset(36f, 0f), pitch, true))
        assertEquals(CampusCardSize.Tile, small.resized(Offset(-190f, 80f), pitch, false))
        assertEquals(Offset.Zero, small.resizeDisplacement(Offset(-100f, -50f), pitch, true))
    }

    @Test fun reorderUsesTheWholeTileWithAHysteresisBandBetweenColumns() {
        val items = cards.map { CampusItem(it, CampusCardSize.Compact) }
        val reorder = CampusReorder(items, campusSlots(items).first(), Offset(200f, 100f))
        assertEquals(login, reorder.at(Offset(101f, 0f)).first().id)
        assertEquals(classrooms, reorder.at(Offset(120f, 0f)).first().id)
        assertEquals(classrooms, reorder.at(Offset(99f, 0f)).first().id)
        assertEquals(login, reorder.at(Offset(70f, 0f)).first().id)
    }

    @Test fun smallMovementAcrossTheResizeBoundaryDoesNotReflowTwice() {
        val pitch = Offset(200f, 100f)
        val small = CampusCardSize.Compact
        val tall = small.resized(Offset(0f, 52f), pitch, false)
        assertEquals(CampusCardSize.Tile, tall)
        assertEquals(tall, small.resized(Offset(0f, 49f), pitch, false, preview = tall))
        assertEquals(small, small.resized(Offset(0f, 39f), pitch, false, preview = tall))
    }

    @Test fun mixedSpansNeverOverlapAndTheGridCanExtendBeyondTheInitialRevealRows() {
        val all = CampusServiceId.entries
        for (seed in 0..255) {
            val items = all.mapIndexed { index, id ->
                CampusItem(id, CampusCardSize.entries[(seed shr ((index % 4) * 2)) and 3])
            }
            val slots = campusSlots(items)
            val cells = mutableSetOf<Pair<Int, Int>>()
            for (slot in slots) {
                val columns = if (slot.item.size.wide) 2 else 1
                for (x in slot.column until slot.column + columns) for (y in slot.row until slot.endRow) {
                    assertTrue(x in 0..1)
                    assertTrue(cells.add(x to y))
                }
            }
        }
        assertEquals(16, campusSlots(all.map { CampusItem(it, CampusCardSize.Panel) }).maxOf { it.endRow })
    }
}
