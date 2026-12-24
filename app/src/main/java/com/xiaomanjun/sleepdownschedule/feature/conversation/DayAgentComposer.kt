package com.xiaomanjun.sleepdownschedule.feature.conversation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.itos.coui.messageinput.CouiMessageInputBarDefaults
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.catalog.components.LiquidButton
import com.kyant.backdrop.catalog.utils.InteractiveHighlight
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedCornerStyle
import com.kyant.shapes.RoundedRectangle
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.core.ui.controls.LiquidInputSurface
import com.xiaomanjun.sleepdownschedule.core.ui.controls.liquidInputForeground
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalNativeMaterialSurfaceActive
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalNativeMaterialSurfaceRenderer
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.NativeMaterialSurfaceRequest
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.NativeMaterialSurfaceRole
import com.xiaomanjun.sleepdownschedule.core.ui.material.controlAccentColor
import com.xiaomanjun.sleepdownschedule.glass.ui.GlassSurface
import com.xiaomanjun.sleepdownschedule.glass.ui.GlassTokens
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownDesignTokens

@Composable
internal fun AgentOperationLiquidButton(
    text: String,
    backdrop: Backdrop?,
    destructive: Boolean,
    applied: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val textColor = when {
        applied -> Color.White.copy(alpha = 0.55f)
        else -> Color.White
    }
    val bgColor = when {
        destructive -> Color(0xFFFF453A)
        else -> controlAccentColor(Color(0xFF0A84FF))
    }
    if (backdrop != null) {
        LiquidButton(
            onClick = { if (!applied && enabled) onClick() },
            enabled = !applied && enabled,
            backdrop = backdrop,
            modifier = modifier,
            height = 42.dp,
            surfaceColor = if (applied || !enabled) bgColor.copy(alpha = 0.35f) else bgColor.copy(alpha = 0.88f),
            tint = if (applied || !enabled) Color.Unspecified else bgColor,
            contentPadding = PaddingValues(horizontal = 16.dp),
            blurRadius = 6.dp,
            lensHeight = 14.dp,
            lensAmount = 20.dp
        ) {
            Text(
                text,
                color = textColor,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                textAlign = TextAlign.Center
            )
        }
    } else {
        val background = if (applied || !enabled) bgColor.copy(alpha = 0.30f) else bgColor
        Box(
            modifier = modifier
                .height(42.dp)
                .clip(Capsule())
                .background(background.copy(alpha = if (applied) 0.46f else 0.94f))
                .clickable(enabled = !applied && enabled, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text,
                color = textColor,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun AgentSimplePressSurface(
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    modifier: Modifier = Modifier,
    shape: Shape,
    tokens: GlassTokens,
    onClick: () -> Unit,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    GlassSurface(
        nativeMaterial = true,
        backdrop = backdrop,
        config = config,
        modifier = modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClick = onClick
        ),
        shape = shape,
        tokens = tokens
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            val nativeMaterial = com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LocalNativeMaterialSurfaceActive.current
            if (!nativeMaterial) Box(
                Modifier
                    .matchParentSize()
                    .background(Color.Black.copy(alpha = 0.055f), shape)
            )
            content()
            if (pressed && !nativeMaterial) {
                Box(
                    Modifier
                        .matchParentSize()
                        .background(Color.Black.copy(alpha = 0.14f), shape)
                )
            }
        }
    }
}

/** Compact, icon-only window controls with a full touch target and spoken labels. */
@Composable
internal fun AgentWindowIconButton(
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    collapse: Boolean = false,
    onClick: () -> Unit
) {
    val strings = LocalContext.current.resources
    val label = if (collapse) strings.getString(R.string.home_exit_full) else strings.getString(R.string.home_enter_full)
    val glyph: @Composable () -> Unit = {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (collapse) Icons.Rounded.CloseFullscreen else Icons.Rounded.OpenInFull,
                contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp)
            )
        }
    }
    Box(
        Modifier.size(48.dp).semantics { contentDescription = label }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null,
                role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
    val buttonSize = SleepDownDesignTokens.SecondaryPage.BackButtonSize
    val buttonModifier = Modifier.size(buttonSize)
        GlassSurface(
            nativeMaterial = true,
            nativeDark = true,
            backdrop = backdrop,
            config = config,
            modifier = buttonModifier.clip(CircleShape),
            shape = Capsule(),
            tokens = GlassTokens.dialog().copy(blur = 6.dp, lensHeight = 12.dp, lensAmount = 18.dp,
                chromaticAberration = false, surfaceAlpha = 0.10f, shadowAlpha = 0f),
            baseSurfaceColorOverride = Color.White
        ) { glyph() }
    }
}

