package com.xiaomanjun.sleepdownschedule.feature.widget

import com.xiaomanjun.sleepdownschedule.model.widget.WidgetAppearanceVariant

/** Widget types that are currently exposed by Android and by the appearance settings pager. */
internal val ActiveWidgetAppearanceVariants = WidgetAppearanceVariant.entries
    .filterNot { it == WidgetAppearanceVariant.WEEK_SCHEDULE }
