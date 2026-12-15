package com.xiaomanjun.sleepdownschedule.app.ui.home.menu

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.xiaomanjun.sleepdownschedule.app.ui.Screen
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.HomeAnchoredMorphState
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.HomeAnchoredOverlayKind
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.HomeAnchoredOverlayPhase
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.HomeAnchoredOverlayRequest
import com.xiaomanjun.sleepdownschedule.feature.home.overlay.rememberHomeAnchoredMorphState
import com.xiaomanjun.sleepdownschedule.feature.home.personalization.PersonalizationSession
import kotlinx.coroutines.flow.first

/** Follow-through state for the three-dot button after a morph surface hands off on close. */
internal data class SourceButtonFollowThrough(
    val startCenter: Offset,
    val startScale: Float
)

@Composable
internal fun rememberHomeMenuState(): HomeMenuState {
    val motion = rememberHomeAnchoredMorphState()
    return remember(motion) { HomeMenuState(motion) }
}

internal class HomeMenuState(val motion: HomeAnchoredMorphState) {
    var sourceHidden by mutableStateOf(false)
    var menuBoundsInRoot by mutableStateOf<Rect?>(null)
    var request by mutableStateOf<HomeAnchoredOverlayRequest?>(null)
    var launched by mutableStateOf(false)
    var destinationOwnsButtonReturn by mutableStateOf(false)
    var addButtonBounds by mutableStateOf<Rect?>(null)
    var personalizeButtonBounds by mutableStateOf<Rect?>(null)
    var followThrough by mutableStateOf<SourceButtonFollowThrough?>(null)
    var pending by mutableStateOf<HomeAnchoredOverlayKind?>(null)
    private var pendingScale by mutableFloatStateOf(1f)

    fun open(kind: HomeAnchoredOverlayKind, sourcePressedScale: Float = 1f) {
        if (request != null ||
            (motion.phase != HomeAnchoredOverlayPhase.Idle &&
                !(motion.phase == HomeAnchoredOverlayPhase.Closing &&
                    motion.renderedKind == kind))
        ) return
        val bounds = when (kind) {
            HomeAnchoredOverlayKind.Add -> addButtonBounds
            HomeAnchoredOverlayKind.Personalize -> personalizeButtonBounds
        }
        if (bounds == null || bounds.width <= 2f || bounds.height <= 2f) {
            pending = kind
            pendingScale = sourcePressedScale
            return
        }
        pending = null
        if (kind == HomeAnchoredOverlayKind.Add) {
            menuBoundsInRoot = null
        }
        request = HomeAnchoredOverlayRequest(kind, bounds, sourcePressedScale)
    }

    fun toggle(kind: HomeAnchoredOverlayKind, sourcePressedScale: Float = 1f) {
        if (request?.kind == kind) {
            request = null
        } else {
            open(kind, sourcePressedScale)
        }
    }

    fun releaseSource() {
        launched = false
        destinationOwnsButtonReturn = false
        sourceHidden = false
    }

    fun follow(rect: Rect) {
        if (followThrough != null) return
        val rest = addButtonBounds ?: return
        followThrough = SourceButtonFollowThrough(
            startCenter = rect.center,
            startScale = (rect.width / rest.width.coerceAtLeast(1f)).coerceIn(0.30f, 1.05f)
        )
    }

    @Composable
    fun ObserveAnchors(screen: Screen, personalizationSession: PersonalizationSession) {
        LaunchedEffect(
            pending,
            motion.phase,
            screen
        ) {
            val kind = pending ?: return@LaunchedEffect
            if (screen !is Screen.Home || motion.phase != HomeAnchoredOverlayPhase.Idle) {
                return@LaunchedEffect
            }
            // Top-bar anchors move on every Settings/Home frame. Observe them only for a pending
            // open; reading them as effect keys recomposed this entire root during the page slide.
            snapshotFlow {
                if (kind == HomeAnchoredOverlayKind.Add) addButtonBounds else personalizeButtonBounds
            }.first { it != null && it.width > 2f && it.height > 2f }
            open(kind, pendingScale)
        }
        LaunchedEffect(screen) {
            if (screen !is Screen.Home) {
                pending = null
                request = null
                personalizationSession.close()
            }
        }
        LaunchedEffect(request) {
            if (request?.kind != HomeAnchoredOverlayKind.Personalize) {
                personalizationSession.close()
            }
        }
    }
}
