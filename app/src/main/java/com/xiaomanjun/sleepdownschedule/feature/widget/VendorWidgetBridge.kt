package com.xiaomanjun.sleepdownschedule.feature.widget

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.xiaomanjun.sleepdownschedule.model.widget.WidgetAppearanceVariant

enum class VendorWidgetPinResult {
    REQUESTED,
    PERMISSION_REQUIRED,
    UNAVAILABLE
}

data class VendorWidgetLabels(
    val sectionTitleRes: Int,
    val infoTitleRes: Int,
    val infoBodyRes: Int,
    val infoTitleGlassRes: Int,
    val infoBodyGlassRes: Int,
    val itemSummaryRes: Int,
    val itemSummaryGlassRes: Int,
    val permissionRequiredRes: Int,
    val fallbackStandardRes: Int,
    val unavailableRes: Int,
    val variantLabelRes: (WidgetAppearanceVariant) -> Int
)

/**
 * Vendor-agnostic contract implemented in `app/` to connect `feature.widget` with OEM launcher
 * integrations living under `platform/<vendor>/` without violating layer boundaries.
 */
interface VendorWidgetBridge {
    val isAvailable: Boolean
    val softGlassEnabled: Boolean
    val supportedVariants: List<WidgetAppearanceVariant>
    val labels: VendorWidgetLabels

    fun providerComponent(context: Context, type: WidgetAppearanceVariant): ComponentName?
    fun isVendorUpdateAction(action: String?): Boolean
    fun resolveUpdateIds(installedIds: IntArray, requestedIds: IntArray?): IntArray
    fun requestPin(context: Context, type: WidgetAppearanceVariant): VendorWidgetPinResult
    fun confirmPin(context: Context, type: WidgetAppearanceVariant, updatedIds: IntArray)
    fun permissionIntents(context: Context): List<Intent>
}

interface VendorWidgetOwner {
    val vendorWidgetBridge: VendorWidgetBridge?
}

internal fun Context.vendorWidgetBridgeOrNull(): VendorWidgetBridge? =
    (applicationContext as? VendorWidgetOwner)?.vendorWidgetBridge
