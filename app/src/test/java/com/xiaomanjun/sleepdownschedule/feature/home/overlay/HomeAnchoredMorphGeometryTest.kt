package com.xiaomanjun.sleepdownschedule.feature.home.overlay

import com.xiaomanjun.sleepdownschedule.transition.legacy.AnchoredPanelMotion
import com.xiaomanjun.sleepdownschedule.transition.legacy.HomeAnchoredMorphOpenDurationMillis
import com.xiaomanjun.sleepdownschedule.transition.legacy.HomeAnchoredOpenSettleStartFraction
import com.xiaomanjun.sleepdownschedule.transition.legacy.HomeAnchoredMorphPinchFraction
import com.xiaomanjun.sleepdownschedule.transition.legacy.homeAnchoredOpenMotionProgress
import com.xiaomanjun.sleepdownschedule.transition.legacy.homeAnchoredCloseMotionProgress
import com.xiaomanjun.sleepdownschedule.transition.legacy.HomeMorphEasingStyle
import com.xiaomanjun.sleepdownschedule.transition.legacy.HomeAnchoredMorphGeometry
import com.xiaomanjun.sleepdownschedule.transition.legacy.homeAnchoredMorphGeometry
import com.xiaomanjun.sleepdownschedule.transition.legacy.HomeMenuDestinationLegacyMotion
import com.xiaomanjun.sleepdownschedule.transition.legacy.homeMenuDestinationContentAlpha
import com.xiaomanjun.sleepdownschedule.transition.legacy.homeMenuDestinationRenderedCornerRadiusPx
import com.xiaomanjun.sleepdownschedule.transition.legacy.homeMenuDestinationTrajectoryGeometry

import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.HomeAddMenuSelectionCornerDp
import com.xiaomanjun.sleepdownschedule.feature.home.*
import com.xiaomanjun.sleepdownschedule.transition.legacy.anchoredStableContentOffsetPx

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import com.xiaomanjun.sleepdownschedule.core.ui.layout.calculateHomeAdaptiveMetrics
import com.xiaomanjun.sleepdownschedule.core.ui.layout.contentRectPx

class HomeAnchoredMorphGeometryTest {
    private val source = Rect(880f, 48f, 922f, 90f)
    private val target = Rect(606f, 104f, 808f, 272f)
    private val destination = Rect(100f, 200f, 900f, 1400f)
    private val menuRect = Rect(700f, 104f, 900f, 300f)
    private val button = Rect(880f, 48f, 922f, 90f)

    @Test
    fun openingStartsAtSourceButton() {
        val geometry = geometry(progress = 0f)

        assertRectEquals(source, geometry.rect)
        assertEquals(1f, geometry.sourceAlpha, Tolerance)
        assertEquals(0f, geometry.contentAlpha, Tolerance)
    }

    @Test
    fun openingKeepsTheRealSourceCornerOnItsFirstFrame() {
        val geometry = homeAnchoredMorphGeometry(
            source = source,
            target = target,
            rawProgress = 0f,
            closing = false,
            sourceCornerRadiusPx = 12f,
            pinchDiameterPx = 10f,
            minimumDropPx = 36f,
            maximumDropPx = 72f,
            maximumArcPx = 48f,
            targetCornerRadiusPx = 26f
        )

        assertEquals(12f, geometry.cornerRadiusPx, Tolerance)
    }

    @Test
    fun openingPinchesToTenPixelDropletAfterFalling() {
        val geometry = geometry(progress = HomeAnchoredMorphPinchFraction)

        assertEquals(10f, geometry.rect.width, Tolerance)
        assertEquals(10f, geometry.rect.height, Tolerance)
        assertEquals(source.center.x, geometry.rect.center.x, Tolerance)
        assertTrue(geometry.rect.center.y > source.center.y)
    }

