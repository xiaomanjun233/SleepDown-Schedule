package com.xiaomanjun.sleepdownschedule.feature.feedback

import com.xiaomanjun.sleepdownschedule.R
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.graphics.vector.ImageVector
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.core.content.edit
import com.itos.coui.chip.ChipTabButton
import com.itos.coui.chip.ChipTabRow
import com.itos.coui.chip.CouiChipTabItem
import com.itos.coui.floatingactionbutton.CouiFabDefaults
import com.itos.coui.floatingactionbutton.Fab
import com.itos.coui.search.SearchBar
import com.xiaomanjun.sleepdownschedule.ui.settings.CouiSettingsSearch
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsToolbarSearch
import com.xiaomanjun.sleepdownschedule.ui.settings.LocalCouiLiquidMaterial
import com.itos.coui.search.rememberCouiSearchBarState
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.AddMenuAction
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.GlowOverflowMenuButton
import com.xiaomanjun.sleepdownschedule.ui.designsystem.CardDeleteBottomSpace
import com.xiaomanjun.sleepdownschedule.ui.designsystem.CardDeletionSelection
import com.xiaomanjun.sleepdownschedule.ui.designsystem.CardSelectionCheck
import com.xiaomanjun.sleepdownschedule.ui.designsystem.CardSelectionChrome
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownFloatingAddButton
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownSecondaryPageList
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownSecondaryPageStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.cardSelectionInteraction
import com.xiaomanjun.sleepdownschedule.core.ui.interaction.findActivity
import com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects
import com.xiaomanjun.sleepdownschedule.ui.scaffold.settingsPageBackground
import com.xiaomanjun.sleepdownschedule.ui.settings.CouiSettingsPageScaffold
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsGroup
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsArrowPreference
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsBasicComponent
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import androidx.compose.ui.draw.clip
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.backdrop.rememberCouiGlassBackdrop
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassLayerBackdrop
import com.xiaomanjun.sleepdownschedule.transition.ActivityTransitionCoordinator
import com.xiaomanjun.sleepdownschedule.transition.LiveTransitionButton
import com.xiaomanjun.sleepdownschedule.transition.TransitionAnchorFrame
import com.xiaomanjun.sleepdownschedule.transition.TransitionAnchorProvider
import com.xiaomanjun.sleepdownschedule.transition.TransitionLaunchResult
import com.xiaomanjun.sleepdownschedule.transition.TransitionPayload
import com.xiaomanjun.sleepdownschedule.transition.TransitionRouteCatalog
import com.xiaomanjun.sleepdownschedule.transition.TransitionRouteId
import com.xiaomanjun.sleepdownschedule.transition.liveTransitionBoundsInActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal const val FeedbackEditorDarkExtra = "feedback_editor_dark"
internal const val FeedbackEditorAccentExtra = "feedback_editor_accent"

private enum class FeedbackView(
    @androidx.annotation.StringRes val labelRes: Int,
    val own: Boolean = false,
    val kind: FeedbackKind? = null,
    val status: FeedbackStatus? = null,
) {
    All(R.string.feedback_all),
    Feature(R.string.feedback_feature, kind = FeedbackKind.Feature),
    Bug(R.string.feedback_bug, kind = FeedbackKind.Bug),
    Mine(R.string.feedback_mine, own = true),
    InProgress(R.string.feedback_in_progress, status = FeedbackStatus.InProgress),
    PendingRelease(R.string.feedback_pending_release, status = FeedbackStatus.PendingRelease),
    Released(R.string.feedback_released, status = FeedbackStatus.Released),
    Rejected(R.string.feedback_rejected, status = FeedbackStatus.Rejected),
}

private const val HiddenFeedbackCategories = "hidden_categories"
private val FeedbackFabSize = 56.dp

private data class FeedbackFeedState(
    val items: List<FeedbackItem> = emptyList(),
    val total: Int = 0,
    val loadedPages: Int = 0,
    val initialLoading: Boolean = true,
    val loadingMore: Boolean = false,
    val error: String? = null,
    val loadMoreError: String? = null,
    val hasMore: Boolean = false,
)

