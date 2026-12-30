package com.xiaomanjun.sleepdownschedule.feature.course.editor

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import com.xiaomanjun.sleepdownschedule.core.ui.text.readableAccentColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sleepdown.backdrop.Backdrop
import com.kyant.shapes.RoundedRectangle
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.ui.GlassSurface
import com.xiaomanjun.sleepdownschedule.glass.ui.GlassTokens
import com.xiaomanjun.sleepdownschedule.ui.controls.LiquidControlToggle

/** One 24-unit stroke grid for the entire form. Labels provide the spoken names. */
internal enum class CourseField(@get:StringRes val label: Int, path: String) {
    Name(R.string.course_name,
        "M12 6 Q8 3 2.5 4.5 V19 Q8 17.5 12 20.5 Q16 17.5 21.5 19 V4.5 Q16 3 12 6 V20.5 M6 9 L9 9.6 M6 12.5 L9 13.1"),
    Teacher(R.string.course_teacher,
        "M2 7 L12 2.8 L22 7 L12 11.2 Z M21 8 V13 M7.5 10 Q7.5 16 12 16 Q16.5 16 16.5 10 M4 21 Q5 18 8.5 17.5 M20 21 Q19 18 15.5 17.5"),
    Location(R.string.course_location,
        "M12 21.5 C10 20 4 14.5 4 10 A8 8 0 1 1 20 10 C20 14.5 14 20 12 21.5 Z M15 10 A3 3 0 1 1 9 10 A3 3 0 1 1 15 10"),
    Credit(R.string.course_credit,
        "M19 9.5 A7 7 0 1 1 5 9.5 A7 7 0 1 1 19 9.5 M8 15 L6.8 21.5 L12 19 L17.2 21.5 L16 15 M9.3 9.4 L11.2 11.3 L14.9 7.6"),
    Weekday(R.string.course_weekday,
        "M6 5 H18 Q21 5 21 8 V18 Q21 21 18 21 H6 Q3 21 3 18 V8 Q3 5 6 5 Z M8 2.5 V7 M16 2.5 V7 M3 10 H21 M8.5 15.5 L11 18 L15.8 13"),
    Period(R.string.course_periods,
        "M21 12 A9 9 0 1 1 3 12 A9 9 0 1 1 21 12 M12 6.8 V12 L15.8 14.4"),
    Weeks(R.string.course_weeks,
        "M5 4 H19 Q21 4 21 6 V18 Q21 20 19 20 H5 Q3 20 3 18 V6 Q3 4 5 4 Z M3 9 H21 M9 9 V20 M15 9 V20 M3 14.5 H21"),
    Parity(R.string.course_parity,
        "M3 11 V10 Q3 6 7 6 H20 M16.5 2.5 L20 6 L16.5 9.5 M21 13 V14 Q21 18 17 18 H4 M7.5 14.5 L4 18 L7.5 21.5"),
    ColorPicker(R.string.course_color,
        "M12 2.5 A9.5 9.5 0 0 0 12 21.5 Q15 21.5 14 18.5 Q12.5 15 16.5 15 H18 Q21.5 15 21.5 11 Q21 3 12 2.5 Z M7 12 h.5 M9 8 h.5 M14 7 h.5 M17 10 h.5"),
    Note(R.string.course_note,
        "M14 21 H6 Q3.5 21 3.5 18 V6 Q3.5 3 6 3 H18 Q20.5 3 20.5 6 V14.5 L14 21 V17 Q14 14.5 16.5 14.5 H20.5 M8 8 H16 M8 12 H13"),
    Reminder(R.string.course_todo_reminder,
        "M18 16 V11 A6 6 0 1 0 6 11 V16 L4 18.5 H20 L18 16 Z M10 20.5 Q12 22 14 20.5"),
    ReminderLead(R.string.course_todo_reminder_lead,
        "M20.5 13 A8.5 8.5 0 1 1 3.5 13 A8.5 8.5 0 1 1 20.5 13 M12 8.5 V13 L15 15 M5 4.5 L2.5 7 M19 4.5 L21.5 7");

    val icon by lazy {
        ImageVector.Builder(name, 20.dp, 20.dp, 24f, 24f)
            .addPath(pathData = PathParser().parsePathString(path).toNodes(),
                stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
            .build()
    }
}

private val sectionMaterial = GlassTokens.simpleBlur(8.dp).copy(highlightAlpha = 0f, shadowAlpha = 0f)

/** Course accent resolved by the editor page; cards outside an editor keep the theme accent. */
internal val LocalCourseEditorAccent = compositionLocalOf { Color.Unspecified }

/** Keep the course hue while giving pastel card colors enough contrast for a 20dp icon. */
private fun courseIconTint(seed: Color, dark: Boolean): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(seed.toArgb(), hsv)
    val neutral = hsv[1] < 0.08f
    val accent = Color.hsv(
        hsv[0],
        if (neutral) hsv[1] else hsv[1].coerceIn(0.45f, 0.92f),
        when {
            neutral -> if (dark) 0.78f else 0.42f
            dark -> 0.98f
            else -> 0.66f
        }
    )
    return readableAccentColor(
        accent,
        background = if (dark) Color(0xFF1B1B1E) else Color.White,
        minimumContrast = 3f
    )
}

