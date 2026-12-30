package com.xiaomanjun.sleepdownschedule.ui.designsystem

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.itos.coui.checkbox.Checkbox
import com.itos.coui.checkbox.CouiCheckboxDefaults
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.icons.CouiIcons
import com.itos.coui.motion.couiScaleVisibility
import com.itos.coui.motion.rememberCouiScaleVisibility
import com.itos.coui.navigation.CouiDockDefaults
import com.itos.coui.text.CouiTextKind
import com.itos.coui.theme.CouiTheme
import com.itos.coui.theme.LocalCouiMaterialEnabled
import com.itos.coui.topappbar.CouiTopAppBarDefaults
import com.itos.coui.topappbar.TopAppBar
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.glass.components.LiquidButton
import com.kyant.shapes.RoundedRectangle
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.LiquidHomeDockHeight
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.ui.controls.CouiSettingsToolbarTextButton
import com.xiaomanjun.sleepdownschedule.ui.environment.LocalSettingsEditorProgress
import com.xiaomanjun.sleepdownschedule.backdrop.rememberCouiGlassBackdrop
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal val CourseManagementCardCornerRadius = 20.dp
internal val CourseManagementCardShape = RoundedRectangle(CourseManagementCardCornerRadius)

@Stable
internal class CardDeletionSelection(val selectLabel: String? = null) {
    private var keys by mutableStateOf<Set<String>?>(null)
    val active: Boolean get() = keys != null
    val selectedKeys: Set<String> get() = keys.orEmpty()
    var deleting by mutableStateOf(false)

    fun start(key: String) {
        keys = setOf(key)
    }

    fun toggle(key: String) {
        val current = keys ?: return
        if (!deleting) keys = if (key in current) current - key else current + key
    }

    fun selectAll(available: Set<String>) {
        if (active && !deleting) keys = if (selectedKeys.containsAll(available)) emptySet() else available
    }

    fun cancel() {
        if (!deleting) keys = null
    }
}

@Composable
internal fun Modifier.cardSelectionInteraction(
    selection: CardDeletionSelection,
    key: String,
    enabled: Boolean,
    dark: Boolean,
    onLongClick: () -> Unit = { selection.start(key) },
    selectable: Boolean = true,
    listFeedback: Boolean = false,
    onClick: () -> Unit,
): Modifier {
    if (selection.active && !selectable) return this
    val interaction = remember { MutableInteractionSource() }
    val interactive = enabled && !selection.deleting
    val feedback = couiButtonFeedback(dark, interaction, interactive, list = listFeedback)
    return if (selection.active) {
        feedback.toggleable(key in selection.selectedKeys, interaction, null, interactive, Role.Checkbox) {
            selection.toggle(key)
        }
    } else {
        feedback.combinedClickable(
            interactionSource = interaction, indication = null, enabled = interactive,
            role = Role.Button,
            onLongClickLabel = selection.selectLabel.takeIf { selectable },
            onLongClick = onLongClick.takeIf { selectable },
            onClick = onClick,
        )
    }
}
internal val CardDeleteBottomSpace = 80.dp

@Composable
internal fun CardSelectionCheck(checked: Boolean, enabled: Boolean, dark: Boolean) {
    Checkbox(checked = checked, enabled = enabled,
        colors = CouiCheckboxDefaults.colors(MaterialTheme.colorScheme.primary, dark))
}

