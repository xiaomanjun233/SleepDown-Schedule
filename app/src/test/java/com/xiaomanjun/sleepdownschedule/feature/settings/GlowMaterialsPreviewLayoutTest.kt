package com.xiaomanjun.sleepdownschedule.feature.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class GlowMaterialsPreviewLayoutTest {
    @Test
    fun heightConstrainedPhoneCropKeepsOverlayCenteredAndProportional() {
        // 380dp x 174dp at 3x density => 1140px x 522px (scale = 1.0)
        val layout = computeGlowPreviewLayout(containerWidthPx = 1140f, containerHeightPx = 522f)
        assertEquals(1884f, layout.baseWidthPx, 1e-3f)
        assertEquals(522f, layout.baseHeightPx, 1e-3f)
        assertEquals(-372f, layout.baseLeftPx, 1e-3f)
        assertEquals(0f, layout.baseTopPx, 1e-3f)
        assertEquals(-372f + GlowPreviewOverlayLeftPx, layout.overlayLeftPx, 1e-3f)
        assertEquals(GlowPreviewOverlayTopPx, layout.overlayTopPx, 1e-3f)
        assertEquals(GlowPreviewOverlayWidthPx, layout.overlayWidthPx, 1e-3f)
        assertEquals(GlowPreviewOverlayHeightPx, layout.overlayHeightPx, 1e-3f)
    }

    @Test
    fun widthConstrainedTabletCropScalesBaseAndOverlayByExactSameFactor() {
        // Wide tablet container: 2400px x 522px -> width dominates, scale = 2400 / 1884
        val layout = computeGlowPreviewLayout(containerWidthPx = 2400f, containerHeightPx = 522f)
        val expectedScale = 2400f / 1884f
        assertEquals(0f, layout.baseLeftPx, 1e-3f)
        assertEquals((522f - 522f * expectedScale) / 2f, layout.baseTopPx, 1e-3f)
        assertEquals(GlowPreviewOverlayLeftPx * expectedScale, layout.overlayLeftPx, 1e-3f)
        assertEquals(
            layout.baseTopPx + GlowPreviewOverlayTopPx * expectedScale,
            layout.overlayTopPx,
            1e-3f,
        )
        assertEquals(GlowPreviewOverlayWidthPx * expectedScale, layout.overlayWidthPx, 1e-3f)
        assertEquals(GlowPreviewOverlayHeightPx * expectedScale, layout.overlayHeightPx, 1e-3f)
    }

    @Test
    fun zeroContainerProducesEmptyLayout() {
        val layout = computeGlowPreviewLayout(0f, 522f)
        assertEquals(0f, layout.baseWidthPx, 1e-3f)
        assertEquals(0f, layout.overlayWidthPx, 1e-3f)
    }
}
