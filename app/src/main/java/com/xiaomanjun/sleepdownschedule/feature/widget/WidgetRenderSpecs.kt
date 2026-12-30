package com.xiaomanjun.sleepdownschedule.feature.widget

import com.xiaomanjun.sleepdownschedule.model.widget.WidgetAppearanceVariant

data class WidgetRenderSize(val widthDp: Int, val heightDp: Int)

internal fun normalizedWidgetRenderSize(widthDp: Int, heightDp: Int): WidgetRenderSize =
    WidgetRenderSize(
        widthDp = widthDp.coerceAtLeast(80),
        heightDp = heightDp.coerceAtLeast(80)
    )

internal fun canonicalWidgetPreviewSize(type: WidgetAppearanceVariant): WidgetRenderSize = when (type) {
    WidgetAppearanceVariant.COURSES_SQUARE -> WidgetRenderSize(168, 168)
    WidgetAppearanceVariant.WEEK_SCHEDULE -> WidgetRenderSize(336, 252)
    else -> WidgetRenderSize(336, 168)
}

internal data class WidgetRefreshFailure(
    val variant: WidgetAppearanceVariant?,
    val appWidgetId: Int?,
    val reason: String,
)

internal data class WidgetRefreshReport(
    val updatedCount: Int = 0,
    val failures: List<WidgetRefreshFailure> = emptyList(),
) {
    val hasFailures: Boolean get() = failures.isNotEmpty()
}
