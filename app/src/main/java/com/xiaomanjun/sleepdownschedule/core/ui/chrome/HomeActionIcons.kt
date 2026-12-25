package com.xiaomanjun.sleepdownschedule.core.ui.chrome

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.vectorResource
import com.itos.coui.icons.CouiIcons
import com.xiaomanjun.sleepdownschedule.R

/** A null selection uses the standalone action glyph. */
@Composable
internal fun homeActionIcon(iconRes: Int?, selected: Boolean? = null): ImageVector? = when (iconRes) {
    R.drawable.ic_day_view -> ImageVector.vectorResource(
        if (selected == true) R.drawable.ic_day_view_selected else R.drawable.ic_day_view
    )
    R.drawable.ic_week_view -> ImageVector.vectorResource(
        if (selected == true) R.drawable.ic_week_view_selected else R.drawable.ic_week_view
    )
    R.drawable.ic_material_event -> ImageVector.vectorResource(R.drawable.ic_coloros_dock_week)
    R.drawable.ic_courses -> CouiIcons.Filled.BookOpen
    R.drawable.ic_schedule_layers, R.drawable.ic_ai_import, R.drawable.ic_school_import,
    R.drawable.ic_share_schedule ->
        ImageVector.vectorResource(requireNotNull(iconRes))
    R.drawable.ic_settings -> if (selected == false) CouiIcons.Outlined.Setting else CouiIcons.Filled.Setting
    R.drawable.ic_add_course -> Icons.Rounded.Add
    R.drawable.ic_edit -> ImageVector.vectorResource(R.drawable.ic_coloros_home_edit)
    R.drawable.ic_more_horizontal -> ImageVector.vectorResource(R.drawable.ic_coloros_home_more)
    else -> null
}

@Composable
internal fun homeActionIconPainter(iconRes: Int, selected: Boolean? = null): Painter =
    homeActionIcon(iconRes, selected)?.let { rememberVectorPainter(it) } ?: painterResource(iconRes)
