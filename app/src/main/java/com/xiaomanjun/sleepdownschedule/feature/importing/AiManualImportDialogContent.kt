package com.xiaomanjun.sleepdownschedule.feature.importing

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sleepdown.backdrop.Backdrop
import com.kyant.shapes.RoundedRectangle
import com.xiaomanjun.sleepdownschedule.AppState
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalControlDialogSurface
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalNativeMaterialForeground
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.SleepDownLazyColumn
import com.xiaomanjun.sleepdownschedule.core.ui.layout.currentWindowSizeDp
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiImportSettings
import com.xiaomanjun.sleepdownschedule.feature.importing.history.AiImportHistoryRowContent
import com.xiaomanjun.sleepdownschedule.glass.ui.appPanelForegroundColor
import com.xiaomanjun.sleepdownschedule.glass.ui.glassForegroundColor
import com.xiaomanjun.sleepdownschedule.glass.ui.glassUsesLightStyle
import com.xiaomanjun.sleepdownschedule.transition.LiveTransitionButton
import com.xiaomanjun.sleepdownschedule.ui.designsystem.DialogButtonRole
import com.xiaomanjun.sleepdownschedule.ui.designsystem.DialogCapsuleField
import com.xiaomanjun.sleepdownschedule.ui.designsystem.DialogLiquidButton
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActions
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidDialogBody
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidDialogFooter
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidDialogHeader
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LocalControlDialogHeading
import com.xiaomanjun.sleepdownschedule.ui.settings.LiquidOptionTabs

