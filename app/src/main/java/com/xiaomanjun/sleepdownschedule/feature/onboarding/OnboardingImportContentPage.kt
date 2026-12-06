package com.xiaomanjun.sleepdownschedule.feature.onboarding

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
import com.xiaomanjun.sleepdownschedule.core.ui.controls.CouiFormTabs
import com.xiaomanjun.sleepdownschedule.feature.importing.EduAdapter
import com.xiaomanjun.sleepdownschedule.feature.importing.EduAdapterSelectionDialog
import com.xiaomanjun.sleepdownschedule.feature.importing.InlineRegularImportHostState
import com.xiaomanjun.sleepdownschedule.feature.importing.NormalizedAiManualImportScreen
import com.xiaomanjun.sleepdownschedule.feature.importing.ShiguangWarehouse
import com.xiaomanjun.sleepdownschedule.feature.importing.shiguang.ShiguangWarehouseUpdater
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.ImportDraft
import kotlinx.coroutines.launch

internal data class OnboardingImportFooterState(
    val label: String = "选择文件导入",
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
    rehearsal: FirstLaunchGuideRehearsal? = null,
) {
    val context = LocalContext.current
    val pageColors = onboardingCouiPageColors()
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()

    var userSelectedTab by rememberSaveable { mutableIntStateOf(0) }
    val selectedTab = if (rehearsal?.showEducation == true) 1 else userSelectedTab
    var parsedDraft by remember { mutableStateOf<ImportDraft?>(null) }
    var createNewSchedule by rememberSaveable(state.schedules.size) {
        mutableStateOf(state.schedules.isNotEmpty() && !hasExistingCourses)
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
        if (rehearsal != null || warehouseRefreshing) return
        warehouseRefreshing = true
        if (manual) warehouseStatus = "正在更新高校适配列表…"
        scope.launch {
            runCatching {
                if (manual) ShiguangWarehouseUpdater.refresh(context)
                else ShiguangWarehouseUpdater.refreshIfStale(context)
            }.onSuccess { result ->
                if (result?.changed == true) warehouseGeneration += 1
                if (manual) {
                    warehouseStatus = if (result?.changed == true) "高校适配列表已更新" else "已是最新高校适配列表"
                }
            }.onFailure { err ->
                if (manual) warehouseStatus = "更新失败：${err.message ?: "请检查网络连接"}"
            }
            warehouseRefreshing = false
        }
    }

    LaunchedEffect(selectedTab, rehearsal) {
        if (rehearsal == null && selectedTab == 1 && ShiguangWarehouseUpdater.isRefreshStale(context)) {
            refreshWarehouse(manual = false)
        }
    }

    var regularFooter by remember { mutableStateOf(OnboardingImportFooterState()) }
    val latestOnFinished by rememberUpdatedState(onFinished)
    val latestOnCommit by rememberUpdatedState(onCommitImportDraft)

    val activeFooter = when {
        selectedTab == 0 && parsedDraft != null -> {
            val draft = parsedDraft!!
            OnboardingImportFooterState(
                label = if (submitting) "正在导入…" else "确认导入",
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
                                saveError = err.message ?: "保存失败，请重试"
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
            label = "完成设置",
            enabled = true,
            onClick = latestOnFinished,
        )
        else -> OnboardingImportFooterState(
            label = if (warehouseRefreshing) "更新中…" else "更新高校列表",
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
                labels = listOf("口令与文件", "教务系统"),
                selectedIndex = selectedTab,
                onSelected = { idx ->
                    if (rehearsal == null && idx != selectedTab && !submitting) {
                        focusManager.clearFocus(force = true)
                        keyboard?.hide()
                        userSelectedTab = idx
                    }
                },
                dark = false,
                enabled = !submitting,
            )
        }

        if (selectedTab == 0) {
            val form: @Composable (InlineRegularImportHostState) -> Unit = { host ->
                    val nextFooter = when {
                        host.resolving -> OnboardingImportFooterState("正在识别…", false) {}
                        host.text.isNotBlank() -> OnboardingImportFooterState("识别并预览", host.enabled, host.onParse)
                        hasExistingCourses -> OnboardingImportFooterState("完成设置", true, latestOnFinished)
                        else -> OnboardingImportFooterState("选择文件导入", host.enabled, host.onUpload)
                    }
                    SideEffect {
                        if (parsedDraft == null && selectedTab == 0) {
                            regularFooter = nextFooter
                        }
                    }

                    val draft = parsedDraft
                    if (draft == null) {
                        val groupFooter = host.message?.takeIf { it.isNotBlank() }
                            ?: "粘贴口令后可点击底部「识别并预览」，标准分享口令会自动识别"
                        CouiGroup(
                            title = "口令或文本导入",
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
                                        .semantics { contentDescription = "课表口令输入框" },
                                    decorationBox = { inner ->
                                        Box {
                                            if (host.text.isEmpty()) {
                                                BasicText(
                                                    text = "粘贴 SleepDown / WakeUp / 星链分享口令，或直接输入课程信息",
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
                                        text = "清空",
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
                                    text = "从剪贴板粘贴",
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
                            title = "从文件导入",
                            footer = "支持课表截图、PDF、Excel、JSON 与 ICS 日历文件",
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
                                        text = "选择本地课表文件",
                                        kind = CouiTextKind.ItemTitle,
                                        color = pageColors.title,
                                    )
                                },
                                summary = {
                                    CouiText(
                                        text = host.selectedFileName ?: "本地提取或由 AI 智能整理课程、节次与周次",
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
                    } else {
                        val previewFooter = saveError ?: buildString {
                            if (draft.courses.size > 6) append("仅展示前 6 门，确认导入后将完整保存全部 ${draft.courses.size} 门课程")
                            else append("核对无误后点击底部「确认导入」即可写入本地课表")
                        }
                        CouiGroup(
                            title = "课表识别预览",
                            footer = previewFooter,
                            colors = pageColors,
                            shape = OnboardingTokens.CardShape,
                            topSpacing = 12.dp,
                        ) {
                            CouiItem(
                                title = {
                                    CouiText(
                                        text = "共识别 ${draft.courses.size} 门课程",
                                        kind = CouiTextKind.ItemTitle,
                                        color = OnboardingTokens.AccentBlue,
                                    )
                                },
                                summary = {
                                    CouiText(
                                        text = "${draft.periods.size} 节课作息 · 共 ${draft.config.totalWeeks} 周",
                                        kind = CouiTextKind.ItemSummary,
                                        color = pageColors.summary,
                                    )
                                },
                                dark = false,
                                contentPadding = PaddingValues(horizontal = CouiPageDefaults.rowPadding, vertical = 14.dp),
                            )
                            if (state.schedules.isNotEmpty()) {
                                CouiDivider(color = pageColors.divider)
                                OnboardingCouiSwitchItem(
                                    title = "创建为新课表",
                                    summary = if (createNewSchedule) "保留原有课表并新建一份课表" else "覆盖当前课表的课程与作息",
                                    checked = createNewSchedule,
                                    enabled = !submitting,
                                    onCheckedChange = { createNewSchedule = it },
                                )
                            }
                            draft.courses.take(6).forEach { course ->
                                CouiDivider(color = pageColors.divider)
                                CouiItem(
                                    title = {
                                        CouiText(
                                            text = course.name.ifBlank { "未命名课程" },
                                            kind = CouiTextKind.ItemTitle,
                                            color = pageColors.title,
                                        )
                                    },
                                    summary = {
                                        CouiText(
                                            text = formatOnboardingCoursePreviewSummary(course),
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
                                        text = "重新输入或换一种方式",
                                        kind = CouiTextKind.ItemTitle,
                                        color = pageColors.summary,
                                    )
                                },
                                enabled = !submitting,
                                onClick = {
                                    parsedDraft = null
                                    saveError = null
                                },
                                dark = false,
                                contentPadding = PaddingValues(horizontal = CouiPageDefaults.rowPadding, vertical = 14.dp),
                            )
                        }
                    }
            }
            if (rehearsal != null) {
                val emptyForm = remember {
                    InlineRegularImportHostState(
                        text = "", onTextChange = {}, enabled = true, resolving = false,
                        hasPreview = false, message = null, hasError = false, selectedFileName = null,
                        onParse = {}, onUpload = {}, preview = {},
                    )
                }
                form(emptyForm)
            } else {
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
            }
        } else {
            val shownSchools = remember(groupedSchools) { groupedSchools.take(16) }
            val schoolFooter = when {
                groupedSchools.isEmpty() -> "未找到匹配高校，可尝试更新适配列表或切换到「口令与文件」导入"
                groupedSchools.size > shownSchools.size -> "当前显示前 ${shownSchools.size} 所，共 ${groupedSchools.size} 所高校匹配，请输入关键词精确筛选"
                else -> "共收录 ${groupedSchools.size} 所高校，点击学校后登录教务系统即可同步课表"
            }
            var userSearchExpanded by rememberSaveable { mutableStateOf(false) }
            val searchExpanded = rehearsal?.searchExpanded ?: userSearchExpanded
            val searchBarState = rememberCouiSearchBarState(searchExpanded)
            if (rehearsal != null) SideEffect { rehearsal.searchState = searchBarState }
            val resolvedBackdrop = searchBackdrop ?: rememberCouiBackdrop(diagnosticName = "onboarding-edu-search-fallback")
            BackHandler(searchExpanded && rehearsal == null) {
                userSearchExpanded = false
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
                    userSearchExpanded = expandedNow
                    if (!expandedNow) {
                        focusManager.clearFocus(force = true)
                        keyboard?.hide()
                    }
                },
                placeholder = "搜索学校或教务工具…",
                cancelText = if (schoolQuery.isBlank()) "取消" else "搜索",
                clearDescription = "清空搜索",
                dark = false,
                backdrop = resolvedBackdrop,
                requestInputFocus = rehearsal == null,
                onSearch = {
                    focusManager.clearFocus(force = true)
                    keyboard?.hide()
                },
                onAction = {
                    if (schoolQuery.isBlank()) {
                        userSearchExpanded = false
                    } else {
                        focusManager.clearFocus(force = true)
                        keyboard?.hide()
                    }
                },
            )
            CouiGroup(
                title = "搜索高校教务系统",
                footer = schoolFooter,
                colors = pageColors,
                shape = OnboardingTokens.CardShape,
                topSpacing = 12.dp,
            ) {
                if (shownSchools.isEmpty()) {
                    CouiItem(
                        title = {
                            CouiText(
                                text = "未找到匹配高校",
                                kind = CouiTextKind.ItemTitle,
                                color = pageColors.title,
                            )
                        },
                        summary = {
                            CouiText(
                                text = "请更换学校名称或关键词后再试",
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
                                text = if (group.size == 1) group.first().adapterName else "包含 ${group.size} 个教务适配方案",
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
                title = "适配仓库",
                colors = pageColors,
                shape = OnboardingTokens.CardShape,
            ) {
                CouiItem(
                    title = {
                        CouiText(
                            text = "更新高校适配列表",
                            kind = CouiTextKind.ItemTitle,
                            color = pageColors.title,
                        )
                    },
                    summary = {
                        CouiText(
                            text = warehouseStatus ?: "当前共 ${adapters.size} 个可用教务适配",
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

private fun formatOnboardingCoursePreviewSummary(course: CourseEntity): String {
    val weekdayName = when (course.weekday) {
        1 -> "周一"
        2 -> "周二"
        3 -> "周三"
        4 -> "周四"
        5 -> "周五"
        6 -> "周六"
        7 -> "周日"
        else -> "周${course.weekday}"
    }
    val sortedPeriods = course.periods.sorted()
    val periodText = when {
        sortedPeriods.isEmpty() -> "未定节次"
        sortedPeriods.size == 1 -> "第${sortedPeriods.first()}节"
        else -> "第${sortedPeriods.first()}–${sortedPeriods.last()}节"
    }
    return listOfNotNull(
        "$weekdayName · $periodText",
        course.location?.takeIf { it.isNotBlank() },
        course.teacher?.takeIf { it.isNotBlank() },
    ).joinToString(" · ")
}
