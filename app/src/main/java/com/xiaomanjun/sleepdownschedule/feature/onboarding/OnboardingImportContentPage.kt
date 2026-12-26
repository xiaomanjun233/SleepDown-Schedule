package com.xiaomanjun.sleepdownschedule.feature.onboarding

import com.xiaomanjun.sleepdownschedule.core.locale.weekdayName
import com.xiaomanjun.sleepdownschedule.R
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.icons.CouiIcons
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider as CouiDivider
import com.itos.coui.layout.Group as CouiGroup
import com.itos.coui.layout.Item as CouiItem
import com.itos.coui.search.SearchBar
import com.itos.coui.search.rememberCouiSearchBarState
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.text.rememberCouiTextStyle
import com.xiaomanjun.sleepdownschedule.ui.controls.CouiFormTabs
import com.xiaomanjun.sleepdownschedule.feature.importing.EduAdapter
import com.xiaomanjun.sleepdownschedule.feature.importing.EduAdapterSelectionDialog
import com.xiaomanjun.sleepdownschedule.feature.importing.InlineRegularImportHostState
import com.xiaomanjun.sleepdownschedule.feature.importing.NormalizedAiManualImportScreen
import com.xiaomanjun.sleepdownschedule.feature.importing.ShiguangWarehouse
import com.xiaomanjun.sleepdownschedule.feature.importing.shiguang.ShiguangWarehouseUpdater
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.ImportDraft
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal data class OnboardingImportFooterState(
    val label: String,
    val enabled: Boolean = true,
    val onClick: () -> Unit = {},
)

/**
 * Redesigned ColorOS 17 onboarding step for importing the user's first timetable inside
 * `OnboardingStepScaffold` without leaving onboarding chrome:
 * supports token/text/file/AI import and searchable university Edu import using pure COUI cards.
 */