    @Test
    fun liquidMenuKeepsTheAnchorAndPanelAtBothHandoffs() {
        for (panel in listOf(target, menuRect, destination)) {
            for (closing in listOf(false, true)) {
                val atButton = HomeMenuMotion.Liquid.frame(source, panel, 0f, closing, 1f, 30f)
                val atPanel = HomeMenuMotion.Liquid.frame(source, panel, 1f, closing, 1f, 30f)
                assertRectEquals(source, atButton.glass.drop)
                assertEquals(source.height / 2f, atButton.glass.dropRadius, Tolerance)
                assertEquals(1f, atButton.sourceAlpha, Tolerance)
                assertEquals(0f, atButton.contentAlpha, Tolerance)
                assertRectEquals(panel, atPanel.glass.drop)
                assertEquals(30f, atPanel.glass.dropRadius, Tolerance)
                assertEquals(2.5f, atPanel.glass.exponent, Tolerance)
                assertEquals(1f, atPanel.contentAlpha, Tolerance)
                assertEquals(1f, atPanel.contentScale, Tolerance)
                assertEquals(0f, atPanel.contentOffset, Tolerance)
                assertEquals(0f, atPanel.motionBlur, Tolerance)
            }
        }
    }

    @Test
    fun liquidMenuSettlesVerticallyBeforeItsWidthAndUsesAnIndependentReturn() {
        val motion = HomeMenuMotion.Liquid
        fun opening(ms: Float) = motion.frame(source, target, ms / motion.openMillis, false, 1f, 30f)
        assertEquals(.5f, opening(40f).contentAlpha, Tolerance)
        assertEquals(1.18f, opening(40f).contentScale, Tolerance)
        assertEquals(source.center.y + (target.center.y - source.center.y) * 1.10f,
            opening(175f).glass.drop.center.y, Tolerance)
        assertEquals(target.width * 254f / 250f, opening(275f).glass.drop.width, Tolerance)
        val returning = motion.frame(source, target, 1f - 60f / motion.closeMillis, true, 1f, 30f)
        assertEquals(source.center.y + (target.center.y - source.center.y) * 1.08f,
            returning.glass.drop.center.y, Tolerance)
        assertTrue(returning.motionBlur > 0f)
        assertTrue(returning.contentOffset > 0f)
    }

    @Test
    fun addMenuOuterCornerIsConcentricWithTheSelectionCapsule() {
        assertEquals(30f, HomeAddMenuTargetCornerDp, Tolerance)
        assertEquals(19f, HomeAddMenuSelectionCornerDp, Tolerance)
        assertEquals(11f, HomeAddMenuConcentricInsetDp, Tolerance)
        assertEquals(
            HomeAddMenuSelectionCornerDp + HomeAddMenuConcentricInsetDp,
            HomeAddMenuTargetCornerDp,
            Tolerance
        )
    }

    @Test
    fun addMenuHandsTheOuterClipBackToTheSettledGlassSurface() {
        assertTrue(homeAddMenuShellClipEnabled(HomeAnchoredOverlayPhase.Opening))
        assertTrue(!homeAddMenuShellClipEnabled(HomeAnchoredOverlayPhase.Open))
        assertTrue(homeAddMenuShellClipEnabled(HomeAnchoredOverlayPhase.Closing))
    }

    @Test
    fun destinationSharedTrajectoryStartsAtMenuAndEndsAtDestination() {
        assertRectEquals(menuRect, destinationTrajectoryGeometry(0f, false).rect)
        assertRectEquals(destination, destinationTrajectoryGeometry(1f, false).rect)
    }

    @Test
    fun destinationSharedTrajectoryReturnsDirectlyToCollapseButtonBounds() {
        assertRectEquals(destination, destinationTrajectoryGeometry(1f, true).rect)
        assertRectEquals(button, destinationTrajectoryGeometry(0f, true).rect)
        assertTrue(
            kotlin.math.abs(
                destinationTrajectoryGeometry(0f, true).rect.center.x - menuRect.center.x
            ) > 20f
        )
    }

