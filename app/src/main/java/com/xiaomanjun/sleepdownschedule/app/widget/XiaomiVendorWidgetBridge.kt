package com.xiaomanjun.sleepdownschedule.app.widget

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.identity.AppComponentNames
import com.xiaomanjun.sleepdownschedule.feature.widget.VendorWidgetBridge
import com.xiaomanjun.sleepdownschedule.feature.widget.VendorWidgetLabels
import com.xiaomanjun.sleepdownschedule.feature.widget.VendorWidgetPinResult
import com.xiaomanjun.sleepdownschedule.model.widget.WidgetAppearanceVariant
import com.xiaomanjun.sleepdownschedule.platform.xiaomi.XiaomiSystemInfo
import com.xiaomanjun.sleepdownschedule.platform.xiaomi.XiaomiWidgetBridge

/** App-layer bridge connecting generic widget UI/refresh code to `platform.xiaomi`. */
internal object XiaomiVendorWidgetBridge : VendorWidgetBridge {
    override val isAvailable: Boolean
        get() = XiaomiSystemInfo.isCurrentXiaomiDevice()

    override val softGlassEnabled: Boolean
        get() = XiaomiSystemInfo.isCurrentXiaomiHyperOs4OrLater()

    override val supportedVariants: List<WidgetAppearanceVariant> = listOf(
        WidgetAppearanceVariant.COURSES_LARGE,
        WidgetAppearanceVariant.COURSES_SQUARE,
        WidgetAppearanceVariant.TODAY_TOMORROW,
        WidgetAppearanceVariant.TODAY_ASSISTANT
    )

    override val labels: VendorWidgetLabels = VendorWidgetLabels(
        sectionTitleRes = R.string.widget_xiaomi_section,
        infoTitleRes = R.string.widget_xiaomi_info_title,
        infoBodyRes = R.string.widget_xiaomi_info_body,
        infoTitleGlassRes = R.string.widget_xiaomi_info_title_glass,
        infoBodyGlassRes = R.string.widget_xiaomi_info_body_glass,
        itemSummaryRes = R.string.widget_xiaomi_item_summary,
        itemSummaryGlassRes = R.string.widget_xiaomi_item_summary_glass,
        permissionRequiredRes = R.string.widget_xiaomi_permission_required,
        fallbackStandardRes = R.string.widget_xiaomi_fallback_standard,
        unavailableRes = R.string.widget_xiaomi_unavailable,
        variantLabelRes = { variant ->
            when (variant) {
                WidgetAppearanceVariant.COURSES_LARGE -> R.string.widget_xiaomi_courses_large
                WidgetAppearanceVariant.COURSES_SQUARE -> R.string.widget_variant_courses_square
                WidgetAppearanceVariant.TODAY_TOMORROW -> R.string.widget_xiaomi_today_tomorrow
                WidgetAppearanceVariant.TODAY_ASSISTANT -> R.string.widget_xiaomi_today_assistant
                WidgetAppearanceVariant.WEEK_SCHEDULE -> R.string.widget_week_schedule_name
            }
        }
    )

    override fun providerComponent(context: Context, type: WidgetAppearanceVariant): ComponentName? {
        val provider = when (type) {
            WidgetAppearanceVariant.COURSES_LARGE -> AppComponentNames.XiaomiTodayCoursesWidgetProvider
            WidgetAppearanceVariant.COURSES_SQUARE -> AppComponentNames.XiaomiTodayCoursesSquareWidgetProvider
            WidgetAppearanceVariant.TODAY_TOMORROW -> AppComponentNames.XiaomiTodayTomorrowWidgetProvider
            WidgetAppearanceVariant.TODAY_ASSISTANT -> AppComponentNames.XiaomiTodayAssistantWidgetProvider
            WidgetAppearanceVariant.WEEK_SCHEDULE -> null
        } ?: return null
        return AppComponentNames.componentName(context, provider)
    }

    override fun isVendorUpdateAction(action: String?): Boolean =
        action == XiaomiWidgetBridge.UpdateWidgetAction

    override fun resolveUpdateIds(installedIds: IntArray, requestedIds: IntArray?): IntArray =
        XiaomiWidgetBridge.resolveUpdateIds(installedIds, requestedIds)

    override fun requestPin(context: Context, type: WidgetAppearanceVariant): VendorWidgetPinResult {
        val provider = providerComponent(context, type) ?: return VendorWidgetPinResult.UNAVAILABLE
        return when (XiaomiWidgetBridge.requestPin(context, provider, type.key)) {
            XiaomiWidgetBridge.PinResult.REQUESTED -> VendorWidgetPinResult.REQUESTED
            XiaomiWidgetBridge.PinResult.SHORTCUT_PERMISSION_REQUIRED ->
                VendorWidgetPinResult.PERMISSION_REQUIRED
            XiaomiWidgetBridge.PinResult.UNAVAILABLE -> VendorWidgetPinResult.UNAVAILABLE
        }
    }

    override fun confirmPin(context: Context, type: WidgetAppearanceVariant, updatedIds: IntArray) {
        val provider = providerComponent(context, type) ?: return
        XiaomiWidgetBridge.confirmPin(
            context = context,
            provider = provider,
            pendingKey = type.key,
            updatedIds = updatedIds,
            successMessageRes = R.string.widget_pin_added
        )
    }

    override fun permissionIntents(context: Context): List<Intent> =
        XiaomiWidgetBridge.buildPermissionIntents(context.packageName)
}
