package com.sleepdown.backdrop.internal

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.snapshots.SnapshotStateObserver
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.test.Test
import kotlin.test.assertEquals

class DynamicOutlineCacheTest {
    @Test fun fixedHostObservesShapeStateAndRetainsUnchangedOutline() {
        val edge = mutableStateOf(10f)
        var recordings = 0
        val dynamicShape = object : Shape {
            override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
                recordings++
                return Outline.Rectangle(Rect(0f, 0f, edge.value * density.density, size.height))
            }
        }
        val provider = ShapeProvider({ dynamicShape })
        fun outline(density: Float = 1f) = provider.shape.createOutline(
            Size(100f, 100f), LayoutDirection.Ltr, Density(density)
        ) as Outline.Rectangle

        assertEquals(10f, outline().rect.right)
        assertEquals(10f, outline().rect.right)
        assertEquals(1, recordings)
        edge.value = 30f
        assertEquals(30f, outline().rect.right)
        assertEquals(2, recordings)
        assertEquals(60f, outline(2f).rect.right)
        assertEquals(3, recordings)
    }

    @Test fun createOutlineDoesNotFlushPendingGlobalSnapshotNotifications() {
        val pending = mutableStateOf(0)
        var applied = 0
        val handle = Snapshot.registerApplyObserver { _, _ -> applied++ }
        try {
            pending.value = 1
            ShapeProvider({ RectangleShape }).snapshot(Size(100f, 40f), LayoutDirection.Ltr, Density(1f))
            assertEquals(0, applied)
        } finally {
            handle.dispose()
            Snapshot.sendApplyNotifications()
        }
    }

    @Test fun cachedDynamicOutlineStillRegistersReadsWithOuterObserver() {
        val edge = mutableStateOf(10f)
        var recordings = 0
        val dynamicShape = object : Shape {
            override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
                recordings++
                return Outline.Rectangle(Rect(0f, 0f, edge.value * density.density, size.height))
            }
        }
        val provider = ShapeProvider({ dynamicShape })
        val size = Size(100f, 100f)
        val density = Density(1f)
        assertEquals(10f, (provider.shape.createOutline(size, LayoutDirection.Ltr, density) as Outline.Rectangle).rect.right)
        assertEquals(1, recordings)

        val observer = SnapshotStateObserver { it() }
        var invalidations = 0
        observer.start()
        try {
            observer.observeReads("layer", { invalidations++ }) {
                val cached = provider.shape.createOutline(size, LayoutDirection.Ltr, density) as Outline.Rectangle
                assertEquals(10f, cached.rect.right)
            }
            assertEquals(1, recordings)

            Snapshot.withMutableSnapshot { edge.value = 24f }
            Snapshot.sendApplyNotifications()
            assertEquals(1, invalidations)
            assertEquals(24f, (provider.shape.createOutline(size, LayoutDirection.Ltr, density) as Outline.Rectangle).rect.right)
            assertEquals(2, recordings)
        } finally {
            observer.stop()
            observer.clear()
        }
    }
}
