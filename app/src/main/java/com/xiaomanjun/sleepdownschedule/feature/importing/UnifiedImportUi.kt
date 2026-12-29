package com.xiaomanjun.sleepdownschedule.feature.importing

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.itos.coui.scroll.couiVerticalScroll
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.shape.CouiShape
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.core.performance.AppMaterialPreferences
import com.xiaomanjun.sleepdownschedule.ui.controls.CouiFormTabs
import com.xiaomanjun.sleepdownschedule.ui.scaffold.settingsPageBackground
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassLayerBackdrop
import com.xiaomanjun.sleepdownschedule.glass.ui.ProgressiveBackdropBlur
import com.xiaomanjun.sleepdownschedule.glass.ui.ProgressiveBlurDirection

@Composable
internal fun UnifiedImportTabs(
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    dark: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = null,
) {
    val tabLabels = listOf(
        stringResource(R.string.import_tab_regular),
        stringResource(R.string.import_tab_edu)
    )
    CouiFormTabs(tabLabels, selectedIndex, onSelected, dark, enabled, modifier, backdrop)
}

@Composable
internal fun InlineRegularImportForm(
    config: ScheduleConfigEntity,
    text: String,
    onTextChange: (String) -> Unit,
    enabled: Boolean,
    resolving: Boolean,
    hasPreview: Boolean,
    message: String?,
    hasError: Boolean,
    onParse: () -> Unit,
    onUpload: () -> Unit,
    header: @Composable () -> Unit,
    preview: @Composable (header: @Composable () -> Unit) -> Unit
) {
    val dark = appUsesDarkTheme(config)
    val foreground = if (dark) Color.White else Color(0xFF161616)
    val codeContentDesc = stringResource(R.string.import_code_content_desc)
    val inputContent by rememberUpdatedState<@Composable () -> Unit> {
        Column(
            Modifier.fillMaxWidth().clip(CouiShape(24.dp))
                .background(if (dark) Color(0xFF1C1C1E) else Color.White)
                .padding(start = 16.dp, top = 15.dp, end = 12.dp, bottom = 8.dp)
        ) {
            BasicTextField(
                value = text, onValueChange = onTextChange, enabled = enabled, minLines = 4, maxLines = 6,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = foreground),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth().padding(end = 4.dp)
                    .semantics { contentDescription = codeContentDesc },
                decorationBox = { input ->
                    Box {
                        if (text.isEmpty()) {
                            Text(stringResource(R.string.import_code_placeholder), color = foreground.copy(alpha = 0.48f),
                                style = MaterialTheme.typography.bodyLarge)
                        }
                        input()
                    }
                }
            )
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End
            ) {
                if (text.isNotBlank() && !hasPreview) {
                    TextButton(onClick = onParse, enabled = enabled) { Text(stringResource(R.string.import_preview_action)) }
                    Spacer(Modifier.width(4.dp))
                }
                IconButton(onClick = onUpload, enabled = enabled, modifier = Modifier.size(48.dp)) {
                    Box(
                        Modifier.size(36.dp).background(
                            if (dark) Color(0xFF303032) else Color(0xFFF0F1F3), CouiCapsuleShape
                        ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.AttachFile, stringResource(R.string.import_upload_file_desc), Modifier.size(21.dp),
                            tint = foreground.copy(alpha = if (enabled) 0.88f else 0.4f))
                    }
                }
            }
        }
    }
    val input = remember { movableContentOf { inputContent() } }
    val form: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth()) {
            header()
            input()
        }
    }
    val scroll = rememberScrollState()
    val navigationInset = regularImportNavigationInset()
    val showBottomBlur = navigationInset > 0.dp && (hasPreview || scroll.canScrollForward || scroll.canScrollBackward)
    val pageColor = settingsPageBackground(config)
    val contentBackdrop = if (showBottomBlur && Build.VERSION.SDK_INT >= 33 &&
        com.itos.coui.theme.LocalCouiMaterialEnabled.current &&
        !AppMaterialPreferences.effectiveSuperPerformance)
        rememberGlassLayerBackdrop(GlassBackdropDomain.Content, "regular-import-bottom") else null
    Box(Modifier.fillMaxSize().imePadding()) {
        val producer = if (contentBackdrop != null) Modifier.glassBackdropProducer(contentBackdrop) else Modifier
        Box(Modifier.matchParentSize().then(producer).background(pageColor)) {
            if (hasPreview) preview(form)
            else Column(Modifier.fillMaxSize().couiVerticalScroll(scroll)
                .padding(start = 16.dp, end = 16.dp, bottom = navigationInset)) {
                form()
                Text(
                    message ?: if (resolving) stringResource(R.string.import_reading_content) else stringResource(R.string.import_regular_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (hasError) MaterialTheme.colorScheme.error else foreground.copy(alpha = 0.58f),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp)
                )
            }
        }
        if (showBottomBlur) {
            ProgressiveBackdropBlur(
                backdrop = contentBackdrop, modifier = Modifier.align(Alignment.BottomCenter),
                tintColor = pageColor, height = navigationInset + 36.dp, blurRadius = 12.dp,
                direction = ProgressiveBlurDirection.BottomToTop,
                fallbackTintStops = listOf(0f to pageColor, .45f to pageColor.copy(alpha = .65f), 1f to Color.Transparent),
            )
        }
    }
}

@Composable
internal fun regularImportNavigationInset() = with(LocalDensity.current) {
    (WindowInsets.navigationBars.getBottom(this) - WindowInsets.ime.getBottom(this)).coerceAtLeast(0).toDp()
}