@Composable
internal fun OnboardingImportContentPage(
    title: String,
    reducedMotion: Boolean,
    searchBackdrop: CouiBackdrop? = null,
    state: AppState,
    hasExistingCourses: Boolean,
    onCommitImportDraft: (
        draft: ImportDraft,
        createNew: Boolean,
        onFailure: (Throwable) -> Unit,
        onSuccess: (Int) -> Unit,
    ) -> Unit,
    onLaunchEduAdapter: (EduAdapter) -> Unit,
    onFinished: () -> Unit,
    onFooterStateChanged: (OnboardingImportFooterState) -> Unit,
    onHeaderCollapseChanged: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalContext.current.resources
    val context = LocalContext.current
    val pageColors = onboardingCouiPageColors()
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var parsedDraft by remember { mutableStateOf<ImportDraft?>(null) }
    var createNewSchedule by rememberSaveable(state.schedules.size, hasExistingCourses) {
        mutableStateOf(state.schedules.isNotEmpty() && hasExistingCourses)
    }
    var submitting by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }

    var schoolQuery by rememberSaveable { mutableStateOf("") }
    var warehouseGeneration by remember { mutableIntStateOf(0) }
    var warehouseRefreshing by remember { mutableStateOf(false) }
    var warehouseStatus by remember { mutableStateOf<String?>(null) }
    var adapterChoices by remember { mutableStateOf<List<EduAdapter>?>(null) }

    val adapters = remember(warehouseGeneration) {
        runCatching { ShiguangWarehouse.loadVisibleAdapters(context) }.getOrDefault(emptyList())
    }
    val groupedSchools = remember(adapters, schoolQuery) {
        val keyword = schoolQuery.trim()
        adapters
            .groupBy { it.school.id }
            .values
            .map { group ->
                group.sortedWith(compareBy<EduAdapter> { it.source.ordinal }.thenBy { it.adapterName })
            }
            .filter { group ->
                val school = group.first().school
                keyword.isBlank() ||
                    school.name.contains(keyword, ignoreCase = true) ||
                    school.initial.contains(keyword, ignoreCase = true) ||
                    group.any { it.adapterName.contains(keyword, ignoreCase = true) }
            }
            .sortedWith(compareBy<List<EduAdapter>> { it.first().school.initial.ifBlank { "#" } }.thenBy { it.first().school.name })
    }

    fun refreshWarehouse(manual: Boolean) {
        if (warehouseRefreshing) return
        warehouseRefreshing = true
        warehouseStatus = strings.getString(R.string.guide_updating_schools)
        scope.launch {
            try {
                val result = if (manual) ShiguangWarehouseUpdater.refresh(context)
                else ShiguangWarehouseUpdater.refreshIfStale(context)
                if (result != null && (result.changed || result.adapterCount > 0)) warehouseGeneration += 1
                warehouseStatus = if (manual) {
                    if (result?.changed == true) strings.getString(R.string.guide_updated)
                    else strings.getString(R.string.guide_up_to_date)
                } else null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (err: Exception) {
                warehouseStatus = strings.getString(
                    R.string.guide_update_error,
                    err.message ?: strings.getString(R.string.guide_network_error)
                )
            } finally {
                warehouseRefreshing = false
            }
        }
    }

    LaunchedEffect(selectedTab) {
        if (selectedTab == 1 && ShiguangWarehouseUpdater.isRefreshStale(context)) {
            refreshWarehouse(manual = false)
        }
    }

    var regularFooter by remember { mutableStateOf(OnboardingImportFooterState(strings.getString(R.string.guide_choose_file))) }
    val latestOnFinished by rememberUpdatedState(onFinished)
    val latestOnCommit by rememberUpdatedState(onCommitImportDraft)

    val activeFooter = when {
        selectedTab == 0 && parsedDraft != null -> {
            val draft = parsedDraft!!
            OnboardingImportFooterState(
                label = if (submitting) strings.getString(R.string.guide_importing) else strings.getString(R.string.guide_confirm_import),
                enabled = !submitting,
                onClick = {
                    if (!submitting) {
                        submitting = true
                        saveError = null
                        latestOnCommit(
                            draft,
                            createNewSchedule,
                            { err ->
                                submitting = false
                                saveError = err.message ?: strings.getString(R.string.guide_save_failed)
                            },
                            {
                                submitting = false
                                parsedDraft = null
                                latestOnFinished()
                            },
                        )
                    }
                },
            )
        }
        selectedTab == 0 -> regularFooter
        hasExistingCourses -> OnboardingImportFooterState(
            label = strings.getString(R.string.guide_finish),
            enabled = true,
            onClick = latestOnFinished,
        )
        else -> OnboardingImportFooterState(
            label = if (warehouseRefreshing) strings.getString(R.string.guide_updating) else strings.getString(R.string.guide_update_list),
            enabled = !warehouseRefreshing,
            onClick = { refreshWarehouse(manual = true) },
        )
    }

    SideEffect { onFooterStateChanged(activeFooter) }

    OnboardingScrollableStepPage(
        step = OnboardingStep.ImportContent,
        title = title,
        reducedMotion = reducedMotion,
        onHeaderCollapseChanged = onHeaderCollapseChanged,
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CouiPageDefaults.horizontalMargin, vertical = 4.dp),
        ) {
            CouiFormTabs(
                labels = listOf(strings.getString(R.string.guide_codes_files), strings.getString(R.string.guide_edu_portal)),
                selectedIndex = selectedTab,
                onSelected = { idx ->
                    if (idx != selectedTab && !submitting) {
                        focusManager.clearFocus(force = true)
                        keyboard?.hide()
                        selectedTab = idx
                    }
                },
                dark = false,
                enabled = !submitting,
            )
        }

        if (selectedTab == 0) {
            val form: @Composable (InlineRegularImportHostState) -> Unit = { host ->
                    val nextFooter = when {
                        host.resolving -> OnboardingImportFooterState(strings.getString(R.string.guide_recognizing), false) {}
                        host.text.isNotBlank() -> OnboardingImportFooterState(strings.getString(R.string.guide_preview), host.enabled, host.onParse)
                        hasExistingCourses -> OnboardingImportFooterState(strings.getString(R.string.guide_finish), true, latestOnFinished)
                        else -> OnboardingImportFooterState(strings.getString(R.string.guide_choose_file), host.enabled, host.onUpload)
                    }
                    SideEffect {
                        if (parsedDraft == null && selectedTab == 0) {
                            regularFooter = nextFooter
                        }
                    }

                    val draft = parsedDraft
                    if (draft == null) {
                        OnboardingRegularImportInputSection(
                            host = host,
                            context = context,
                        )
                    } else {
                        OnboardingRegularImportPreviewSection(
                            draft = draft,
                            hasSchedules = state.schedules.isNotEmpty(),
                            createNewSchedule = createNewSchedule,
                            submitting = submitting,
                            saveError = saveError,
                            onCreateNewScheduleChange = { createNewSchedule = it },
                            onResetDraft = {
                                parsedDraft = null
                                saveError = null
                            },
                        )
                    }
            }
            NormalizedAiManualImportScreen(
                state = state,
                backdrop = null,
                onCancel = {},
                inlinePreview = { _ -> },
                inlineHasPreview = parsedDraft != null,
                inlineSubmitting = submitting,
                onInlineTextChange = {
                    parsedDraft = null
                    saveError = null
                },
                onParsed = { draft ->
                    parsedDraft = draft
                    saveError = null
                },
                inlineFormOverride = form,
            )
        } else {
            val shownSchools = remember(groupedSchools) { groupedSchools.take(16) }
            val schoolFooter = when {
                groupedSchools.isEmpty() -> strings.getString(R.string.guide_no_school)
                groupedSchools.size > shownSchools.size -> strings.getString(R.string.guide_top_schools, shownSchools.size, groupedSchools.size)
                else -> strings.getString(R.string.guide_schools, groupedSchools.size)
            }
            var searchExpanded by rememberSaveable { mutableStateOf(false) }
            val searchBarState = rememberCouiSearchBarState(searchExpanded)
            val resolvedBackdrop = searchBackdrop ?: rememberCouiBackdrop(diagnosticName = "onboarding-edu-search-fallback")
            BackHandler(searchExpanded) {
                searchExpanded = false
                focusManager.clearFocus(force = true)
                keyboard?.hide()
            }
            SearchBar(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                state = searchBarState,
                query = schoolQuery,
                onQueryChange = { schoolQuery = it },
                onExpandedChange = { expandedNow ->
                    searchExpanded = expandedNow
                    if (!expandedNow) {
                        focusManager.clearFocus(force = true)
                        keyboard?.hide()
                    }
                },
                placeholder = strings.getString(R.string.guide_search_hint),
                cancelText = if (schoolQuery.isBlank()) strings.getString(R.string.action_cancel) else strings.getString(R.string.guide_search),
                clearDescription = strings.getString(R.string.guide_clear_search),
                dark = false,
                backdrop = resolvedBackdrop,
                requestInputFocus = true,
                onSearch = {
                    focusManager.clearFocus(force = true)
                    keyboard?.hide()
                },
                onAction = {
                    if (schoolQuery.isBlank()) {
                        searchExpanded = false
                    } else {
                        focusManager.clearFocus(force = true)
                        keyboard?.hide()
                    }
                },
            )
            CouiGroup(
                title = strings.getString(R.string.guide_search_schools),
                footer = schoolFooter,
                colors = pageColors,
                shape = OnboardingTokens.CardShape,
                topSpacing = 12.dp,
            ) {
                if (shownSchools.isEmpty()) {
                    CouiItem(
                        title = {
                            CouiText(
                                text = strings.getString(R.string.guide_no_matches),
                                kind = CouiTextKind.ItemTitle,
                                color = pageColors.title,
                            )
                        },
                        summary = {
                            CouiText(
                                text = strings.getString(R.string.guide_try_name),
                                kind = CouiTextKind.ItemSummary,
                                color = pageColors.summary,
                            )
                        },
                        enabled = false,
                        dark = false,
                        contentPadding = PaddingValues(horizontal = CouiPageDefaults.rowPadding, vertical = 13.dp),
                    )
                }
                shownSchools.forEachIndexed { index, group ->
                    val school = group.first().school
                    if (index > 0) CouiDivider(color = pageColors.divider)
                    CouiItem(
                        title = {
                            CouiText(
                                text = school.name,
                                kind = CouiTextKind.ItemTitle,
                                color = pageColors.title,
                            )
                        },
                        summary = {
                            CouiText(
                                text = if (group.size == 1) group.first().adapterName else strings.getString(R.string.guide_adapters, group.size),
                                kind = CouiTextKind.ItemSummary,
                                color = pageColors.summary,
                            )
                        },
                        trailing = {
                            Icon(
                                imageVector = CouiIcons.Next,
                                contentDescription = null,
                                tint = pageColors.summary.copy(alpha = 0.65f),
                                modifier = Modifier.size(width = 11.dp, height = 20.dp),
                            )
                        },
                        onClick = {
                            focusManager.clearFocus(force = true)
                            keyboard?.hide()
                            if (group.size == 1) onLaunchEduAdapter(group.single())
                            else adapterChoices = group
                        },
                        dark = false,
                        contentPadding = PaddingValues(horizontal = CouiPageDefaults.rowPadding, vertical = 13.dp),
                    )
                }
            }

            CouiGroup(
                title = strings.getString(R.string.guide_adapter_source),
                colors = pageColors,
                shape = OnboardingTokens.CardShape,
            ) {
                CouiItem(
                    title = {
                        CouiText(
                            text = strings.getString(R.string.guide_update_schools),
                            kind = CouiTextKind.ItemTitle,
                            color = pageColors.title,
                        )
                    },
                    summary = {
                        CouiText(
                            text = warehouseStatus ?: strings.getString(R.string.guide_adapter_count, adapters.size),
                            kind = CouiTextKind.ItemSummary,
                            color = pageColors.summary,
                        )
                    },
                    trailing = {
                        Icon(
                            imageVector = CouiIcons.Next,
                            contentDescription = null,
                            tint = pageColors.summary.copy(alpha = 0.65f),
                            modifier = Modifier.size(width = 11.dp, height = 20.dp),
                        )
                    },
                    enabled = !warehouseRefreshing,
                    onClick = { refreshWarehouse(manual = true) },
                    dark = false,
                    contentPadding = PaddingValues(horizontal = CouiPageDefaults.rowPadding, vertical = 14.dp),
                )
            }
        }
    }

    val currentChoices = adapterChoices
    if (currentChoices != null) {
        EduAdapterSelectionDialog(
            choices = currentChoices,
            config = state.config.copy(followSystemDarkMode = false, darkMode = false),
            onDismissRequest = { adapterChoices = null },
            onConfirm = { adapter ->
                adapterChoices = null
                onLaunchEduAdapter(adapter)
            },
        )
    }
}

