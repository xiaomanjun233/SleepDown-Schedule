package com.xiaomanjun.sleepdownschedule.feature.importing
import com.xiaomanjun.sleepdownschedule.domain.importing.toIntentKey

import android.content.res.Resources
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.itos.coui.layout.CouiPageDefaults
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.domain.importing.EduAdapter
import com.xiaomanjun.sleepdownschedule.domain.importing.EduSchool
import com.xiaomanjun.sleepdownschedule.feature.importing.shiguang.ShiguangWarehouseUpdater
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassCombinedBackdrop
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassLayerBackdrop
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertDialog
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidDialogChoiceCard
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownDesignTokens
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownSecondaryPageList
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentTopPadding
import com.xiaomanjun.sleepdownschedule.ui.settings.GlassPreferenceCategory
import com.xiaomanjun.sleepdownschedule.ui.settings.LocalDetailActivityFloatingOverlayHost
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsDivider
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsGroup
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsGroupPosition
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsNavigationRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SleepDownLiquidDropdownPreference

@Composable
fun EduSchoolPickerScreen(
    state: AppState,
    backdrop: Backdrop? = null,
    warehouseGeneration: Int = 0,
    availableAdapters: List<EduAdapter>? = null,
    adapterBadge: (EduAdapter) -> String? = { null },
    listHeader: (@Composable () -> Unit)? = null,
    onRequestRefresh: (() -> Unit)? = null,
    repoSourceEnabled: Boolean = true,
    warehouseRefreshing: Boolean = false,
    warehouseRefreshError: String? = null,
    onSelect: (EduAdapter) -> Unit
) {
    val context = LocalContext.current
    var repoSourceIndex by remember(warehouseGeneration) {
        mutableIntStateOf(if (ShiguangWarehouseUpdater.isGithubSource(context)) 1 else 0)
    }
    val adapters = availableAdapters ?: remember(warehouseGeneration) {
        runCatching { ShiguangWarehouse.loadVisibleAdapters(context) }
            .getOrDefault(emptyList())
    }
    val hasRemoteSchools = remember(adapters) {
        adapters.any { !it.isAiEduImportTool() && !it.isSelfUseAdapter() }
    }
    val effectiveBadge: (EduAdapter) -> String? = remember(adapterBadge, context) {
        { adapter -> adapterBadge(adapter) ?: defaultEduAdapterBadge(adapter, context.resources) }
    }
    var adapterChoices by remember { mutableStateOf<List<EduAdapter>?>(null) }
    var query by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    val search = remember(adapters) { EduSchoolSearch(adapters) }
    val filtered = remember(search, query) { search.matches(query) }
    val showDualRepoSection = availableAdapters == null && query.isBlank()
    EduSchoolIndexedSelectScreen(
        state = state,
        backdrop = backdrop,
        adapters = filtered,
        adapterBadge = effectiveBadge,
        listHeader = listHeader,
        repoSourceIndex = repoSourceIndex.takeIf { showDualRepoSection },
        repoSourceEnabled = repoSourceEnabled,
        onRepoSourceSelected = { index ->
            if (index != repoSourceIndex) {
                val target = if (index == 1) ShiguangWarehouseUpdater.GITHUB_REPO_URL
                    else ShiguangWarehouseUpdater.GITEE_REPO_URL
                ShiguangWarehouseUpdater.setRepoUrl(context, target)
                repoSourceIndex = index
                onRequestRefresh?.invoke()
            }
        },
        showOnlineStatusRow = showDualRepoSection && !hasRemoteSchools,
        warehouseRefreshing = warehouseRefreshing,
        warehouseRefreshError = warehouseRefreshError,
        onRequestRefresh = onRequestRefresh,
        query = query,
        onQueryChange = { query = it },
        onSelect = { school ->
            val matches = adapters.filter { it.school.id == school.id }
            if (matches.size == 1) {
                onSelect(matches.single())
            } else if (matches.isNotEmpty()) {
                adapterChoices = matches
            }
        }
    )
    adapterChoices?.let { choices ->
        EduAdapterSelectionDialog(
            choices = choices,
            config = state.config,
            badgeText = effectiveBadge,
            onDismissRequest = { adapterChoices = null },
            onConfirm = { adapter ->
                adapterChoices = null
                onSelect(adapter)
            },
        )
    }
}

internal fun defaultEduAdapterBadge(adapter: EduAdapter, resources: Resources? = null): String? = when {
    adapter.isSelfUseAdapter() || adapter.isAiEduImportTool() || adapter.isGeneralEduTool() -> null
    adapter.isAiGeneratedAdapter() -> resources?.getString(R.string.import_badge_ai_generated) ?: "AI 生成"
    else -> null
}