    @Test
    fun destinationLegacyOpeningMovesAndGrowsDirectlyFromTheMenu() {
        val early = destinationTrajectoryGeometry(0.16f, false).rect

        assertTrue(early.center.x < menuRect.center.x)
        assertTrue(early.center.y > menuRect.center.y)
        assertTrue(early.width > menuRect.width)
        assertTrue(early.height > menuRect.height)
        assertTrue(early.width > 72f)
    }

    @Test
    fun destinationTrajectoryHelperMatchesTheLegacyDirectGeometry() {
        val helper = destinationTrajectoryGeometry(0.42f, false)
        val explicit = homeAnchoredMorphGeometry(
            source = menuRect,
            target = destination,
            rawProgress = 0.42f,
            closing = false,
            directClosing = true,
            directSourceCornerRadiusPx = HomeAddMenuTargetCornerDp,
            pinchDiameterPx = 18f,
            minimumDropPx = 12f,
            maximumDropPx = 72f,
            maximumArcPx = 88f,
            targetCornerRadiusPx = 32f,
            motionStyle = HomeMorphEasingStyle.Legacy
        )

        assertRectEquals(explicit.rect, helper.rect)
        assertEquals(explicit.cornerRadiusPx, helper.cornerRadiusPx, Tolerance)
        assertEquals(explicit.pathProgress, helper.pathProgress, Tolerance)
    }

    @Test
    fun destinationClosingReturnsContinuouslyToTheSourceButton() {
        assertRectEquals(destination, destinationTrajectoryGeometry(1f, true).rect)
        assertRectEquals(button, destinationTrajectoryGeometry(0f, true).rect)
        var previousDistance = Float.MAX_VALUE
        for (step in 20 downTo 0) {
            val geometry = destinationTrajectoryGeometry(step / 20f, true)
            val distance = (geometry.rect.center - button.center).getDistance()
            assertTrue(distance <= previousDistance + Tolerance)
            assertTrue(geometry.rect.width >= button.width - Tolerance)
            assertTrue(geometry.rect.width <= destination.width + Tolerance)
            previousDistance = distance
        }
    }

    @Test
    fun fullScreenDestinationRestoresRoundedShellImmediatelyOnClose() {
        val start = destinationTrajectoryGeometry(1f, true)
        val justStarted = destinationTrajectoryGeometry(0.99f, true)
        val endpoint = destinationTrajectoryGeometry(0f, true)

        assertEquals(
            46f,
            homeMenuDestinationRenderedCornerRadiusPx(
                geometry = start,
                rawProgress = 1f,
                isFullScreen = true,
                closing = true,
                sourceCornerRadiusPx = HomeAddMenuTargetCornerDp,
                collapseCornerRadiusPx = 21f,
                middleCornerRadiusPx = 46f
            ),
            Tolerance
        )
        assertEquals(
            46f,
            homeMenuDestinationRenderedCornerRadiusPx(
                geometry = justStarted,
                rawProgress = 0.99f,
                isFullScreen = true,
                closing = true,
                sourceCornerRadiusPx = HomeAddMenuTargetCornerDp,
                collapseCornerRadiusPx = 21f,
                middleCornerRadiusPx = 46f
            ),
            Tolerance
        )
        assertEquals(
            21f,
            homeMenuDestinationRenderedCornerRadiusPx(
                geometry = endpoint,
                rawProgress = 0f,
                isFullScreen = true,
                closing = true,
                sourceCornerRadiusPx = HomeAddMenuTargetCornerDp,
                collapseCornerRadiusPx = 21f,
                middleCornerRadiusPx = 46f
            ),
            Tolerance
        )
    }

    @Test
    fun stableActivityContentOffsetPreservesRootCoordinatesInsideAnimatedShell() {
        val rootExtent = 1080f
        val shellStart = 648f
        val shellExtent = 388f
        val rootPosition = 668f
        val stableChildPlacement = (shellExtent - rootExtent) / 2f
        val localOffset = anchoredStableContentOffsetPx(
            positionInRootPx = rootPosition,
            shellStartPx = shellStart,
            rootExtentPx = rootExtent,
            shellExtentPx = shellExtent
        )

        assertEquals(
            rootPosition,
            shellStart + stableChildPlacement + localOffset,
            Tolerance
        )
    }