@Composable
internal fun CourseEditorSection(
    @StringRes title: Int,
    config: ScheduleConfigEntity,
    shell: Backdrop?,
    modifier: Modifier = Modifier,
    message: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val ink = LocalContentColor.current
    val dark = ink.luminance() > 0.5f
    val shape = RoundedRectangle(22.dp)
    val tint = if (dark) Color(0xFF191B24).copy(alpha = 0.22f) else Color.White.copy(alpha = 0.30f)
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(title), modifier = Modifier.padding(start = 6.dp).semantics { heading() },
            style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
            color = ink.copy(alpha = 0.84f))
        if (message != null) {
            Text(message, modifier = Modifier.padding(horizontal = 6.dp), style = MaterialTheme.typography.bodySmall)
        }
        Box(Modifier.fillMaxWidth().clip(shape)) {
            // Sample only the shell once per section. The body is a separate source for the header.
            GlassSurface(
                modifier = Modifier.matchParentSize(),
                config = config, backdrop = shell, shape = shape,
                domain = GlassBackdropDomain.Content, debugLabel = "CourseEditorSection",
                tokens = sectionMaterial,
                surfaceColorOverride = tint.copy(alpha = 0f),
                nativeMaterial = true, nativeDark = dark, nativeBlurRadius = sectionMaterial.blur,
                nativeTintAlphaScale = 0.40f, backdropSampleScale = 0.5f,
            ) {}
            Column(Modifier.fillMaxWidth().background(tint), content = content)
        }
    }
}

@Composable
internal fun CourseCardRow(
    first: @Composable () -> Unit,
    second: (@Composable () -> Unit)? = null,
    dividerAbove: Boolean = false,
) {
    val divider = LocalContentColor.current.copy(alpha = 0.10f)
    if (dividerAbove) {
        HorizontalDivider(Modifier.padding(horizontal = 16.dp), thickness = Dp.Hairline, color = divider)
    }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).fillMaxHeight(), propagateMinConstraints = true) { first() }
        if (second != null) {
            VerticalDivider(Modifier.height(32.dp), thickness = Dp.Hairline, color = divider)
            Box(Modifier.weight(1f).fillMaxHeight(), propagateMinConstraints = true) { second() }
        }
    }
}

@Composable
internal fun CourseTextCard(
    field: CourseField,
    value: String,
    onOpenPicker: (CourseEditorPickerRequest) -> Unit,
    enabled: Boolean = true,
    @StringRes labelOverride: Int? = null,
    @StringRes emptyErrorOverride: Int? = null,
    onConfirm: (String) -> Unit,
) {
    val labelRes = labelOverride ?: field.label
    val title = stringResource(R.string.ui_edit_block, stringResource(labelRes))
    CourseEditorCard(field, value, enabled = enabled, labelOverride = labelOverride) {
        onOpenPicker(
            CourseEditorPickerRequest.Input(
                title = title,
                field = field,
                initialValue = value,
                placeholderRes = labelRes,
                emptyErrorRes = emptyErrorOverride ?: R.string.course_name_empty,
                onConfirm = onConfirm,
            )
        )
    }
}

@Composable
internal fun CourseEditorCard(
    field: CourseField,
    value: String,
    swatch: Color? = null,
    enabled: Boolean = true,
    dimmed: Boolean = false,
    @StringRes labelOverride: Int? = null,
    onClick: () -> Unit,
) {
    val ink = LocalContentColor.current
    val dark = ink.luminance() > 0.5f
    val courseAccent = LocalCourseEditorAccent.current
    val iconTint = if (courseAccent.isSpecified) courseIconTint(courseAccent, dark)
        else lerp(MaterialTheme.colorScheme.primary, ink, if (dark) 0.52f else 0.12f)
    val label = stringResource(labelOverride ?: if (field == CourseField.Credit) R.string.auto_refresh_credit else field.label)
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp)
            .graphicsLayer { alpha = if (dimmed) 0.45f else 1f }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(field.icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = ink.copy(alpha = 0.64f))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (swatch != null) {
                    Spacer(Modifier.size(15.dp).background(swatch, CircleShape)
                        .border(1.dp, ink.copy(alpha = 0.22f), CircleShape))
                }
                Text(value.ifBlank { stringResource(R.string.course_management_unfilled) },
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 22.sp),
                    color = ink.copy(alpha = if (value.isBlank()) 0.48f else 0.91f),
                    fontWeight = if (value.isBlank()) FontWeight.Normal else FontWeight.Medium,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun CourseEditorSwitchCard(
    field: CourseField,
    checked: Boolean,
    subtitle: String,
    backdrop: Backdrop?,
    enabled: Boolean = true,
    @StringRes labelOverride: Int? = null,
    onCheckedChange: (Boolean) -> Unit,
) {
    val ink = LocalContentColor.current
    val dark = ink.luminance() > 0.5f
    val courseAccent = LocalCourseEditorAccent.current
    val iconTint = if (courseAccent.isSpecified) courseIconTint(courseAccent, dark)
        else lerp(MaterialTheme.colorScheme.primary, ink, if (dark) 0.52f else 0.12f)
    val label = stringResource(labelOverride ?: field.label)
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(field.icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 22.sp),
                color = ink.copy(alpha = 0.91f),
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = ink.copy(alpha = 0.64f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        LiquidControlToggle(
            checked = checked,
            onCheckedChange = onCheckedChange,
            backdrop = backdrop,
            enabled = enabled,
            compact = true,
        )
    }
}
