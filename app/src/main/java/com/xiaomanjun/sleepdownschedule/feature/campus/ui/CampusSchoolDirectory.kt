package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.icons.CouiIcons
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.shape.CouiShape
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.CouiTheme
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.ui.controls.AlphabetFastScroller
import com.xiaomanjun.sleepdownschedule.ui.interaction.SleepDownLazyColumn
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusPackSummary
import com.xiaomanjun.sleepdownschedule.domain.importing.EduAdapter
import com.xiaomanjun.sleepdownschedule.ui.settings.GlassPreferenceCategory
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsDivider
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsGroup
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsGroupPosition
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsNavigationRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SleepDownLiquidDropdownPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CampusSchoolDirectory(
    state: CampusAccountState,
    pagerState: PagerState,
    adaptedListState: LazyListState,
    otherListState: LazyListState,
    config: ScheduleConfigEntity?,
    backdrop: Backdrop?,
    panelBackdrop: Backdrop?,
    embeddedInSettings: Boolean,
    settingsDark: Boolean,
    onOtherSchool: (EduAdapter) -> Unit,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val cache = state.directory
    val catalogueLoaded = cache != null
    val allPacks = cache?.entries.orEmpty()
    val githubPreferred = cache?.githubPreferred == true
    val refreshingCatalogue = state.refreshing
    val bannerText = state.notice?.text
    val bannerIsError = state.notice?.error == true
    val bannerIsSuccess = state.notice?.error == false
    val searchQuery = state.searchQuery
    val adaptedFilter = state.adaptedFilter
    val showAdaptedSchools = adaptedFilter != AdaptedFilterMode.Tools
    val showGeneralTools = adaptedFilter != AdaptedFilterMode.Schools
    val index = state.schoolIndex
    val indexing = index == null
    val loginAdaptersLoaded = index?.adaptersLoaded == true
    var results by remember { mutableStateOf(SchoolSearchResults()) }
    LaunchedEffect(index, searchQuery) {
        if (index != null) results = withContext(Dispatchers.Default) { index.search(searchQuery) }
    }
    val (schoolSections, filteredTools, otherSchoolSections) = results
    val isSearching = searchQuery.isNotBlank()
    val showToolsSection = showGeneralTools && filteredTools.isNotEmpty()
    val showSchoolsSection = showAdaptedSchools && schoolSections.isNotEmpty()
    val adaptedHeaderCount = remember(
        isSearching,
        bannerText != null,
        showGeneralTools,
        filteredTools.size,
        allPacks.isEmpty(),
    ) {
        var count = 0
        if (!isSearching) {
            if (bannerText != null) count += 1
            count += 1 // repo source card
        }
        if (allPacks.isNotEmpty() && showToolsSection) {
            count += 1 + filteredTools.size
        }
        count
    }
    val schoolSectionPositions = remember(schoolSections, adaptedHeaderCount, showSchoolsSection) {
        if (!showSchoolsSection) emptyMap()
        else buildMap {
            var cursor = adaptedHeaderCount
            schoolSections.forEach { section ->
                put(section.letter, cursor)
                cursor += 1 + section.packs.size
            }
        }
    }
    val otherSectionPositions = remember(otherSchoolSections, isSearching) {
        buildMap {
            var cursor = if (isSearching) 0 else 1
            otherSchoolSections.forEach { section ->
                put(section.letter, cursor)
                cursor += 1 + section.entries.size
            }
        }
    }

    CampusRawPageScaffold(
        title = stringResource(R.string.campus_service_school),
        onBack = onBack,
        backdrop = backdrop,
        panelBackdrop = panelBackdrop,
        embeddedInSettings = embeddedInSettings,
        settingsDark = settingsDark,
        actions = { topBarBackdrop ->
            CampusTopBarActionIcon(
                painter = painterResource(R.drawable.ic_refresh),
                contentDescription = stringResource(R.string.campus_shell_refresh_catalogue),
                loading = refreshingCatalogue,
                backdrop = topBarBackdrop,
                onClick = { state.refreshCatalogue() },
            )
        },
        topBarExtra = { extraBackdrop, extraCouiBackdrop ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CampusCouiSegmented(
                    labels = listOf(
                        stringResource(R.string.campus_tab_adapted_short),
                        stringResource(R.string.campus_tab_other_schools),
                    ),
                    selectedIndex = pagerState.currentPage,
                    onSelected = { idx ->
                        scope.launch { pagerState.animateScrollToPage(idx) }
                    },
                    small = false,
                    backdrop = extraBackdrop,
                    couiBackdropOverride = extraCouiBackdrop,
                    modifier = Modifier
                        .then(if (embeddedInSettings) Modifier.widthIn(max = CampusControlTokens.MaxContentWidth) else Modifier)
                        .padding(horizontal = CouiPageDefaults.horizontalMargin, vertical = 6.dp),
                )
                if (pagerState.currentPage == 0) {
                    CampusDirectoryFilters(adaptedFilter, { state.adaptedFilter = it }, embeddedInSettings, extraCouiBackdrop)
                }
            }
        },
        floatingBottom = { bottomBackdrop ->
            CampusFloatingSearchBar(
                value = searchQuery,
                onValueChange = { state.searchQuery = it },
                placeholder = stringResource(R.string.campus_search_pack_hint),
                backdrop = bottomBackdrop,
            )
        },
    ) { padding, dockClearance ->
        val sideInset = LocalCampusSecondaryHorizontalInset.current
        val pageContainerModifier = if (!embeddedInSettings && sideInset > 0.dp) {
            Modifier.fillMaxSize()
        } else {
            Modifier
                .widthIn(max = CampusControlTokens.MaxContentWidth)
                .fillMaxSize()
        }
        val listTopPad = padding.calculateTopPadding() + 6.dp
        val listBottomPad = padding.calculateBottomPadding() + 24.dp + dockClearance
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 0,
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter,
            ) {
                if (page == 0) {
                    Box(
                        modifier = pageContainerModifier,
                    ) {
                        SleepDownLazyColumn(
                            state = adaptedListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = sideInset,
                                end = sideInset,
                                top = listTopPad,
                                bottom = listBottomPad,
                            ),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            addTopManagementItems(
                                isSearching = isSearching,
                                bannerText = bannerText,
                                bannerIsError = bannerIsError,
                                bannerIsSuccess = bannerIsSuccess,
                                backdrop = backdrop,
                                config = config,
                                githubPreferred = githubPreferred,
                                repoEnabled = catalogueLoaded && !refreshingCatalogue,
                                onSourceChanged = { github ->
                                    if (github != githubPreferred) state.refreshCatalogue(github = github)
                                },
                            )

                            if (!catalogueLoaded || (indexing && allPacks.isNotEmpty())) {
                                item(key = "adapted-loading") {
                                    CampusCouiEmptyGroup(
                                        message = stringResource(R.string.campus_other_schools_loading),
                                        backdrop = backdrop,
                                    )
                                }
                            } else if (allPacks.isEmpty()) {
                                item(key = "adapted-empty-cat") {
                                    CampusCouiEmptyGroup(
                                        message = stringResource(R.string.campus_catalogue_empty_hint),
                                        backdrop = backdrop,
                                        actionText = stringResource(
                                            if (refreshingCatalogue) R.string.campus_shell_refreshing
                                            else R.string.campus_shell_refresh_catalogue
                                        ),
                                        onAction = { state.refreshCatalogue() },
                                    )
                                }
                            } else if (!showToolsSection && !showSchoolsSection) {
                                item(key = "adapted-empty-search") {
                                    CampusCouiEmptyGroup(
                                        message = stringResource(R.string.campus_search_empty_hint),
                                        backdrop = backdrop,
                                    )
                                }
                            } else {
                                if (showToolsSection) {
                                    item(key = "tools-header") {
                                        Text(
                                            text = stringResource(R.string.campus_tab_general_tools),
                                            color = CouiTheme.colorScheme.onSurfaceVariant,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 26.dp, top = 6.dp, end = 26.dp)
                                                .semantics { heading() },
                                        )
                                    }
                                    items(
                                        filteredTools,
                                        key = { "tool-${it.summary.id}" },
                                        contentType = { "packCard" },
                                    ) { entry ->
                                        CampusSinglePackCard(
                                            summary = entry.summary,
                                            displayName = entry.displayName,
                                            backdrop = backdrop,
                                            onAction = { state.selectSchool(entry.summary) },
                                            modifier = Modifier.padding(horizontal = CouiPageDefaults.horizontalMargin),
                                        )
                                    }
                                }
                                if (showSchoolsSection) {
                                    schoolSections.forEach { section ->
                                        item(key = "letter-${section.letter}", contentType = "sectionHeader") {
                                            Text(
                                                text = section.letter,
                                                color = CouiTheme.colorScheme.onSurfaceVariant,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = 26.dp, top = 6.dp, end = 26.dp)
                                                    .semantics { heading() },
                                            )
                                        }
                                        items(
                                            section.packs,
                                            key = { "school-${it.summary.id}" },
                                            contentType = { "packCard" },
                                        ) { entry ->
                                            CampusSinglePackCard(
                                                summary = entry.summary,
                                                displayName = entry.displayName,
                                                backdrop = backdrop,
                                                onAction = { state.selectSchool(entry.summary) },
                                                modifier = Modifier.padding(horizontal = CouiPageDefaults.horizontalMargin),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (schoolSectionPositions.size >= 2) {
                            val scrollerBackdrop = LocalCampusButtonBackdrop.current ?: backdrop
                            AlphabetFastScroller(
                                listState = adaptedListState,
                                sectionPositions = schoolSectionPositions,
                                dark = if (embeddedInSettings) CouiTheme.isDark else true,
                                topPadding = listTopPad,
                                bottomPadding = listBottomPad,
                                modifier = Modifier.padding(horizontal = sideInset),
                                minItemCount = 8,
                                fastScrollDescription = stringResource(R.string.campus_fast_scroll_desc),
                                inkOverride = if (embeddedInSettings) Color.Unspecified else CampusControlTokens.TextPrimary,
                                thumbSurface = if (embeddedInSettings) null else { surfMod, corner, content ->
                                    CampusControlCardSurface(
                                        backdrop = scrollerBackdrop,
                                        preblurred = LocalCampusCardPreblurred.current,
                                        highlighted = false,
                                        dialogCard = false,
                                        dark = true,
                                        cornerRadius = corner,
                                        cornerWeight = 2f,
                                        interactiveSpotlight = false,
                                        modifier = surfMod,
                                    ) { content() }
                                },
                            )
                        }
                    }
                } else {
                    // Right tab: Other schools using Edu Import's grouped list layout.
                    val otherDialogConfig = config ?: defaultConfig()
                    Box(
                        modifier = pageContainerModifier,
                    ) {
                        SleepDownLazyColumn(
                            state = otherListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = sideInset,
                                end = sideInset,
                                top = listTopPad,
                                bottom = listBottomPad,
                            ),
                            verticalArrangement = Arrangement.spacedBy(0.dp),
                        ) {
                            if (!isSearching) {
                                item(key = "other-notice") {
                                    CampusCouiNoticeGroup(
                                        text = stringResource(R.string.campus_other_schools_notice),
                                        backdrop = backdrop,
                                    )
                                }
                            }
                            if (!catalogueLoaded || !loginAdaptersLoaded || refreshingCatalogue) {
                                item(key = "other-loading") {
                                    CampusCouiEmptyGroup(
                                        message = stringResource(R.string.campus_other_schools_loading),
                                        backdrop = backdrop,
                                    )
                                }
                            } else if (cache?.hasCatalogue != true) {
                                item(key = "other-no-catalogue") {
                                    CampusCouiEmptyGroup(
                                        message = bannerText ?: stringResource(R.string.campus_catalogue_empty_hint),
                                        backdrop = backdrop,
                                        actionText = stringResource(R.string.campus_shell_refresh_catalogue),
                                        onAction = { state.refreshCatalogue() },
                                    )
                                }
                            } else if (otherSchoolSections.isEmpty()) {
                                item(key = "other-empty") {
                                    CampusCouiEmptyGroup(
                                        message = stringResource(
                                            if (isSearching) R.string.campus_search_empty_hint
                                            else R.string.campus_other_schools_empty
                                        ),
                                        backdrop = backdrop,
                                    )
                                }
                            } else if (embeddedInSettings) {
                                otherSchoolSections.forEach { section ->
                                    item(key = "other-letter-${section.letter}") {
                                        GlassPreferenceCategory(section.letter)
                                    }
                                    itemsIndexed(section.entries, key = { _, e -> "other-${e.adapter.school.id}" }) { index, entry ->
                                        val position = when {
                                            section.entries.size == 1 -> SettingsGroupPosition.Whole
                                            index == 0 -> SettingsGroupPosition.First
                                            index == section.entries.lastIndex -> SettingsGroupPosition.Last
                                            else -> SettingsGroupPosition.Middle
                                        }
                                        SettingsGroup(
                                            backdrop = backdrop,
                                            config = otherDialogConfig,
                                            topSpacing = 0.dp,
                                            position = position,
                                        ) {
                                            SettingsNavigationRow(
                                                title = entry.displayName,
                                                subtitle = entry.adapter.adapterName,
                                                onClick = {
                                                    onOtherSchool(entry.adapter)
                                                },
                                            )
                                            if (index < section.entries.lastIndex) SettingsDivider()
                                        }
                                    }
                                }
                            } else {
                                otherSchoolSections.forEach { section ->
                                    item(key = "other-letter-${section.letter}", contentType = "sectionHeader") {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = CouiPageDefaults.categoryTopSpacing)
                                                .padding(horizontal = 32.dp, vertical = 8.dp)
                                                .heightIn(min = 16.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            CouiText(
                                                text = section.letter,
                                                kind = CouiTextKind.GroupTitle,
                                                color = CouiTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.weight(1f).semantics { heading() },
                                                textAlign = TextAlign.Start,
                                            )
                                        }
                                    }
                                    itemsIndexed(
                                        section.entries,
                                        key = { _, e -> "other-${e.adapter.school.id}" },
                                        contentType = { _, _ -> "otherSchoolRow" },
                                    ) { index, entry ->
                                        val position = when {
                                            section.entries.size == 1 -> CampusRowGroupPosition.Whole
                                            index == 0 -> CampusRowGroupPosition.First
                                            index == section.entries.lastIndex -> CampusRowGroupPosition.Last
                                            else -> CampusRowGroupPosition.Middle
                                        }
                                        CampusAdaptiveSurface(
                                            backdrop = backdrop,
                                            cornerRadius = CampusControlTokens.GroupCornerRadius,
                                            cornerWeight = CampusControlTokens.GroupCornerWeight,
                                            groupPosition = position,
                                            groupIndex = index,
                                            groupCount = section.entries.size,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = CouiPageDefaults.horizontalMargin),
                                        ) {
                                            Column(modifier = Modifier.fillMaxWidth()) {
                                                CampusCouiItem(
                                                    title = entry.displayName,
                                                    summary = entry.adapter.adapterName,
                                                    trailing = {
                                                        Icon(
                                                            imageVector = CouiIcons.Next,
                                                            contentDescription = null,
                                                            tint = CouiTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.size(width = 12.dp, height = 24.dp),
                                                        )
                                                    },
                                                    onClick = {
                                                        onOtherSchool(entry.adapter)
                                                    },
                                                )
                                                if (index < section.entries.lastIndex) CampusCouiDivider()
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (otherSectionPositions.size >= 2) {
                            val scrollerBackdrop = LocalCampusButtonBackdrop.current ?: backdrop
                            AlphabetFastScroller(
                                listState = otherListState,
                                sectionPositions = otherSectionPositions,
                                dark = if (embeddedInSettings) CouiTheme.isDark else true,
                                topPadding = listTopPad,
                                bottomPadding = listBottomPad,
                                modifier = Modifier.padding(horizontal = sideInset),
                                minItemCount = 8,
                                fastScrollDescription = stringResource(R.string.campus_fast_scroll_desc),
                                inkOverride = if (embeddedInSettings) Color.Unspecified else CampusControlTokens.TextPrimary,
                                thumbSurface = if (embeddedInSettings) null else { surfMod, corner, content ->
                                    CampusControlCardSurface(
                                        backdrop = scrollerBackdrop,
                                        preblurred = LocalCampusCardPreblurred.current,
                                        highlighted = false,
                                        dialogCard = false,
                                        dark = true,
                                        cornerRadius = corner,
                                        cornerWeight = 2f,
                                        interactiveSpotlight = false,
                                        modifier = surfMod,
                                    ) { content() }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun LazyListScope.addTopManagementItems(
    isSearching: Boolean,
    bannerText: String?,
    bannerIsError: Boolean,
    bannerIsSuccess: Boolean,
    backdrop: Backdrop?,
    config: com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity?,
    githubPreferred: Boolean,
    repoEnabled: Boolean,
    onSourceChanged: (Boolean) -> Unit,
) {
    if (isSearching) return
    bannerText?.let { msg ->
        item(key = "banner-top") {
            CampusCouiNoticeGroup(
                text = msg,
                backdrop = backdrop,
                isError = bannerIsError,
                isSuccess = bannerIsSuccess,
            )
        }
    }
    item(key = "repo-top") {
        val embedded = LocalCampusEmbeddedSettings.current
        CampusCouiGroup(
            backdrop = backdrop,
            title = stringResource(R.string.import_repo_section),
            topSpacing = 6.dp,
        ) {
            if (embedded && config != null) {
                SleepDownLiquidDropdownPreference(
                    items = listOf("Gitee", "GitHub"),
                    selectedIndex = if (githubPreferred) 1 else 0,
                    title = stringResource(R.string.import_repo_source_title),
                    summary = stringResource(R.string.import_repo_source_summary),
                    backdrop = backdrop,
                    config = config,
                    enabled = repoEnabled,
                    onSelectedIndexChange = { idx -> onSourceChanged(idx == 1) },
                )
            } else {
                CampusCouiDropdownItem(
                    title = stringResource(R.string.import_repo_source_title),
                    summary = stringResource(R.string.import_repo_source_summary),
                    items = listOf("Gitee", "GitHub"),
                    selectedIndex = if (githubPreferred) 1 else 0,
                    enabled = repoEnabled,
                    backdrop = backdrop,
                    config = config,
                    onSelectedIndexChange = { idx -> onSourceChanged(idx == 1) },
                )
            }
        }
    }
}

/**
 * Shared card surface helper: uses normal Settings `container` color when embedded in Settings, or
 * the exact untinted Campus Life home card material (`dialogCard = false, dark = true`) otherwise.
 */
@Composable
private fun CampusAdaptiveSurface(
    backdrop: Backdrop?,
    cornerRadius: Dp,
    cornerWeight: Float,
    modifier: Modifier = Modifier,
    groupPosition: CampusRowGroupPosition = CampusRowGroupPosition.Whole,
    groupIndex: Int = 0,
    groupCount: Int = 1,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
    if (LocalCampusEmbeddedSettings.current) {
        Box(
            modifier = modifier
                .clip(CouiShape(cornerRadius, cornerWeight))
                .background(CouiTheme.colorScheme.container),
            content = content,
        )
    } else {
        CampusControlCardSurface(
            backdrop = backdrop,
            preblurred = LocalCampusCardPreblurred.current,
            dialogCard = false,
            dark = true,
            cornerRadius = cornerRadius,
            cornerWeight = cornerWeight,
            interactiveSpotlight = false,
            groupPosition = groupPosition,
            groupIndex = groupIndex,
            groupCount = groupCount,
            modifier = modifier,
            content = content,
        )
    }
}

/** One individual smooth G2 card per school or tool pack with a clean trailing arrow. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CampusSinglePackCard(
    summary: CampusPackSummary,
    displayName: String,
    backdrop: Backdrop?,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CouiTheme.colorScheme
    CampusAdaptiveSurface(
        backdrop = backdrop,
        cornerRadius = CampusControlTokens.GroupCornerRadius,
        cornerWeight = CampusControlTokens.GroupCornerWeight,
        modifier = modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onAction),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = displayName,
                        color = colors.onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = summary.description.resolve().ifBlank { summary.id },
                        color = colors.onSurfaceVariant,
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 16.sp,
                    )
                }
                Icon(
                    imageVector = CouiIcons.Next,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(width = 12.dp, height = 24.dp),
                )
            }
            if (summary.capabilities.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    for (cap in summary.capabilities) {
                        CampusCouiBadge(
                            label = cap.title.resolve().ifBlank { cap.id },
                            tint = CampusControlTokens.accentSchool(CouiTheme.isDark),
                        )
                    }
                }
            }
        }
    }
}