/** Keep one editable node when the top assistant expands into a full conversation. */
@Composable
internal fun ConversationComposer(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    composerFocus: ComposerFocus,
    foreground: Color,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    showStop: Boolean,
    actionEnabled: Boolean,
    onSend: () -> Unit,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    submittedContent: (@Composable () -> Unit)? = null,
    sharedHighlight: InteractiveHighlight? = null,
    surfaceVisibility: () -> Float = { 1f },
    trailingTools: (@Composable () -> Unit)? = null,
    tools: @Composable () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val accent = controlAccentColor(Color(0xFF0A84FF))
    val sendButton: @Composable () -> Unit = {
        ComposerSendButton(showStop, actionEnabled, foreground, accent, onAction)
    }
    ComposerSurface(
        modifier = modifier, backdrop = backdrop, foreground = foreground, config = config,
        focused = focused && submittedContent == null, compact = compact,
        surfaceVisibility = surfaceVisibility, sharedHighlight = sharedHighlight,
    ) {
        Column(
            Modifier.fillMaxWidth()
                .animateContentSize(tween(180), alignment = Alignment.BottomCenter)
                .padding(horizontal = 6.dp, vertical = 4.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = if (compact) 0.dp else 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) {
                    if (submittedContent != null) {
                        submittedContent()
                    } else {
                        ComposerField(value, onValueChange, placeholder, composerFocus, foreground, accent,
                            onFocusChange = { focused = it }, onSend = onSend)
                    }
                }
                AnimatedVisibility(visible = submittedContent == null && value.isNotEmpty()) {
                    Box(Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Button) {
                        onValueChange("")
                        composerFocus.request()
                    }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Cancel, stringResource(R.string.assistant_field_clear),
                            tint = foreground.copy(alpha = 0.48f), modifier = Modifier.size(19.dp))
                    }
                }
                if (compact) sendButton()
            }
            if (!compact) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).padding(start = 4.dp, end = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        tools()
                    }
                    if (trailingTools != null) {
                        Box(Modifier.padding(end = 2.dp), contentAlignment = Alignment.Center) {
                            trailingTools()
                        }
                    }
                    sendButton()
                }
            }
        }
    }
}

@Composable
private fun ComposerField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    composerFocus: ComposerFocus,
    foreground: Color,
    accent: Color,
    onFocusChange: (Boolean) -> Unit,
    onSend: () -> Unit,
) {
    // Preserve IME composition and selection on local edits. Recall, queue edits and send can
    // replace the host draft independently, in which case the cursor belongs at the new end.
    var local by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    val editable = if (local.text == value) local else TextFieldValue(value, TextRange(value.length))
    if (editable != local) SideEffect { local = editable }
    val style = if (LocalNativeMaterialSurfaceActive.current) {
        CouiMessageInputBarDefaults.textStyle().merge(MaterialTheme.typography.bodyLarge)
    } else MaterialTheme.typography.bodyLarge
    BasicTextField(
        value = editable,
        onValueChange = { next ->
            local = next
            if (next.text != value) onValueChange(next.text)
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp, max = 112.dp)
            .then(composerFocus.fieldModifier())
            .onFocusChanged { onFocusChange(it.isFocused) },
        textStyle = style.copy(color = foreground),
        cursorBrush = SolidColor(accent),
        maxLines = 4,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = { onSend() }),
        decorationBox = { inner ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) {
                    Text(placeholder, color = foreground.copy(alpha = 0.58f), style = style,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                inner()
            }
        }
    )
}

@Composable
private fun ComposerSurface(
    modifier: Modifier,
    backdrop: Backdrop?,
    foreground: Color,
    config: ScheduleConfigEntity,
    focused: Boolean,
    compact: Boolean,
    surfaceVisibility: () -> Float,
    sharedHighlight: InteractiveHighlight?,
    content: @Composable () -> Unit,
) {
    val dark = foreground.luminance() > 0.5f
    val shape = RoundedRectangle(if (compact) 28.dp else 24.dp, style = RoundedCornerStyle.Continuous)
    val native = LocalNativeMaterialSurfaceRenderer.current
    if (native?.invoke(NativeMaterialSurfaceRequest(
            modifier = modifier, shape = shape, dark = dark,
            role = NativeMaterialSurfaceRole.MessageInput, surfaceAlpha = surfaceVisibility,
            backdrop = backdrop,
        ), content) == true) return

    val scope = rememberCoroutineScope()
    val highlight = sharedHighlight ?: remember(scope) { InteractiveHighlight(scope) }
    Box(modifier) {
        val surface = Modifier.graphicsLayer { alpha = surfaceVisibility() }
        if (backdrop != null) {
            LiquidInputSurface(backdrop, highlight, dark, modifier = surface, shape = shape, focused = focused)
        } else {
            GlassSurface(
                backdrop = null, config = config, shape = shape,
                modifier = Modifier.matchParentSize().then(surface),
                tokens = GlassTokens.dialog().copy(surfaceAlpha = 0.88f, shadowAlpha = 0.06f),
                baseSurfaceColorOverride = if (dark) Color(0xFF28282A) else Color.White
            ) {}
        }
        Box(Modifier.liquidInputForeground(highlight, dark = dark, shape = shape)) {
            content()
        }
    }
}

@Composable
private fun ComposerSendButton(
    showStop: Boolean,
    enabled: Boolean,
    foreground: Color,
    accent: Color,
    onClick: () -> Unit,
) {
    val fill = if (enabled) accent else foreground.copy(alpha = 0.10f)
    val ink = when {
        !enabled -> foreground.copy(alpha = 0.42f)
        accent.luminance() > 0.38f -> Color.Black
        else -> Color.White
    }
    Box(
        Modifier.size(48.dp).clip(CircleShape).clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(38.dp).background(fill, CircleShape), contentAlignment = Alignment.Center) {
            Icon(if (showStop) Icons.Rounded.Stop else Icons.Rounded.ArrowUpward,
                contentDescription = stringResource(if (showStop) R.string.home_stop else R.string.home_send),
                tint = ink, modifier = Modifier.size(23.dp))
        }
    }
}