/**
 * Original multi-adapter choice dialog shared between the dedicated Edu school picker and
 * the in-onboarding import flow (`LiquidAlertDialog` + `EduAdapterChoiceCard`).
 */
@Composable
internal fun EduAdapterSelectionDialog(
    choices: List<EduAdapter>,
    config: ScheduleConfigEntity,
    badgeText: ((EduAdapter) -> String?)? = null,
    onDismissRequest: () -> Unit,
    onConfirm: (EduAdapter) -> Unit,
) {
    if (choices.isEmpty()) return
    val resources = LocalContext.current.resources
    val resolveBadge = badgeText ?: { defaultEduAdapterBadge(it, resources) }
    var selectedAdapterKey by remember(choices) { mutableStateOf<String?>(null) }
    val selectedAdapter = choices.firstOrNull { it.toIntentKey() == selectedAdapterKey }
    LiquidAlertDialog(
        title = choices.first().school.name,
        message = "",
        actions = listOf(
            LiquidAlertAction(stringResource(R.string.action_cancel), LiquidAlertActionStyle.Cancel, onClick = onDismissRequest),
            LiquidAlertAction(
                label = stringResource(R.string.action_ok),
                style = LiquidAlertActionStyle.Primary,
                enabled = selectedAdapter != null,
                onClick = {
                    selectedAdapter?.let(onConfirm)
                },
            ),
        ),
        config = config,
        onDismissRequest = onDismissRequest,
        messageMaxHeight = SleepDownDesignTokens.CenteredDialog.SelectionContentMaxHeight,
        scrollableMessageContent = true,
        messageContent = {
            Column(modifier = Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                choices.forEach { adapter ->
                    val intentKey = adapter.toIntentKey()
                    EduAdapterChoiceCard(
                        adapter = adapter,
                        badgeText = resolveBadge(adapter),
                        selected = intentKey == selectedAdapterKey,
                        config = config,
                        onClick = { selectedAdapterKey = intentKey },
                    )
                }
            }
        },
    )
}

@Composable
private fun EduAdapterChoiceCard(
    adapter: EduAdapter,
    badgeText: String?,
    selected: Boolean,
    config: ScheduleConfigEntity,
    onClick: () -> Unit
) {
    val resources = LocalContext.current.resources
    val details = buildList {
        add(eduAdapterCategoryLabel(adapter.category, resources))
        adapter.maintainer.takeIf(String::isNotBlank)?.let { add(it) }
        adapter.description.takeIf(String::isNotBlank)?.let { add(it) }
    }.joinToString(" · ")
    LiquidDialogChoiceCard(
        title = adapter.adapterName,
        selected = selected,
        config = config,
        onClick = onClick,
        description = details,
        badgeText = badgeText
    )
}

