package com.xiaomanjun.sleepdownschedule.core.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.itos.coui.picker.CouiPickerDefaults
import com.itos.coui.picker.WheelPicker
import com.xiaomanjun.sleepdownschedule.R

/** 保留数值、边界与提交语义；滚轮统一由 COUI-Kit WheelPicker 绘制。 */
@Composable
internal fun SettingsNumberPicker(
    value: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    range: IntRange,
    enabled: Boolean = true,
    wrapAround: Boolean = false,
    label: (Int) -> String = Int::toString,
) {
    Box(
        modifier.fillMaxWidth().padding(vertical = CouiPickerDefaults.padding),
        contentAlignment = Alignment.Center,
    ) {
        WheelPicker(
            modifier = Modifier.fillMaxWidth().height(CouiPickerDefaults.height),
            value = value.coerceIn(range),
            onValueChange = onValueChange,
            valueRange = range,
            label = stringResource(R.string.ui_select_value, label(value.coerceIn(range))),
            formatter = label,
            dark = MaterialTheme.colorScheme.background.luminance() < .5f,
            enabled = enabled,
            wrap = wrapAround,
            verticalFading = true,
        )
    }
}