@Composable
private fun OnboardingRegularImportInputSection(
    host: InlineRegularImportHostState,
    context: Context,
) {
    val strings = LocalContext.current.resources
    val pageColors = onboardingCouiPageColors()
    val groupFooter = host.message?.takeIf { it.isNotBlank() }
        ?: strings.getString(R.string.guide_paste_hint)
    CouiGroup(
        title = strings.getString(R.string.guide_code_text),
        footer = groupFooter,
        colors = pageColors,
        shape = OnboardingTokens.CardShape,
        topSpacing = 12.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CouiPageDefaults.rowPadding, vertical = 14.dp),
        ) {
            BasicTextField(
                value = host.text,
                onValueChange = host.onTextChange,
                enabled = host.enabled,
                minLines = 4,
                maxLines = 6,
                textStyle = rememberCouiTextStyle(CouiTextKind.ItemTitle).copy(
                    color = pageColors.title,
                    fontWeight = FontWeight.Normal,
                ),
                cursorBrush = SolidColor(OnboardingTokens.AccentBlue),
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = strings.getString(R.string.guide_code_input) },
                decorationBox = { inner ->
                    Box {
                        if (host.text.isEmpty()) {
                            BasicText(
                                text = strings.getString(R.string.guide_code_hint),
                                style = rememberCouiTextStyle(CouiTextKind.ItemSummary).copy(
                                    color = pageColors.summary.copy(alpha = 0.72f),
                                ),
                            )
                        }
                        inner()
                    }
                },
            )
        }
        CouiDivider(color = pageColors.divider)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CouiPageDefaults.rowPadding, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (host.text.isNotBlank()) {
                BasicText(
                    text = strings.getString(R.string.guide_clear),
                    style = rememberCouiTextStyle(CouiTextKind.ItemValue).copy(
                        color = pageColors.summary,
                        fontWeight = FontWeight.Medium,
                    ),
                    modifier = Modifier
                        .clickable(enabled = host.enabled) { host.onTextChange("") }
                        .padding(vertical = 2.dp),
                )
            }
            BasicText(
                text = strings.getString(R.string.guide_clipboard),
                style = rememberCouiTextStyle(CouiTextKind.ItemValue).copy(
                    color = OnboardingTokens.AccentBlue,
                    fontWeight = FontWeight.Medium,
                ),
                modifier = Modifier
                    .clickable(enabled = host.enabled) {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val clipText = cm?.primaryClip?.takeIf { it.itemCount > 0 }
                            ?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                        if (clipText.isNotBlank()) host.onTextChange(clipText)
                    }
                    .padding(vertical = 2.dp),
            )
        }
    }

    CouiGroup(
        title = strings.getString(R.string.guide_file_import),
        footer = strings.getString(R.string.guide_file_hint),
        colors = pageColors,
        shape = OnboardingTokens.CardShape,
    ) {
        CouiItem(
            icon = {
                Icon(
                    imageVector = Icons.Rounded.AttachFile,
                    contentDescription = null,
                    tint = OnboardingTokens.AccentBlue,
                    modifier = Modifier.size(22.dp),
                )
            },
            title = {
                CouiText(
                    text = strings.getString(R.string.guide_local_file),
                    kind = CouiTextKind.ItemTitle,
                    color = pageColors.title,
                )
            },
            summary = {
                CouiText(
                    text = host.selectedFileName ?: strings.getString(R.string.guide_local_hint),
                    kind = CouiTextKind.ItemSummary,
                    color = pageColors.summary,
                )
            },
            trailing = {
                Icon(
                    imageVector = CouiIcons.Next,
                    contentDescription = null,
                    tint = pageColors.summary.copy(alpha = 0.65f),
                    modifier = Modifier.size(width = 11.dp, height = 20.dp),
                )
            },
            enabled = host.enabled,
            onClick = host.onUpload,
            dark = false,
            contentPadding = PaddingValues(horizontal = CouiPageDefaults.rowPadding, vertical = 14.dp),
        )
    }
}