@Composable
fun EduSchoolIndexedSelectScreen(
    state: AppState,
    backdrop: Backdrop?,
    adapters: List<EduAdapter>,
    query: String,
    onQueryChange: (String) -> Unit,
    adapterBadge: (EduAdapter) -> String? = { null },
    listHeader: (@Composable () -> Unit)? = null,
    repoSourceIndex: Int? = null,
    repoSourceEnabled: Boolean = true,
    onRepoSourceSelected: (Int) -> Unit = {},
    showOnlineStatusRow: Boolean = false,
    warehouseRefreshing: Boolean = false,
    warehouseRefreshError: String? = null,
    onRequestRefresh: (() -> Unit)? = null,
    onSelect: (EduSchool) -> Unit
) {
    val window = LocalActivity.current?.window
    DisposableEffect(window) {
        val originalSoftInputMode = window?.attributes?.softInputMode
        if (window != null && originalSoftInputMode != null) {
            // The search dock owns IME displacement, just as in EduSchoolSelectActivityHost.
            // Settings and embedded hosts must not also resize or pan their content.
            window.setSoftInputMode(
                (originalSoftInputMode and WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST.inv()) or
                    WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
            )
        }
        onDispose {
            if (window != null && originalSoftInputMode != null) {
                window.setSoftInputMode(originalSoftInputMode)
            }
        }
    }
    val listState = rememberLazyListState()
    val topPadding = detailContentTopPadding()
    val sections = remember(adapters) { eduSchoolSections(adapters) }
    val hasListHeader = listHeader != null
    val hasDualRepoSection = repoSourceIndex != null
    val sectionPositions = remember(sections, hasListHeader, hasDualRepoSection, showOnlineStatusRow) {
        buildMap {
            var index = (if (hasListHeader) 1 else 0) +
                (if (hasDualRepoSection) 2 else 0) +
                (if (showOnlineStatusRow) 1 else 0)
            sections.forEach { section ->
                section.letter?.let { put(it, index) }
                index += 1 + section.schools.size
            }
        }
    }
    val listBackdrop = rememberGlassLayerBackdrop(
        domain = GlassBackdropDomain.Content,
        providerId = "edu-school-list-content"
    )
    // Floating controls are siblings after the producer. Combining the activity underlay with the
    // list producer lets them sample the title, category labels and cards without sampling either
    // themselves or the keyboard-driven overlay host.
    val overlayBackdrop = if (backdrop != null) {
        rememberGlassCombinedBackdrop(backdrop, listBackdrop)
    } else {
        listBackdrop
    }
    val density = LocalDensity.current
    val navigationBottom = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }
    val listDockClearance = navigationBottom + EduSearchDockBottomPadding + EduSearchDockHeight + 4.dp
    val imeLift = with(density) {
        (WindowInsets.ime.getBottom(density) - WindowInsets.navigationBars.getBottom(density))
            .coerceAtLeast(0)
            .toDp()
    }
    val floatingOverlayHost = LocalDetailActivityFloatingOverlayHost.current
    val currentSearchQuery = rememberUpdatedState(query)
    val currentSearchOnChange = rememberUpdatedState(onQueryChange)
    val currentSearchBackdrop = rememberUpdatedState(overlayBackdrop)
    val currentSearchConfig = rememberUpdatedState(state.config)
    val currentSearchImeLift = rememberUpdatedState(imeLift)
    val currentRailListState = rememberUpdatedState(listState)
    val currentRailPositions = rememberUpdatedState(sectionPositions)
    val currentRailTopPadding = rememberUpdatedState(topPadding)
    val floatingSearchDock: (@Composable () -> Unit)? = if (floatingOverlayHost != null) {
        remember(floatingOverlayHost) {
            @Composable {
                EduSchoolDockViewport { bottomInset ->
                    val controlsModifier = floatingOverlayHost.controlsModifier()
                    EduSchoolSearchDock(
                        value = currentSearchQuery.value,
                        onValueChange = currentSearchOnChange.value,
                        backdrop = currentSearchBackdrop.value,
                        config = currentSearchConfig.value,
                        imeLift = currentSearchImeLift.value,
                        bottomInset = bottomInset,
                        controlsModifier = controlsModifier
                    )
                    EduSchoolFastScroller(
                        listState = currentRailListState.value,
                        sectionPositions = currentRailPositions.value,
                        dark = appUsesDarkTheme(currentSearchConfig.value),
                        topPadding = currentRailTopPadding.value,
                        bottomPadding = bottomInset + EduSearchDockBottomPadding + EduSearchDockHeight,
                        modifier = controlsModifier,
                    )
                }
            }
        }
    } else {
        null
    }
    DisposableEffect(floatingOverlayHost, floatingSearchDock) {
        val host = floatingOverlayHost
        if (host != null && floatingSearchDock != null) {
            host.content = floatingSearchDock
        }
        onDispose {
            if (host != null && host.content === floatingSearchDock) {
                host.content = null
            }
        }
    }
    val rootOverlayMounted = floatingOverlayHost != null &&
        floatingOverlayHost.content === floatingSearchDock
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val currentImeLift = rememberUpdatedState(imeLift)
    val keyboardDismissRequested = remember { mutableStateOf(false) }
    LaunchedEffect(imeLift) {
        if (imeLift <= 1.dp) {
            keyboardDismissRequested.value = false
        }
    }
    val keyboardDismissScrollConnection = remember(focusManager, keyboardController) {
        object : NestedScrollConnection {
            private fun dismissKeyboard() {
                if (!keyboardDismissRequested.value) {
                    keyboardDismissRequested.value = true
                    focusManager.clearFocus(force = true)
                    keyboardController?.hide()
                }
            }

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (
                    currentImeLift.value > 1.dp &&
                    source == NestedScrollSource.UserInput &&
                    available.y != 0f
                ) {
                    // The first drag belongs to dismissing the IME. Consume it so the list does
                    // not visibly scroll underneath the keyboard during the dismissal frame.
                    dismissKeyboard()
                    return available
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (currentImeLift.value > 1.dp) {
                    dismissKeyboard()
                    return available
                }
                return Velocity.Zero
            }
        }
    }
    // The OS IME inset is the single source of truth for the search dock's vertical motion. The
    // field must rise with the keyboard itself; the split action below derives from that same
    // inset instead of starting a second focus-driven opening animation.
    Box(Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .glassBackdropProducer(listBackdrop)
        ) {
            SleepDownSecondaryPageList(
                state = listState,
                modifier = Modifier.fillMaxSize().clipToBounds().nestedScroll(keyboardDismissScrollConnection),
                contentTopPadding = topPadding,
                contentBottomPadding = listDockClearance + CouiPageDefaults.categoryTopSpacing,
            ) {
                if (listHeader != null) {
                    item(key = "edu-school-header") { listHeader() }
                }
                if (hasDualRepoSection) {
                    item(key = "dual-repo-heading") {
                        GlassPreferenceCategory(stringResource(R.string.import_repo_section))
                    }
                    item(key = "dual-repo-group") {
                        SettingsGroup(backdrop, state.config, topSpacing = 0.dp) {
                            SleepDownLiquidDropdownPreference(
                                items = listOf("Gitee", "GitHub"),
                                selectedIndex = checkNotNull(repoSourceIndex),
                                title = stringResource(R.string.import_repo_source_title),
                                summary = stringResource(R.string.import_repo_source_summary),
                                backdrop = listBackdrop,
                                config = state.config,
                                enabled = repoSourceEnabled,
                                onSelectedIndexChange = onRepoSourceSelected
                            )
                        }
                    }
                }
                if (showOnlineStatusRow) {
                    item(key = "online-repo-status") {
                        SettingsGroup(backdrop, state.config, topSpacing = 8.dp) {
                            SettingsNavigationRow(
                                title = stringResource(
                                    if (warehouseRefreshing) R.string.import_repo_loading_title
                                    else R.string.import_repo_empty_title
                                ),
                                subtitle = if (warehouseRefreshing) {
                                    stringResource(R.string.import_repo_loading_summary)
                                } else {
                                    warehouseRefreshError ?: stringResource(R.string.import_repo_empty_summary)
                                },
                                onClick = {
                                    if (!warehouseRefreshing) onRequestRefresh?.invoke()
                                }
                            )
                        }
                    }
                }
                if (adapters.isEmpty()) {
                    item { Text(stringResource(R.string.import_no_school_adapters), color = MaterialTheme.colorScheme.error) }
                } else {
                    sections.forEach { section ->
                        item(key = "school-heading-${section.key}") {
                            GlassPreferenceCategory(localizedEduSectionTitle(section))
                        }
                        // Each row has its own bounded hit target even in a tall letter section.
                        itemsIndexed(section.schools, key = { _, group -> "school-${section.key}-${group.school.id}" }) { index, group ->
                            val position = when {
                                section.schools.size == 1 -> SettingsGroupPosition.Whole
                                index == 0 -> SettingsGroupPosition.First
                                index == section.schools.lastIndex -> SettingsGroupPosition.Last
                                else -> SettingsGroupPosition.Middle
                            }
                            val schoolBadge = when {
                                section.local -> stringResource(R.string.import_badge_local)
                                group.adapters.isNotEmpty() && group.adapters.all(EduAdapter::isAiGeneratedAdapter) -> stringResource(R.string.import_badge_ai_generated)
                                group.adapters.any(EduAdapter::isAiGeneratedAdapter) -> stringResource(R.string.import_badge_contains_ai)
                                else -> group.adapters.firstNotNullOfOrNull(adapterBadge)
                            }
                            SettingsGroup(backdrop, state.config, topSpacing = 0.dp, position = position) {
                                SettingsNavigationRow(
                                    title = group.school.name,
                                    subtitle = group.adapters.joinToString(" / ") { it.adapterName },
                                    badgeText = schoolBadge,
                                    onClick = { onSelect(group.school) }
                                )
                                if (index < section.schools.lastIndex) SettingsDivider()
                            }
                        }
                    }
                }
            }
        }
        // In the detail scaffold this dock is mounted by the root-level sibling host below the
        // root overlay Scaffold. The fallback keeps previews/other callers usable before that host exists.
        if (!rootOverlayMounted) {
            EduSchoolDockViewport { bottomInset ->
                EduSchoolSearchDock(
                    value = query,
                    onValueChange = onQueryChange,
                    backdrop = overlayBackdrop,
                    config = state.config,
                    imeLift = imeLift,
                    bottomInset = bottomInset
                )
                EduSchoolFastScroller(
                    listState = listState,
                    sectionPositions = sectionPositions,
                    dark = appUsesDarkTheme(state.config),
                    topPadding = topPadding,
                    bottomPadding = bottomInset + EduSearchDockBottomPadding + EduSearchDockHeight,
                )
            }
        }
    }
}

@Composable
private fun localizedEduSectionTitle(section: EduSchoolSection): String = when (section.key) {
    "ai-edu" -> stringResource(R.string.import_section_ai_edu)
    "general-edu" -> stringResource(R.string.import_section_tools)
    "local-edu" -> stringResource(R.string.import_section_local)
    else -> section.title
}

private fun eduAdapterCategoryLabel(category: String, resources: Resources): String = when (category.uppercase()) {
    "BACHELOR_AND_ASSOCIATE" -> resources.getString(R.string.import_cat_bachelor)
    "POSTGRADUATE" -> resources.getString(R.string.import_cat_postgrad)
    "GENERAL_TOOL" -> resources.getString(R.string.import_cat_general)
    else -> category.ifBlank { resources.getString(R.string.import_cat_unspecified) }
}
