package com.xiaomanjun.sleepdownschedule.ui.controls

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.itos.coui.button.CouiButtonDefaults
import com.itos.coui.button.CouiCapsuleButton
import com.itos.coui.theme.CouiTheme
import com.itos.coui.theme.LocalCouiContentColor
import com.itos.coui.theme.LocalCouiMaterialEnabled
import com.itos.coui.topappbar.CouiTopAppBarButtonDefaults
import com.itos.coui.topappbar.TopAppBarButton

/** ColorOS action-menu text uses a 60dp minimum width and a 40dp capsule. */
@Composable
internal fun CouiSettingsToolbarTextButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    val dark = CouiTheme.isDark
    val textStyle = CouiButtonDefaults.textStyle()
    if (Build.VERSION.SDK_INT >= 34 && LocalCouiMaterialEnabled.current) {
        val style = CouiTopAppBarButtonDefaults.style(dark).copy(
            textStyle = textStyle,
            material = { CouiTopAppBarButtonDefaults.systemMaterial(dark, it) }
        )
        TopAppBarButton(onClick = onClick, enabled = enabled, text = true, style = style) {
            BasicText(label, style = textStyle.copy(color = LocalCouiContentColor.current), maxLines = 1)
        }
    } else {
        val colors = CouiButtonDefaults.secondaryColors(dark)
        Box(Modifier.height(48.dp), contentAlignment = Alignment.Center) {
            CouiCapsuleButton(
                modifier = Modifier.widthIn(min = 60.dp), onClick = onClick, dark = dark, enabled = enabled,
                colors = colors, height = 40.dp, contentPadding = PaddingValues(horizontal = 12.dp),
                preserveMaterialWhenDisabled = true
            ) {
                BasicText(label, style = textStyle.copy(color = if (enabled) colors.content else colors.disabledContent), maxLines = 1)
            }
        }
    }
}
