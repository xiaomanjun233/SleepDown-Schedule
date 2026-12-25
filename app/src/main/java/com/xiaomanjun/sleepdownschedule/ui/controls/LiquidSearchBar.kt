package com.xiaomanjun.sleepdownschedule.ui.controls

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.itos.coui.icons.CouiIcons
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.glass.components.LiquidButton
import com.xiaomanjun.sleepdownschedule.glass.components.InteractiveHighlight
import com.sleepdown.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import com.xiaomanjun.sleepdownschedule.R

private val SearchHeight = 40.dp
private val LightShadow = Shadow(9.2.dp, DpOffset(0.dp, 4.5.dp), Color.Black.copy(alpha = .14f))
private val DarkShadow = Shadow(11.dp, DpOffset(0.dp, 4.dp), Color.Black.copy(alpha = .42f))

/** The host owns the query, expansion target and placement. Only the field and action move here. */
@Composable
internal fun LiquidSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    expanded: Boolean,
    placeholder: String,
    dark: Boolean,
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
    actionLabel: String = stringResource(R.string.action_cancel),
    // IME-driven docks observe keyboard height and have no independent expansion state.
    onExpandedChange: ((Boolean) -> Unit)? = null,
    requestInputFocus: Boolean = onExpandedChange != null,
) {
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val requester = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val highlight = remember(scope) { InteractiveHighlight(scope) }
    var focused by remember { mutableStateOf(false) }
    fun dismissKeyboard() {
        if (focused) {
            keyboard?.hide()
            focus.clearFocus(force = true)
        }
    }
    BackHandler(enabled = focused && onExpandedChange == null) { dismissKeyboard() }
    LaunchedEffect(expanded) {
        if (!expanded) dismissKeyboard()
        else if (requestInputFocus && !focused) requester.requestFocus()
    }
    val split by animateFloatAsState(
        if (expanded) 1f else 0f, spring(dampingRatio = .75f, stiffness = 158f), label = "search-split"
    )
    val foreground = if (dark) Color.White else Color(0xFF1A1A1A)
    val style = MaterialTheme.typography.bodyLarge.copy(color = foreground)
    val actionStyle = style.copy(fontWeight = FontWeight.Medium)
    val labelWidth = rememberTextMeasurer().measure(actionLabel, actionStyle, maxLines = 1).size.width
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1f else -1f
    val preferred = with(LocalDensity.current) { (labelWidth.toDp() + 32.dp).coerceIn(SearchHeight, 152.dp) }
    val fallback = if (dark) Color(0xFF262626) else Color(0xFFF3F3F3)
    BoxWithConstraints(modifier.height(SearchHeight), contentAlignment = Alignment.CenterStart) {
        // Reserve a usable field even in split screen. Never squeeze the label during the split.
        val room = (maxWidth - 86.dp).coerceAtLeast(0.dp)
        val actionWidth = minOf(room, preferred)
        val gap = minOf(12.dp, room - actionWidth)
        val progress = if (actionWidth >= 24.dp) split.coerceIn(0f, 1f) else 0f
        if (progress > .001f) {
            val action = Modifier.align(Alignment.CenterEnd).width(actionWidth).graphicsLayer {
                // MeowDesign specifies cancel travel and defocus in physical pixels.
                translationX = direction * 20f * (1f - progress)
                scaleX = .5f + .5f * progress
                scaleY = scaleX
                alpha = (progress / .2f).coerceAtMost(1f)
            }
            val close: () -> Unit = {
                dismissKeyboard()
                onExpandedChange?.invoke(false)
            }
            val label: @Composable () -> Unit = {
                val blur = with(LocalDensity.current) { (30f * (1f - progress)).toDp() }
                Text(actionLabel, style = actionStyle, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = if (progress == 1f) Modifier else Modifier.blur(blur).graphicsLayer {
                        alpha = progress.coerceAtLeast(.2f)
                    })
            }
            if (backdrop != null) {
                LiquidButton(onClick = close, backdrop = backdrop, modifier = action,
                    height = SearchHeight, enabled = expanded, contentPadding = PaddingValues(horizontal = 6.dp)) { label() }
            } else {
                Box(action.fillMaxHeight().clip(Capsule()).background(fallback)
                    .clickable(enabled = expanded, role = Role.Button, onClick = close),
                    contentAlignment = Alignment.Center) { label() }
            }
        }
        Box(Modifier.width(maxWidth - (actionWidth + gap) * progress).fillMaxHeight()) {
            if (backdrop != null) {
                LiquidInputSurface(backdrop, highlight, dark, shadow = if (dark) DarkShadow else LightShadow)
            }
            val surface = if (backdrop != null) Modifier.liquidInputForeground(highlight, dark = dark, shape = Capsule())
                else Modifier.clip(Capsule()).background(fallback)
            BasicTextField(
                value = query, onValueChange = onQueryChange, singleLine = true, textStyle = style,
                modifier = surface.fillMaxSize().semantics { contentDescription = placeholder }.focusRequester(requester).onFocusChanged {
                    focused = it.isFocused
                    if (focused && !expanded) onExpandedChange?.invoke(true)
                },
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { dismissKeyboard() }),
                decorationBox = { input ->
                    Row(Modifier.fillMaxSize().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) {
                            Icon(CouiIcons.SearchField, null, Modifier.size(20.dp), tint = foreground.copy(alpha = .62f))
                        }
                        Spacer(Modifier.width(4.dp))
                        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty()) Text(placeholder, style = style, color = foreground.copy(alpha = .5f),
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            input()
                        }
                        if (query.isNotEmpty()) {
                            Box(Modifier.size(32.dp).clickable(role = Role.Button) { onQueryChange("") },
                                contentAlignment = Alignment.Center) {
                                Icon(CouiIcons.Close, stringResource(R.string.settings_clear_search),
                                    Modifier.size(18.dp).background(foreground.copy(alpha = if (dark) .30f else .24f),
                                        CircleShape).padding(2.5.dp), tint = Color.White)
                            }
                        }
                    }
                }
            )
        }
    }
}
