package com.xiaomanjun.sleepdownschedule.app.ui.home.menu

import androidx.compose.ui.geometry.Rect
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.HomeAnchoredMorphState
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.HomeAnchoredOverlayKind
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.HomeAnchoredOverlayPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class HomeMenuStateTest {
    private val menu = HomeMenuState(HomeAnchoredMorphState())
    private val button = Rect(12f, 30f, 54f, 72f)

    @Test
    fun tinyAnchorDefersOpeningUntilLayoutAndClearsOldMenuBounds() {
        menu.addButtonBounds = Rect(0f, 0f, 2f, 42f)
        menu.menuBoundsInRoot = button
        menu.open(HomeAnchoredOverlayKind.Add)
        assertNull(menu.request)
        assertEquals(HomeAnchoredOverlayKind.Add, menu.pending)
        menu.addButtonBounds = button
        menu.open(HomeAnchoredOverlayKind.Add, 0.91f)
        assertNull(menu.pending)
        assertNull(menu.menuBoundsInRoot)
        assertEquals(button, menu.request?.sourceBoundsInRoot)
        assertEquals(0.91f, menu.request!!.sourcePressedScale, 0f)
    }

    @Test
    fun closingMenuAllowsReversalOnlyFromItsOwnButton() {
        menu.motion.renderedKind = HomeAnchoredOverlayKind.Personalize
        menu.motion.phase = HomeAnchoredOverlayPhase.Closing
        menu.addButtonBounds = button
        menu.personalizeButtonBounds = button
        menu.open(HomeAnchoredOverlayKind.Add)
        assertNull(menu.request)
        menu.toggle(HomeAnchoredOverlayKind.Personalize)
        assertEquals(HomeAnchoredOverlayKind.Personalize, menu.request?.kind)
        menu.toggle(HomeAnchoredOverlayKind.Personalize)
        assertNull(menu.request)
    }

    @Test
    fun returnKeepsFirstSpringOriginAndReleasesAllSourceFlags() {
        menu.addButtonBounds = button
        menu.follow(Rect(5f, 5f, 6f, 6f))
        val first = requireNotNull(menu.followThrough)
        menu.follow(button)
        assertSame(first, menu.followThrough)
        assertEquals(0.30f, first.startScale, 0f)
        menu.launched = true
        menu.sourceHidden = true
        menu.destinationOwnsButtonReturn = true
        menu.releaseSource()
        assertFalse(menu.launched || menu.sourceHidden || menu.destinationOwnsButtonReturn)
    }
}