@Composable
internal fun AiManualImportDialogContent(
    state: AppState,
    backdrop: Backdrop?,
    onCancel: () -> Unit,
    selectedMode: Int,
    onModeSelected: (Int) -> Unit,
    aiSettings: AiImportSettings,
    onRefreshSettings: () -> Unit,
    jsonText: String,
    onJsonTextChange: (String) -> Unit,
    onCopyPrompt: () -> Unit,
    onCleanText: () -> Unit,
    selectedFileName: String?,
    routeMessage: String?,
    error: String?,
    aiParsing: Boolean,
    historyEntries: List<AiImportHistoryEntry>,
    historySourceHidden: Boolean,
    historyButtonModifier: Modifier = Modifier,
    onHistoryButtonBoundsChanged: (Rect) -> Unit,
    onOpenHistory: (Rect, android.view.View?) -> Unit,
    onOpenHistoryEntry: (AiImportHistoryEntry, Rect) -> Unit,
    onPrimaryAction: () -> Unit
) {
    val nativeHeading = LocalControlDialogHeading.current
    val nativeChrome = nativeHeading != null
    val nativeSurface = LocalControlDialogSurface.current
    val materialForeground = com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalNativeMaterialForeground.current
        .takeUnless { it == ComposeColor.Unspecified }
    // A home morph owns wallpaper contrast; standalone native dialogs follow the app theme.
    val textColor = materialForeground
        ?: if (nativeSurface) appPanelForegroundColor(state.config) else glassForegroundColor(state.config)
    val dialogLightStyle = materialForeground?.let { it.luminance() < 0.5f }
        ?: if (nativeSurface) !appUsesDarkTheme(state.config) else glassUsesLightStyle(state.config)
    val windowSize = currentWindowSizeDp()
    val safeInsets = WindowInsets.safeDrawing.asPaddingValues()
    val safeHeight = (
        windowSize.height -
            safeInsets.calculateTopPadding() -
            safeInsets.calculateBottomPadding() -
            32.dp
        ).coerceAtLeast(280.dp)
    // All three modes share one stable middle-sized shell. Changing import mode now swaps only
    // the inner content; the platform dialog and its expensive backdrop are never remeasured.
    val panelHeight = minOf(safeHeight, 500.dp)
    val mode = selectedMode
    CompositionLocalProvider(LocalContentColor provides textColor) {
    Column(
        Modifier
            .fillMaxWidth()
            .then(if (nativeChrome) Modifier.heightIn(max = com.itos.coui.dialog.CouiDialogDefaults.maxHeight) else Modifier.height(panelHeight))
    ) {
        val manualTitle = stringResource(R.string.import_manual_title)
        if (nativeHeading != null) nativeHeading(manualTitle) else LiquidDialogHeader(
            title = manualTitle,
            onDismiss = onCancel,
            backdrop = backdrop,
            config = state.config,
            buttonBlurRadius = 4.dp,
            buttonLightStyleOverride = dialogLightStyle,
            onConfirm = onPrimaryAction
        )
        if (mode == 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedRectangle(22.dp))
                    .background(ComposeColor.Black.copy(alpha = if (dialogLightStyle) 0.035f else 0.18f))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(stringResource(R.string.import_ics_local_title), color = textColor, style = MaterialTheme.typography.labelMedium)
                    Text(
                        stringResource(R.string.import_ics_local_subtitle),
                        color = textColor.copy(alpha = 0.62f),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedRectangle(22.dp))
                    .background(ComposeColor.Black.copy(alpha = if (dialogLightStyle) 0.035f else 0.18f))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(stringResource(R.string.import_current_ai), color = textColor.copy(alpha = 0.62f), style = MaterialTheme.typography.labelSmall)
                    Text(
                        "${aiSettings.profile.displayName} / ${aiSettings.profile.defaultModel}",
                        color = textColor,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                DialogLiquidButton(
                    backdrop,
                    stringResource(R.string.import_refresh),
                    onRefreshSettings,
                    monochromeNeutral = true,
                    lightStyleOverride = dialogLightStyle
                )
            }
        }
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            LiquidOptionTabs(
                selectedIndex = selectedMode,
                labels = listOf(
                    stringResource(R.string.import_mode_paste),
                    stringResource(R.string.import_mode_ics),
                    stringResource(R.string.import_mode_file)
                ),
                backdrop = backdrop,
                config = state.config,
                width = maxWidth,
                highContrast = true,
                followAppTheme = false,
                onSelected = onModeSelected
            )
        }
        if (mode == 0) {
            LiquidDialogBody {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DialogLiquidButton(
                            backdrop,
                            stringResource(R.string.import_copy_prompt),
                            onCopyPrompt,
                            modifier = Modifier.weight(1f),
                            monochromeNeutral = true,
                            lightStyleOverride = dialogLightStyle
                        )
                        DialogLiquidButton(
                            backdrop,
                            stringResource(R.string.import_clean_format),
                            onCleanText,
                            modifier = Modifier.weight(1f),
                            monochromeNeutral = true,
                            lightStyleOverride = dialogLightStyle
                        )
                    }
                    DialogCapsuleField(
                        value = jsonText,
                        onValueChange = onJsonTextChange,
                        placeholder = stringResource(R.string.import_paste_placeholder),
                        config = state.config,
                        minLines = 5,
                        cornerRadius = 16.dp,
                        fieldTextColor = textColor,
                        fieldLightStyleOverride = dialogLightStyle,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        } else {
            LiquidDialogBody {
                SleepDownLazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                if (mode == 1) {
                                    stringResource(R.string.import_ics_desc)
                                } else {
                                    stringResource(R.string.import_file_desc)
                                },
                                color = textColor.copy(alpha = 0.86f),
                                style = MaterialTheme.typography.bodyMedium,
                                lineHeight = 21.sp
                            )
                            selectedFileName?.let { Text(stringResource(R.string.import_selected_file, it), color = textColor) }
                            routeMessage?.let {
                                Text(it, color = textColor.copy(alpha = 0.78f), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    item {
                        Text(
                            stringResource(R.string.import_recent),
                            modifier = Modifier.padding(top = 8.dp),
                            color = textColor.copy(alpha = 0.72f),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (historyEntries.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier.fillMaxWidth().height(96.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    stringResource(R.string.import_no_history),
                                    color = textColor.copy(alpha = 0.50f),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    } else {
                        items(historyEntries.take(3), key = { it.id }) { entry ->
                            var entryBounds by remember(entry.id) { mutableStateOf(Rect.Zero) }
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedRectangle(18.dp))
                                    .background(textColor.copy(alpha = 0.055f))
                                    .onGloballyPositioned { entryBounds = it.boundsInWindow() }
                                    .clickable(
                                        enabled = true,
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) {
                                        if (entryBounds.width > 1f) onOpenHistoryEntry(entry, entryBounds)
                                    }
                            ) {
                                AiImportHistoryRowContent(
                                    entry = entry,
                                    modifier = Modifier.fillMaxWidth(),
                                    textColor = textColor
                                )
                            }
                        }
                    }
                }
            }
        }
        error?.let {
            Text(
                it,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
        }
        val historyAction: @Composable (Modifier) -> Unit = { historyModifier ->
            var historyButtonBounds by remember { mutableStateOf(Rect.Zero) }
            LiveTransitionButton(
                modifier = historyModifier.onGloballyPositioned {
                    historyButtonBounds = it.boundsInWindow()
                    onHistoryButtonBoundsChanged(historyButtonBounds)
                },
                show = !historySourceHidden,
            ) { sourceView ->
                // Keep the real button in the layout while the native transition owns it: a
                // placeholder of a different height would move the measured return bounds.
                DialogLiquidButton(
                    backdrop = backdrop,
                    label = stringResource(R.string.import_history),
                    role = DialogButtonRole.Cancel,
                    iconRes = R.drawable.ic_history,
                    modifier = Modifier.fillMaxWidth().then(historyButtonModifier),
                    destructiveFilled = !nativeChrome,
                    monochromeNeutral = nativeChrome,
                    height = if (nativeChrome) com.itos.coui.dialog.CouiDialogDefaults.buttonHeight else 40.dp,
                    onClick = {
                        if (!historySourceHidden && historyButtonBounds.width > 1f)
                            onOpenHistory(historyButtonBounds, sourceView)
                    }
                )
            }
        }
        val primaryLabel = when {
            aiParsing -> stringResource(R.string.import_parsing)
            mode == 0 -> stringResource(R.string.import_parse_and_preview)
            mode == 1 -> stringResource(R.string.import_choose_ics)
            else -> stringResource(R.string.import_upload_file)
        }
        if (nativeChrome) {
            historyAction(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp))
            LiquidAlertActions(listOf(
                LiquidAlertAction(stringResource(R.string.action_cancel), LiquidAlertActionStyle.Cancel, onClick = onCancel),
                LiquidAlertAction(primaryLabel, LiquidAlertActionStyle.Primary, enabled = !aiParsing,
                    dismissOnClick = false, onClick = onPrimaryAction)
            ), backdrop, state.config)
        } else LiquidDialogFooter {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                historyAction(Modifier.weight(1f))
                DialogLiquidButton(backdrop = backdrop, label = primaryLabel, role = DialogButtonRole.Confirm,
                    iconRes = R.drawable.ic_download, modifier = Modifier.weight(1f), onClick = onPrimaryAction)
            }
        }
    }
    }
}