    @Test
    fun personalizationDescendsFromItsPressedAnchorBeforeFinishingExpansion() {
        val start = homePersonalizationTrajectoryGeometry(source, destination, 0f, 28f, 1.04f)
        val middle = homePersonalizationTrajectoryGeometry(source, destination, 0.5f, 28f, 1.04f)
        val end = homePersonalizationTrajectoryGeometry(source, destination, 1f, 28f, 1.04f)

        assertEquals(source.width * 1.04f, start.rect.width, Tolerance)
        assertEquals(start.rect.width + (end.rect.width - start.rect.width) * middle.expansionProgress,
            middle.rect.width, Tolerance)
        assertTrue(middle.rect.center.y > start.rect.center.y +
            (end.rect.center.y - start.rect.center.y) * middle.expansionProgress)
        assertRectEquals(destination, end.rect)
    }

    @Test
    fun normalDestinationDefersFormContentUntilTheShellIsStableAndNeverBlursItOnOpen() {
        assertEquals(
            0f,
            homeMenuDestinationContentAlpha(
                rawProgress = HomeMenuDestinationLegacyMotion.NonFullscreenContentRevealStart,
                isFullScreen = false,
                closing = false
            ),
            Tolerance
        )
        assertTrue(
            homeMenuDestinationContentAlpha(
                rawProgress = 0.62f,
                isFullScreen = false,
                closing = false
            ) > 0f
        )
        assertEquals(
            1f,
            homeMenuDestinationContentAlpha(
                rawProgress = HomeMenuDestinationLegacyMotion.NonFullscreenContentRevealEnd,
                isFullScreen = false,
                closing = false
            ),
            Tolerance
        )
    }

    @Test
    fun openingUsesANonLinearCubicAndKeepsMovingThroughTheRebound() {
        val atTwentyPercent = homeAnchoredOpenMotionProgress(0.20f)
        val atFortyPercent = homeAnchoredOpenMotionProgress(0.40f)
        val atReboundEnd = homeAnchoredOpenMotionProgress(HomeAnchoredOpenSettleStartFraction)
        val atNinetyPercent = homeAnchoredOpenMotionProgress(0.90f)

        // A linear trajectory would make f(0.4) exactly twice f(0.2).
        assertTrue(kotlin.math.abs(atFortyPercent - atTwentyPercent * 2f) > 0.04f)
        assertTrue(atTwentyPercent > 0.20f)
        // The shell still has meaningful distance left after rebound; it has not entered a long
        // near-static tail before the final settle.
        assertTrue(atReboundEnd < 0.90f)
        assertTrue(atNinetyPercent < 0.96f)
        assertTrue(atNinetyPercent > atReboundEnd)
        val terminalVelocity = (
            homeAnchoredOpenMotionProgress(1f) - homeAnchoredOpenMotionProgress(0.98f)
            ) / 0.02f
        assertTrue(terminalVelocity > 0.30f)
        assertEquals(1f, homeAnchoredOpenMotionProgress(1f), Tolerance)
    }

    @Test
    fun closingRetainsVelocityIntoTheSourceHandoff() {
        val terminalVelocity = (
            homeAnchoredCloseMotionProgress(0.02f) - homeAnchoredCloseMotionProgress(0f)
            ) / 0.02f
        assertTrue(terminalVelocity > 0.15f)
    }

    @Test
    fun bothOverlayCloseDurationsAreShorterThanOpening() {
        assertTrue(HomeMenuMotion.Liquid.closeMillis < HomeMenuMotion.Liquid.openMillis)
        assertTrue(AnchoredPanelMotion.CloseDurationMillis < HomeAnchoredMorphOpenDurationMillis)
    }

