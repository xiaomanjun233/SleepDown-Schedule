package com.xiaomanjun.sleepdownschedule.transition.legacy

import android.app.Activity
import android.content.Intent
import androidx.compose.ui.geometry.Rect
import com.xiaomanjun.sleepdownschedule.core.identity.AppComponentNames
import com.xiaomanjun.sleepdownschedule.core.legal.OnboardingConsentStore
import com.xiaomanjun.sleepdownschedule.transition.ActivityTransitionCoordinator
import com.xiaomanjun.sleepdownschedule.transition.TransitionRouteId

const val ScheduleCustomizeIdExtra = "schedule_customize_id"
private const val AnchoredSourceLeftExtra = "anchored_source_left"
private const val AnchoredSourceTopExtra = "anchored_source_top"
private const val AnchoredSourceRightExtra = "anchored_source_right"
private const val AnchoredSourceBottomExtra = "anchored_source_bottom"
private const val AnchoredCollapseLeftExtra = "anchored_collapse_left"
private const val AnchoredCollapseTopExtra = "anchored_collapse_top"
private const val AnchoredCollapseRightExtra = "anchored_collapse_right"
private const val AnchoredCollapseBottomExtra = "anchored_collapse_bottom"

fun Intent.putAnchoredSourceBounds(bounds: Rect): Intent = apply {
    putExtra(AnchoredSourceLeftExtra, bounds.left)
    putExtra(AnchoredSourceTopExtra, bounds.top)
    putExtra(AnchoredSourceRightExtra, bounds.right)
    putExtra(AnchoredSourceBottomExtra, bounds.bottom)
}

fun Intent.putAnchoredCollapseBounds(bounds: Rect): Intent = apply {
    putExtra(AnchoredCollapseLeftExtra, bounds.left)
    putExtra(AnchoredCollapseTopExtra, bounds.top)
    putExtra(AnchoredCollapseRightExtra, bounds.right)
    putExtra(AnchoredCollapseBottomExtra, bounds.bottom)
}

fun Activity.returnToScheduleHome() {
    if (!OnboardingConsentStore.hasSeen(this)) {
        // Still inside onboarding: return cleanly to the Welcome/Ready celebration stage instead of bypassing it.
        finish()
        return
    }
    ActivityTransitionCoordinator.openImmediate(
        this,
        TransitionRouteId.ReturnToHome,
        AppComponentNames.intentFor(this, AppComponentNames.MainActivity).addFlags(
            Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        )
    )
    finish()
}

fun Intent.anchoredSourceBoundsOrNull(): Rect? {
    if (!hasExtra(AnchoredSourceLeftExtra)) return null
    return Rect(
        getFloatExtra(AnchoredSourceLeftExtra, 0f),
        getFloatExtra(AnchoredSourceTopExtra, 0f),
        getFloatExtra(AnchoredSourceRightExtra, 0f),
        getFloatExtra(AnchoredSourceBottomExtra, 0f)
    ).takeIf { it.width > 1f && it.height > 1f }
}

fun Intent.anchoredCollapseBoundsOrNull(): Rect? {
    if (!hasExtra(AnchoredCollapseLeftExtra)) return null
    return Rect(
        getFloatExtra(AnchoredCollapseLeftExtra, 0f),
        getFloatExtra(AnchoredCollapseTopExtra, 0f),
        getFloatExtra(AnchoredCollapseRightExtra, 0f),
        getFloatExtra(AnchoredCollapseBottomExtra, 0f)
    ).takeIf { it.width > 1f && it.height > 1f }
}