@Composable
internal fun FeedbackScreen(
    config: ScheduleConfigEntity,
    onBack: (() -> Unit)? = null,
) {
    val context = LocalContext.current.applicationContext
    val client = remember(context) { FeedbackClient(context) }
    FeedbackScreen(config, client, onBack)
}

@Composable
internal fun FeedbackScreen(
    config: ScheduleConfigEntity,
    client: FeedbackService,
    onBack: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    var view by rememberSaveable { mutableStateOf(FeedbackView.All) }
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    var feedGeneration by remember { mutableIntStateOf(0) }
    var feed by remember { mutableStateOf(FeedbackFeedState()) }
    val selection = remember(context) { CardDeletionSelection(context.getString(R.string.feedback_select)) }
    var launching by remember { mutableStateOf(false) }
    val preferences = remember(context) { context.getSharedPreferences("feedback_display", Context.MODE_PRIVATE) }
    var hiddenCategories by remember(preferences) {
        mutableStateOf(preferences.getStringSet(HiddenFeedbackCategories, emptySet()).orEmpty().toSet())
    }
    val visibleCategories = FeedbackView.entries.filter { it == FeedbackView.All || it.name !in hiddenCategories }
    val visibleTabs = remember(visibleCategories, context) { visibleCategories.map { CouiChipTabItem(it, context.getString(it.labelRes)) } }
    val activeView = view.takeIf { it in visibleCategories } ?: FeedbackView.All
    val activity = context.findActivity()
    val scope = rememberCoroutineScope()
    val search = rememberCouiSearchBarState(searching)
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val dark = appUsesDarkTheme(config)
    val bodyBackdrop = rememberGlassLayerBackdrop(GlassBackdropDomain.Content, "feedback-list")

    fun setQuery(value: String) {
        if (query == value) return
        query = value
    }

    fun changeSearch(expanded: Boolean) {
        searching = expanded
        if (!expanded) setQuery("")
    }

    fun select(next: FeedbackView) {
        if (view == next) return
        view = next
    }

    fun toggleCategory(category: FeedbackView) {
        val key = category.name
        hiddenCategories = if (key in hiddenCategories) hiddenCategories - key else hiddenCategories + key
        preferences.edit { putStringSet(HiddenFeedbackCategories, hiddenCategories) }
        if (view == category && key in hiddenCategories) select(FeedbackView.All)
    }

    val editor = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        launching = false
        if (result.resultCode == Activity.RESULT_OK) {
            changeSearch(false)
            if (FeedbackView.Mine in visibleCategories) view = FeedbackView.Mine else view = FeedbackView.All
            refresh++
        }
    }
    BackHandler(enabled = searching && !selection.active) { changeSearch(false) }
    val term = query.trim()
    LaunchedEffect(activeView, term, refresh, client) {
        val generation = ++feedGeneration
        feed = FeedbackFeedState(initialLoading = true)
        if (term.isNotEmpty()) delay(280)
        try {
            val first = client.list(activeView.own, 0, term, activeView.kind, activeView.status)
            if (feedGeneration != generation) return@LaunchedEffect
            val merged = first.items.distinctBy(FeedbackItem::id).sortedWith(FeedbackProgressTimeComparator)
            feed = FeedbackFeedState(
                items = merged,
                total = first.total,
                loadedPages = 1,
                initialLoading = false,
                hasMore = first.items.isNotEmpty() && merged.size < first.total,
            )
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            if (feedGeneration == generation) {
                feed = FeedbackFeedState(initialLoading = false, error = feedbackError(error, context.resources))
            }
        }
    }
    fun loadNextPage() {
        if (feed.initialLoading || feed.loadingMore || !feed.hasMore) return
        val generation = feedGeneration
        val nextPage = feed.loadedPages
        val requestView = activeView
        val requestTerm = term
        feed = feed.copy(loadingMore = true, loadMoreError = null)
        scope.launch {
            try {
                val next = client.list(requestView.own, nextPage, requestTerm, requestView.kind, requestView.status)
                if (feedGeneration != generation) return@launch
                val merged = (feed.items + next.items).distinctBy(FeedbackItem::id)
                    .sortedWith(FeedbackProgressTimeComparator)
                val addedAny = merged.size > feed.items.size
                val nextHasMore = addedAny && next.items.isNotEmpty() && merged.size < next.total
                feed = feed.copy(
                    items = merged,
                    total = next.total,
                    loadedPages = nextPage + 1,
                    loadingMore = false,
                    loadMoreError = null,
                    hasMore = nextHasMore,
                )
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                if (feedGeneration == generation) {
                    feed = feed.copy(loadingMore = false, loadMoreError = feedbackError(error, context.resources))
                }
            }
        }
    }
    fun refreshAfterDeletion(@Suppress("UNUSED_PARAMETER") count: Int) {
        refresh++
    }
    val details = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        launching = false
        if (result.resultCode == Activity.RESULT_OK) refreshAfterDeletion(1)
    }
    fun openDetails(item: FeedbackItem, accent: Color) {
        val owner = activity ?: return
        if (launching) return
        launching = true
        focus.clearFocus()
        keyboard?.hide()
        val route = TransitionRouteCatalog.get(TransitionRouteId.FeedbackToDetail)
        val destination = Intent().setClassName(owner.packageName, route.destinationClassName)
            .putFeedbackDetailItem(item)
            .putExtra(FeedbackEditorDarkExtra, dark)
            .putExtra(FeedbackEditorAccentExtra, accent.toArgb())
        val result = ActivityTransitionCoordinator.openImmediate(owner, route.id, destination) { details.launch(it) }
        if (result is TransitionLaunchResult.Failed) {
            launching = false
            Toast.makeText(context, context.getString(R.string.feedback_open_detail_failed), Toast.LENGTH_SHORT).show()
        }
    }

    val listState = key(activeView, term) { rememberLazyListState() }
    LaunchedEffect(listState, activeView, term, refresh, selection.active) {
        snapshotFlow {
            val layout = listState.layoutInfo
            val lastVisible = layout.visibleItemsInfo.lastOrNull()?.index ?: -1
            Triple(lastVisible, layout.totalItemsCount, feed)
        }.distinctUntilChanged().collect { (lastVisible, totalCount, current) ->
            if (!selection.active &&
                !current.initialLoading &&
                current.hasMore &&
                !current.loadingMore &&
                current.loadMoreError == null &&
                totalCount > 0 &&
                lastVisible >= totalCount - 4
            ) {
                loadNextPage()
            }
        }
    }
    val loadedItems = feed.items
    val ownedItems = remember(loadedItems, activeView.own) {
        loadedItems.filter { activeView.own || it.owned }.associateBy(FeedbackItem::id)
    }
    CouiSettingsPageScaffold(
        title = context.getString(R.string.feedback_title),
        config = config,
        showBack = onBack != null,
        onBack = { if (searching) changeSearch(false) else onBack?.invoke() },
        topBarExtra = extra@ { backdrop ->
            if (selection.active) return@extra
            val accent = MaterialTheme.colorScheme.primary
            val categoryMenu: @Composable () -> Unit = {
                val actions = FeedbackView.entries.filter { it != FeedbackView.All }.map { category ->
                    AddMenuAction(label = context.getString(category.labelRes), checked = category in visibleCategories) {
                        toggleCategory(category)
                    }
                }
                GlowOverflowMenuButton(dark, interactive = true, actions, Modifier,
                    menuWidth = Dp.Unspecified, keepOpenOnSelection = true) { open ->
                    if (Build.VERSION.SDK_INT >= 34) {
                        ChipTabButton(
                            onClick = open, contentDescription = context.getString(R.string.feedback_categories_description),
                            backdrop = backdrop, dark = dark,
                        ) {
                            Icon(ImageVector.vectorResource(R.drawable.ic_feedback_filter), contentDescription = null, modifier = Modifier.size(20.dp))
                        }
                    } else {
                        IconButton(onClick = open) {
                            Icon(ImageVector.vectorResource(R.drawable.ic_feedback_filter), context.getString(R.string.feedback_categories_description))
                        }
                    }
                }
            }
            Column {
                val changeQuery: (String) -> Unit = { value ->
                    if (value.codePointCount(0, value.length) <= 100) setQuery(value)
                }
                if (LocalCouiLiquidMaterial.current && Build.VERSION.SDK_INT >= 31) {
                    SettingsToolbarSearch(CouiSettingsSearch(query, searching, changeQuery, ::changeSearch),
                        placeholder = context.getString(R.string.feedback_search_hint), backdrop = bodyBackdrop)
                } else SearchBar(
                    state = search, query = query,
                    onQueryChange = changeQuery,
                    onExpandedChange = ::changeSearch,
                    placeholder = context.getString(R.string.feedback_search_hint), cancelText = context.getString(R.string.action_cancel), clearDescription = context.getString(R.string.feedback_clear_search),
                    dark = dark, backdrop = backdrop,
                    onSearch = { focus.clearFocus() },
                )
                if (Build.VERSION.SDK_INT >= 34) {
                    ChipTabRow(
                        modifier = Modifier.fillMaxWidth(),
                        items = visibleTabs,
                        selectedKey = activeView,
                        onSelectedKeyChange = { select(it as FeedbackView) },
                        backdrop = backdrop,
                        dark = dark,
                        leadingAction = categoryMenu,
                        selectedContentColor = accent,
                        selectedColor = accent.copy(alpha = if (dark) 0.22f else 0.13f),
                    )
                } else {
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        categoryMenu()
                        val colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accent.copy(alpha = 0.14f), selectedLabelColor = accent,
                        )
                        Row(
                            Modifier.weight(1f).horizontalScroll(rememberScrollState())
                                .padding(horizontal = 8.dp).selectableGroup(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            visibleCategories.forEach { tab ->
                                 FilterChip(activeView == tab, { select(tab) }, { Text(context.getString(tab.labelRes)) }, colors = colors)
                            }
                        }
                    }
                }
            }
        },
    ) { padding, backdrop ->
        val accent = MaterialTheme.colorScheme.primary
        val pageColor = settingsPageBackground(config)
        Box(Modifier.fillMaxSize()) {
            SleepDownSecondaryPageList(
                contentTopPadding = padding.calculateTopPadding() + 8.dp,
                contentBottomPadding = padding.calculateBottomPadding() +
                    if (selection.active) CardDeleteBottomSpace else if (searching) 12.dp else 88.dp,
                modifier = Modifier.fillMaxSize().glassBackdropProducer(bodyBackdrop).background(pageColor),
                state = listState,
                style = SleepDownSecondaryPageStyle.Content,
            ) {
                when {
                    feed.initialLoading -> item(key = "feedback-loading") {
                        Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(Modifier.size(26.dp))
                        }
                    }
                    feed.error != null -> item(key = "feedback-error") {
                        FeedbackListMessage(feed.error!!, context.getString(R.string.feedback_retry)) { refresh++ }
                    }
                    else -> {
                        if (feed.items.isEmpty()) item(key = "feedback-empty") {
                            val message = when {
                                term.isNotEmpty() -> context.getString(R.string.feedback_no_match)
                                activeView == FeedbackView.All -> context.getString(R.string.feedback_no_public)
                                else -> context.getString(R.string.feedback_no_category)
                            }
                            FeedbackListMessage(message, context.getString(R.string.feedback_refresh)) { refresh++ }
                        }
                        items(feed.items, key = { it.id }) { item ->
                            val ownsItem = item.id in ownedItems
                            FeedbackRow(item, config, backdrop, dark, selection, ownsItem, enabled = !launching,
                                onSelect = {
                                    focus.clearFocus()
                                    keyboard?.hide()
                                    selection.start(item.id)
                                },
                            ) {
                                openDetails(item.copy(owned = ownsItem), accent)
                            }
                        }
                        if (!selection.active && feed.items.isNotEmpty()) {
                            when {
                                feed.loadingMore -> item(key = "feedback-loading-more") {
                                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator(Modifier.size(22.dp))
                                    }
                                }
                                feed.loadMoreError != null -> item(key = "feedback-load-more-error") {
                                    FeedbackListMessage(feed.loadMoreError!!, context.getString(R.string.feedback_retry)) { loadNextPage() }
                                }
                                !feed.hasMore -> item(key = "feedback-end") {
                                    Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                                        Text(
                                            context.getString(R.string.feedback_loaded_all, feed.items.size),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            style = MaterialTheme.typography.labelMedium,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (!searching && !selection.active) {
                Box(Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 16.dp, bottom = 16.dp)) {
                    LiveTransitionButton(cornerRadius = FeedbackFabSize / 2) { source ->
                        FeedbackAddButton(bodyBackdrop, dark, accent) {
                            if (activity == null || launching) return@FeedbackAddButton
                            launching = true
                            scope.launch {
                                var started = false
                                try {
                                    val route = TransitionRouteCatalog.get(TransitionRouteId.FeedbackToEditor)
                                    val intent = Intent().setClassName(activity.packageName, route.destinationClassName)
                                        .putExtra(FeedbackEditorDarkExtra, dark)
                                        .putExtra(FeedbackEditorAccentExtra, accent.toArgb())
                                    val anchor = source?.liveTransitionBoundsInActivity(activity)?.let { bounds ->
                                        TransitionAnchorFrame(bounds, minOf(bounds.width, bounds.height) / 2f, bitmap = null)
                                    }
                                    fun returnAnchor(frame: TransitionAnchorFrame?) = TransitionAnchorProvider {
                                        source?.liveTransitionBoundsInActivity(activity, coveredWindow = true)?.let {
                                            frame?.copy(boundsInWindow = it)
                                        }
                                    }
                                    val result = ActivityTransitionCoordinator.open(
                                        activity, route.id, intent,
                                        TransitionPayload(
                                            openingAnchor = anchor,
                                            returnAnchorProvider = returnAnchor(anchor),
                                            backgroundColor = pageColor.toArgb(),
                                            openingSourceView = source,
                                            floatingAddSource = true,
                                        ),
                                        launchActivity = { destination, options ->
                                            if (options != null) destination.putExtra(
                                                ActivityResultContracts.StartActivityForResult.EXTRA_ACTIVITY_OPTIONS_BUNDLE, options,
                                            )
                                            editor.launch(destination)
                                        },
                                    )
                                    started = result !is TransitionLaunchResult.Failed
                                    if (!started) Toast.makeText(context, context.getString(R.string.feedback_open_new_failed), Toast.LENGTH_SHORT).show()
                                } catch (cancellation: CancellationException) {
                                    throw cancellation
                                } catch (_: Exception) {
                                    Toast.makeText(context, context.getString(R.string.feedback_open_new_failed), Toast.LENGTH_SHORT).show()
                                } finally {
                                    if (!started) launching = false
                                }
                            }
                        }
                    }
                }
            }
            CardSelectionChrome(
                selection = selection,
                cards = ownedItems,
                config = config,
                backdrop = bodyBackdrop,
                confirmationTitle = context.getString(R.string.feedback_delete_title),
                confirmationMessage = { count -> context.getString(R.string.feedback_delete_message, count) },
                onDelete = { items ->
                    var deleted = 0
                    try {
                        for (item in items) {
                            client.delete(item.id)
                            deleted++
                        }
                        Toast.makeText(context, context.getString(R.string.feedback_deleted), Toast.LENGTH_SHORT).show()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        val message = feedbackError(error, context.resources)
                        throw FeedbackRequestException(if (deleted == 0) message else context.getString(R.string.feedback_deleted_count, deleted, message))
                    } finally {
                        if (deleted > 0) refreshAfterDeletion(deleted)
                    }
                },
            )
        }
    }
}

@Composable
private fun FeedbackRow(
    item: FeedbackItem,
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    dark: Boolean,
    selection: CardDeletionSelection,
    owned: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val statusColor = feedbackStatusColor(item, dark)
    val firstLine = item.description.lineSequence().firstOrNull().orEmpty()
    val preview = if (firstLine.length > 72) firstLine.take(71) + "…" else firstLine
    val summary = listOf(item.kindLabel(context.resources), item.releaseVersion, preview).filter(String::isNotBlank).joinToString(" · ")
    SettingsGroup(backdrop, config) {
        Column(Modifier.fillMaxWidth()
            .cardSelectionInteraction(
                selection, item.id, enabled, dark, onLongClick = onSelect, selectable = owned,
                listFeedback = true, onClick = onClick,
            )) {
            if (selection.active) {
                SettingsBasicComponent(title = item.title, summary = summary, endActions = {
                    FeedbackStatusBadge(item, statusColor)
                    if (owned) {
                        CardSelectionCheck(item.id in selection.selectedKeys, enabled && !selection.deleting, dark)
                    }
                })
            } else {
                SettingsArrowPreference(title = item.title, summary = summary,
                    endActions = { FeedbackStatusBadge(item, statusColor) })
            }
            val reply = item.note.trim().replace(Regex("\\s+"), " ")
            FeedbackProgress(
                item.stage,
                statusColor,
                dark,
                Modifier.padding(start = 20.dp, end = 20.dp, bottom = if (reply.isNotEmpty()) 10.dp else 16.dp),
            )
            if (reply.isNotEmpty()) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, bottom = 14.dp)
                        .clip(RoundedRectangle(12.dp))
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = if (dark) 0.07f else 0.045f))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        context.getString(R.string.feedback_developer_reply, reply),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
internal fun feedbackStatusColor(item: FeedbackItem, dark: Boolean): Color =
    when (item.stage) {
        FeedbackStatus.Released -> if (dark) Color(0xFF87DDB0) else Color(0xFF16714B)
        FeedbackStatus.Rejected, FeedbackStatus.Duplicate, FeedbackStatus.Unknown -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.primary
    }

@Composable
internal fun FeedbackStatusBadge(item: FeedbackItem, color: Color) {
    val resources = LocalContext.current.resources
    Text(item.statusLabel(resources), color = color, style = MaterialTheme.typography.labelMedium,
        maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.clip(Capsule()).background(color.copy(alpha = 0.14f))
            .padding(horizontal = 9.dp, vertical = 4.dp))
}

@Composable
private fun FeedbackAddButton(backdrop: Backdrop, dark: Boolean, accent: Color, onClick: () -> Unit) {
    if (Build.VERSION.SDK_INT >= 34 && LocalVisualEffects.current.usesCouiControls) {
        Fab(
            backdrop = rememberCouiGlassBackdrop(backdrop),
            onClick = onClick, dark = dark,
            material = CouiFabDefaults.translucentMaterial(accent, dark),
        ) {
            Icon(Icons.Rounded.Add, stringResource(R.string.feedback_add), Modifier.size(24.dp), tint = Color.White)
        }
    } else {
        SleepDownFloatingAddButton(backdrop, stringResource(R.string.feedback_add), onClick, accent.copy(alpha = 0.76f),
            blurRadius = 8.dp, buttonSize = FeedbackFabSize)
    }
}

@Composable
private fun FeedbackListMessage(message: String, action: String, onAction: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick = onAction) { Text(action) }
    }
}

internal fun feedbackError(error: Exception, resources: android.content.res.Resources? = null): String =
    (error as? FeedbackRequestException)?.message
        ?: resources?.getString(R.string.feedback_service_unavailable)
        ?: "暂时无法连接反馈服务，请重试"