    @Test
    fun openingFinishesAtTargetPanel() {
        assertRectEquals(target, geometry(progress = 1f).rect)
    }

    @Test
    fun closingReturnsToSameAnchor() {
        assertRectEquals(target, geometry(progress = 1f, closing = true).rect)
        assertRectEquals(source, geometry(progress = 0f, closing = true).rect)
    }

    @Test
    fun closingUsesResponsiveTrajectoryWithoutMovingPhaseHandoffs() {
        val openingAtSameProgress = geometry(progress = 0.90f, closing = false)
        val closingAfterFirstTenth = geometry(progress = 0.90f, closing = true)

        val openingDistanceFromTarget =
            kotlin.math.abs(openingAtSameProgress.rect.center.x - target.center.x)
        val closingDistanceFromTarget =
            kotlin.math.abs(closingAfterFirstTenth.rect.center.x - target.center.x)
        assertTrue(closingDistanceFromTarget > openingDistanceFromTarget * 3f)
        assertEquals(
            openingAtSameProgress.expansionProgress,
            closingAfterFirstTenth.expansionProgress,
            Tolerance
        )
        assertEquals(
            openingAtSameProgress.surfaceAlpha,
            closingAfterFirstTenth.surfaceAlpha,
            Tolerance
        )
        assertEquals(
            openingAtSameProgress.contentAlpha,
            closingAfterFirstTenth.contentAlpha,
            Tolerance
        )
    }

    @Test
    fun legacyMotionStyleRestoresPreviousClosingPhaseClock() {
        val legacy = legacyGeometry(progress = 0.5f, closing = true)
        val directional = geometry(progress = 0.5f, closing = true)

        // The previous version eased the closing phase clock with the reverse close cubic, so
        // halfway through a close the legacy shell is still much closer to the target than the
        // linear phase clock used by the current directional style.
        assertTrue(legacy.pathProgress < directional.pathProgress * 0.5f)
    }

    @Test
    fun legacyClosingUsesPreviousHandoffWindow() {
        val legacy = legacyGeometry(progress = 0.4f, closing = true)
        val directional = geometry(progress = 0.4f, closing = true)

        // The previous close kept the source clone almost until the very end (0.015..0.12),
        // while the directional close fades it out through the shared opening window.
        assertTrue(legacy.surfaceAlpha < directional.surfaceAlpha * 0.5f)
    }

    @Test
    fun addTargetUsesSpecifiedSizeAndClampsToRoot() {
        val root = IntSize(1080, 1920)
        val result = homeAddMenuTargetRect(
            source = Rect(1010f, 80f, 1052f, 122f),
            rootSize = root,
            density = 2f,
            actionCount = 6
        )

        assertEquals(388f, result.width, Tolerance)
        assertEquals(634f, result.height, Tolerance)
        assertInBounds(result, root, margin = 24f)
    }

    @Test
    fun addTargetAlignsExactlyWithSourceRightEdgeWhenThereIsRoom() {
        val source = Rect(480f, 80f, 522f, 122f)
        val result = homeAddMenuTargetRect(
            source = source,
            rootSize = IntSize(1080, 1920),
            density = 2f,
            actionCount = 6
        )

        assertEquals(source.right, result.right, Tolerance)
        assertEquals(source.bottom + 8f, result.top, Tolerance)
        assertEquals(388f, result.width, Tolerance)
    }

    @Test
    fun addMenuDividerAndRowGapsRemainInsideContinuousActionHitRegions() {
        assertEquals(-1, homeAddMenuHitIndex(52f, 52f, 61f, 40f, 5))
        assertEquals(0, homeAddMenuHitIndex(53f, 52f, 61f, 40f, 5))
        assertEquals(0, homeAddMenuHitIndex(60.9f, 52f, 61f, 40f, 5))
        assertEquals(0, homeAddMenuHitIndex(100.9f, 52f, 61f, 40f, 5))
        assertEquals(1, homeAddMenuHitIndex(101f, 52f, 61f, 40f, 5))
    }