@Composable
private fun OnboardingRegularImportPreviewSection(
    draft: ImportDraft,
    hasSchedules: Boolean,
    createNewSchedule: Boolean,
    submitting: Boolean,
    saveError: String?,
    onCreateNewScheduleChange: (Boolean) -> Unit,
    onResetDraft: () -> Unit,
) {
    val strings = LocalContext.current.resources
    val pageColors = onboardingCouiPageColors()
    val previewFooter = saveError ?: buildString {
        if (draft.courses.size > 6) append(strings.getString(R.string.guide_first_six, draft.courses.size))
        else append(strings.getString(R.string.guide_confirm_hint))
    }
    CouiGroup(
        title = strings.getString(R.string.guide_schedule_preview),
        footer = previewFooter,
        colors = pageColors,
        shape = OnboardingTokens.CardShape,
        topSpacing = 12.dp,
    ) {
        CouiItem(
            title = {
                CouiText(
                    text = strings.getString(R.string.guide_found, draft.courses.size),
                    kind = CouiTextKind.ItemTitle,
                    color = OnboardingTokens.AccentBlue,
                )
            },
            summary = {
                CouiText(
                    text = strings.getString(R.string.guide_periods, draft.periods.size, draft.config.totalWeeks),
                    kind = CouiTextKind.ItemSummary,
                    color = pageColors.summary,
                )
            },
            dark = false,
            contentPadding = PaddingValues(horizontal = CouiPageDefaults.rowPadding, vertical = 14.dp),
        )
        if (hasSchedules) {
            CouiDivider(color = pageColors.divider)
            OnboardingCouiSwitchItem(
                title = strings.getString(R.string.guide_as_new),
                summary = if (createNewSchedule) strings.getString(R.string.guide_keep_current) else strings.getString(R.string.guide_overwrite),
                checked = createNewSchedule,
                enabled = !submitting,
                onCheckedChange = onCreateNewScheduleChange,
            )
        }
        draft.courses.take(6).forEach { course ->
            CouiDivider(color = pageColors.divider)
            CouiItem(
                title = {
                    CouiText(
                        text = course.name.ifBlank { strings.getString(R.string.guide_untitled) },
                        kind = CouiTextKind.ItemTitle,
                        color = pageColors.title,
                    )
                },
                summary = {
                    CouiText(
                        text = formatOnboardingCoursePreviewSummary(course, strings),
                        kind = CouiTextKind.ItemSummary,
                        color = pageColors.summary,
                    )
                },
                dark = false,
                contentPadding = PaddingValues(horizontal = CouiPageDefaults.rowPadding, vertical = 12.dp),
            )
        }
        CouiDivider(color = pageColors.divider)
        CouiItem(
            title = {
                CouiText(
                    text = strings.getString(R.string.guide_retry_input),
                    kind = CouiTextKind.ItemTitle,
                    color = pageColors.summary,
                )
            },
            enabled = !submitting,
            onClick = onResetDraft,
            dark = false,
            contentPadding = PaddingValues(horizontal = CouiPageDefaults.rowPadding, vertical = 14.dp),
        )
    }
}

private fun formatOnboardingCoursePreviewSummary(course: CourseEntity, strings: android.content.res.Resources): String {
    val weekdayName = strings.weekdayName(course.weekday)
    val sortedPeriods = course.periods.sorted()
    val periodText = when {
        sortedPeriods.isEmpty() -> strings.getString(R.string.guide_unknown_period)
        sortedPeriods.size == 1 -> strings.getString(R.string.course_period, sortedPeriods.first())
        else -> strings.getString(R.string.course_range, sortedPeriods.first(), sortedPeriods.last())
    }
    return listOfNotNull(
        "$weekdayName · $periodText",
        course.location?.takeIf { it.isNotBlank() },
        course.teacher?.takeIf { it.isNotBlank() },
    ).joinToString(" · ")
}