/** Draws the editing chrome after the list that supplies the material. */
@Composable
internal fun <T> BoxScope.CardSelectionChrome(
    selection: CardDeletionSelection,
    cards: Map<String, T>,
    config: ScheduleConfigEntity,
    backdrop: Backdrop,
    confirmationTitle: String,
    confirmationMessage: (Int) -> String,
    onDelete: suspend (List<T>) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var pending by remember(selection) { mutableStateOf<List<T>?>(null) }
    var error by remember(selection) { mutableStateOf<String?>(null) }
    val selected = selection.selectedKeys.mapNotNull(cards::get)
    val selectionLabel = selection.selectLabel ?: stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_select_course)
    val deleteFailedFallback = stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_delete_failed_retry)
    val canAct = !selection.deleting && pending == null
    val colors = CouiTheme.colorScheme
    val editorProgress = LocalSettingsEditorProgress.current
    val material = LocalCouiMaterialEnabled.current
    fun cancel() {
        if (canAct) {
            error = null
            selection.cancel()
        }
    }

    if (selection.active) {
        DisposableEffect(editorProgress) {
            val previousProgress = editorProgress?.floatValue
            editorProgress?.floatValue = 1f
            onDispose { if (previousProgress != null) editorProgress?.floatValue = previousProgress }
        }
        BackHandler(onBack = ::cancel)
        TopAppBar(
            modifier = Modifier.align(Alignment.TopCenter)
                .then(if (material) Modifier else Modifier.background(colors.background)),
            centerTitle = true,
            title = {
                com.itos.coui.text.Text(
                    text = if (selected.isEmpty()) selectionLabel else stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_selected_count, selected.size),
                    kind = CouiTextKind.TopBar, maxLines = 1
                )
            },
            navigationIcon = { CouiSettingsToolbarTextButton(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_cancel), canAct, ::cancel) },
            actions = {
                CouiSettingsToolbarTextButton(
                    if (cards.isNotEmpty() && selected.size == cards.size) stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_deselect_all) else stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_select_all),
                    canAct && cards.isNotEmpty()
                ) { selection.selectAll(cards.keys) }
            },
            colors = CouiTopAppBarDefaults.colors(backgroundColor = colors.background),
            backdrop = rememberCouiGlassBackdrop(backdrop)
        )
    }
    val deleteEnabled = selected.isNotEmpty() && canAct
    CardSelectionFloatingAction(
        visible = selection.active,
        label = if (selection.deleting) stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_delete_in_progress) else stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_delete),
        icon = CouiIcons.Delete,
        ink = if (deleteEnabled) MaterialTheme.colorScheme.error else colors.onSurfaceVariant,
        enabled = deleteEnabled,
        backdrop = backdrop,
        errorMessage = error,
        onClick = {
            error = null
            pending = selected
        },
    )
    pending?.let { originals ->
        LiquidAlertDialog(
            title = confirmationTitle, message = confirmationMessage(originals.size), config = config, onDismissRequest = { pending = null },
            actions = listOf(
                LiquidAlertAction(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_cancel), LiquidAlertActionStyle.Cancel) { pending = null },
                LiquidAlertAction(stringResource(com.xiaomanjun.sleepdownschedule.R.string.ui_delete), LiquidAlertActionStyle.Destructive) {
                    pending = null
                    selection.deleting = true
                    scope.launch {
                        try {
                            onDelete(originals)
                            selection.deleting = false
                            selection.cancel()
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (failure: Exception) {
                            error = failure.message ?: deleteFailedFallback
                        } finally {
                            selection.deleting = false
                        }
                    }
                }
            )
        )
    }
}

@Composable
internal fun BoxScope.CardSelectionFloatingAction(
    visible: Boolean,
    label: String,
    icon: ImageVector,
    ink: Color,
    enabled: Boolean,
    backdrop: Backdrop,
    errorMessage: String? = null,
    onClick: () -> Unit,
) {
    val visibility = rememberCouiScaleVisibility(visible)
    if (!visibility.isPresent) return
    val effects = LocalVisualEffects.current
    val height = if (effects.usesGlowMaterials) CouiDockDefaults.barHeight else LiquidHomeDockHeight
    Column(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .padding(bottom = 16.dp)
            .couiScaleVisibility(visibility),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        errorMessage?.let {
            Text(it, Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
        }
        LiquidButton(
            onClick = onClick,
            backdrop = backdrop,
            modifier = Modifier.width(148.dp),
            height = height,
            enabled = enabled,
            preserveMaterialWhenDisabled = true,
            nativePrimaryColor = Color.Unspecified,
            surfaceColor = CouiTheme.colorScheme.background.copy(alpha = 0.86f)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(icon, null, Modifier.size(24.dp), tint = ink)
                com.itos.coui.text.Text(
                    text = label,
                    kind = CouiTextKind.GroupTitle,
                    color = ink,
                    maxLines = 1,
                )
            }
        }
    }
}