    @Test
    fun personalizeTargetAndOversizedTargetsStayInBounds() {
        val root = IntSize(1080, 2400)
        val personalize = homePersonalizeTargetRect(root, density = 3f)
        val clamped = clampHomeMorphTarget(
            target = Rect(-100f, -200f, 1400f, 2800f),
            rootSize = root,
            marginPx = 36f
        )

        assertEquals(934.8f, personalize.width, Tolerance)
        assertInBounds(personalize, root, margin = 36f)
        assertEquals(1008f, clamped.width, Tolerance)
        assertEquals(2328f, clamped.height, Tolerance)
        assertInBounds(clamped, root, margin = 36f)
    }

    @Test
    fun tabletPersonalizePanelIsTallNarrowAndInsideAdaptiveContent() {
        val metrics = calculateHomeAdaptiveMetrics(
            widthDp = 1280,
            heightDp = 800,
            safeTop = 24.dp,
            safeBottom = 24.dp,
            fontScale = 1f
        )
        val root = IntSize(2560, 1600)
        val content = metrics.contentRectPx(root, density = 2f)
        val personalize = homePersonalizeTargetRect(
            rootSize = root,
            density = 2f,
            adaptiveMetrics = metrics
        )

        assertTrue(personalize.height > personalize.width)
        assertTrue(personalize.width <= 896f)
        assertEquals(content.right, personalize.right, Tolerance)
        assertTrue(personalize.top >= content.top)
        assertTrue(personalize.bottom <= content.bottom)
    }

    private fun geometry(
        progress: Float,
        closing: Boolean = false
    ): HomeAnchoredMorphGeometry = homeAnchoredMorphGeometry(
        source = source,
        target = target,
        rawProgress = progress,
        closing = closing,
        pinchDiameterPx = 10f,
        minimumDropPx = 36f,
        maximumDropPx = 72f,
        maximumArcPx = 48f,
        targetCornerRadiusPx = 26f
    )

    private fun destinationTrajectoryGeometry(
        progress: Float,
        closing: Boolean
    ): HomeAnchoredMorphGeometry = homeMenuDestinationTrajectoryGeometry(
        sourceBoundsInRoot = menuRect,
        collapseBoundsInRoot = button,
        target = destination,
        rawProgress = progress,
        closing = closing,
        menuCornerRadiusPx = HomeAddMenuTargetCornerDp,
        buttonCornerRadiusPx = 21f,
        pinchDiameterPx = 18f,
        minimumDropPx = 12f,
        maximumDropPx = 72f,
        maximumArcPx = 88f,
        targetCornerRadiusPx = 32f
    )

    private fun legacyGeometry(
        progress: Float,
        closing: Boolean
    ): HomeAnchoredMorphGeometry = homeAnchoredMorphGeometry(
        source = source,
        target = target,
        rawProgress = progress,
        closing = closing,
        pinchDiameterPx = 10f,
        minimumDropPx = 36f,
        maximumDropPx = 72f,
        maximumArcPx = 48f,
        targetCornerRadiusPx = 26f,
        motionStyle = HomeMorphEasingStyle.Legacy
    )

    private fun assertRectEquals(expected: Rect, actual: Rect) {
        assertEquals(expected.left, actual.left, Tolerance)
        assertEquals(expected.top, actual.top, Tolerance)
        assertEquals(expected.right, actual.right, Tolerance)
        assertEquals(expected.bottom, actual.bottom, Tolerance)
    }

    private fun assertInBounds(rect: Rect, root: IntSize, margin: Float) {
        assertTrue(rect.left >= margin - Tolerance)
        assertTrue(rect.top >= margin - Tolerance)
        assertTrue(rect.right <= root.width - margin + Tolerance)
        assertTrue(rect.bottom <= root.height - margin + Tolerance)
    }

    private companion object {
        const val Tolerance = 0.01f
    }
}
