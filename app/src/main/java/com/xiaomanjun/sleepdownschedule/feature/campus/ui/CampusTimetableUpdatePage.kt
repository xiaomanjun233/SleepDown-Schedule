package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itos.coui.icons.CouiIcons
import com.itos.coui.theme.CouiTheme
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.core.identity.AppComponentNames
import com.xiaomanjun.sleepdownschedule.model.ImportDraft
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCacheStore
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCredentialStore
import com.xiaomanjun.sleepdownschedule.data.repository.scheduleDataOrNull
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusTimetableResult
import com.xiaomanjun.sleepdownschedule.feature.campus.pack.CampusPackRepository
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.CampusTimetableDiffSummary
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.CampusTimetableFrequency
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.CampusTimetableRefreshCoordinator
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.CampusTimetableRefreshWorker
import com.xiaomanjun.sleepdownschedule.feature.campus.runtime.campusTimetableToImportDraft
import com.xiaomanjun.sleepdownschedule.domain.importing.EduAdapter
import com.xiaomanjun.sleepdownschedule.domain.importing.toIntentKey
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshFrequency
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshReviewStore
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshScheduleCoordinator
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshScheduleStore
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshScheduleWorker
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshWebSession
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.RefreshConnection
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.ShiguangApiAdapterCatalog
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.SwuUnifiedAuthActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun CampusTimetableUpdatePage(
    backdrop: Backdrop?,
    panelBackdrop: Backdrop? = null,
    appState: AppState?,
    onDataChanged: () -> Unit,
    onOpenSchoolAccount: () -> Unit,
    onReviewStaged: () -> Unit = {},
    onImportDraft: ((ImportDraft) -> Unit)?,
    embeddedInSettings: Boolean = false,
    settingsDark: Boolean = false,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pack by remember { mutableStateOf<com.xiaomanjun.sleepdownschedule.domain.campus.CampusPack?>(null) }
    var creds by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var packBindingId by remember { mutableStateOf<String?>(null) }
    var meta by remember { mutableStateOf(com.xiaomanjun.sleepdownschedule.data.campus.CampusPackMeta()) }
    var autoRefresh by remember { mutableStateOf<com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.AutoRefreshScheduleProfile?>(null) }
    LaunchedEffect(context) {
        val loaded = withContext(Dispatchers.IO) {
            val activePack = CampusPackRepository.shared.activePack(context)
            val loadedCreds = activePack?.let { CampusCredentialStore.load(context, it.id) }.orEmpty()
            val binding = activePack?.let { CampusCredentialStore.bindingId(context, it.id) }
            val loadedMeta = CampusCacheStore.loadMeta(context)
            val loadedAuto = AutoRefreshScheduleStore.load(context)
            Triple(activePack, loadedCreds to binding, loadedMeta to loadedAuto)
        }
        pack = loaded.first
        creds = loaded.second.first
        packBindingId = loaded.second.second
        meta = loaded.third.first
        autoRefresh = loaded.third.second
    }
    val spec = pack?.timetableCapability()
    val pendingReview by AutoRefreshReviewStore.observe(context).collectAsState()
    val scheduleProfilesFlow = remember(context) {
        context.scheduleDataOrNull?.repository?.scheduleProfiles
    }
    val scheduleProfiles by (scheduleProfilesFlow ?: remember { kotlinx.coroutines.flow.flowOf(emptyList()) })
        .collectAsStateWithLifecycle(initialValue = null)
    val schedules = scheduleProfiles.orEmpty()

    var fetched by remember { mutableStateOf<CampusTimetableResult?>(null) }
    var diff by remember { mutableStateOf<CampusTimetableDiffSummary?>(null) }
    var fetching by remember { mutableStateOf(false) }
    var switchingTarget by remember { mutableStateOf(false) }
    var targetMessage by remember { mutableStateOf<String?>(null) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }
    var autoAdapters by remember { mutableStateOf<List<EduAdapter>?>(null) }
    var autoCatalogError by remember { mutableStateOf<String?>(null) }
    var autoCatalogRetry by remember { mutableIntStateOf(0) }

    val authLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            autoRefresh = AutoRefreshScheduleStore.load(context)
            onDataChanged()
        }
    }

    LaunchedEffect(pack?.id, autoRefresh?.schoolId, autoCatalogRetry) {
        val currentAuto = autoRefresh
        if (pack == null && currentAuto != null) {
            autoCatalogError = null
            try {
                autoAdapters = withContext(Dispatchers.IO) {
                    ShiguangApiAdapterCatalog.loadLoginAdapters(context)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                autoCatalogError = context.getString(R.string.settings_detail_school_list_failed)
            }
        }
    }
    val savedAutoAdapter = remember(autoAdapters, autoRefresh) {
        autoRefresh?.let {
            ShiguangApiAdapterCatalog.find(
                autoAdapters.orEmpty(),
                it.schoolId,
                it.adapterId,
                it.adapterSource,
            )
        }
    }
    val autoConnectionStatus = when {
        autoCatalogError != null -> autoCatalogError!!
        autoAdapters == null -> context.getString(R.string.settings_detail_checking_school_support)
        else -> context.getString(R.string.settings_detail_adapter_updated_reselect)
    }

    val configured = pack?.let { CampusCredentialStore.isConfigured(it, creds) } == true
    val frequencyLabels = listOf(
        stringResource(R.string.settings_detail_never),
        stringResource(R.string.settings_detail_daily),
        stringResource(R.string.settings_detail_weekly),
    )

    fun fetchNow() {
        if (fetching) return
        if (pack == null && autoRefresh != null) {
            fetching = true
            statusText = null
            scope.launch {
                runCatching { AutoRefreshScheduleCoordinator.refreshSaved(context, manual = true) }
                    .onSuccess { result ->
                        autoRefresh = AutoRefreshScheduleStore.load(context)
                        statusIsError = !result.success
                        statusText = result.message
                        onDataChanged()
                        if (AutoRefreshReviewStore.load(context) != null) {
                            AutoRefreshReviewStore.reopenReview()
                            onReviewStaged()
                        }
                    }
                    .onFailure { err ->
                        statusIsError = true
                        statusText = context.getString(R.string.campus_error_prefix, err.message ?: err.javaClass.simpleName)
                    }
                fetching = false
            }
            return
        }
            val currentPack = pack ?: return
            if (!configured || spec == null) return
            fetching = true
            statusText = null
            scope.launch {
                val outcome = CampusTimetableRefreshCoordinator.refreshActivePack(
                    context = context,
                    manual = true,
                    targetScheduleIdOverride = meta.update.targetScheduleId ?: appState?.config?.id,
                )
                meta = withContext(Dispatchers.IO) { CampusCacheStore.loadMeta(context) }
                fetched = outcome.result
                diff = outcome.diff
                statusIsError = !outcome.success
                statusText = outcome.message
                onDataChanged()
                if (outcome.hasPendingReview) {
                    onReviewStaged()
                }
                fetching = false
            }
    }

    CampusPageScaffold(
        title = stringResource(R.string.campus_service_update),
        onBack = onBack,
        backdrop = backdrop,
        panelBackdrop = panelBackdrop,
        embeddedInSettings = embeddedInSettings,
        settingsDark = settingsDark,
        actions = { topBarBackdrop ->
            if ((configured && spec != null) || (pack == null && autoRefresh != null)) {
                CampusTopBarActionIcon(
                    painter = painterResource(R.drawable.ic_refresh),
                    contentDescription = stringResource(R.string.campus_update_fetch),
                    loading = fetching,
                    backdrop = topBarBackdrop,
                    onClick = ::fetchNow,
                )
            }
        },
    ) {
        statusText?.let {
            CampusCouiNoticeGroup(text = it, backdrop = backdrop, isError = statusIsError, isSuccess = !statusIsError)
        }

        val currentAuto = autoRefresh
        if (pack == null && currentAuto != null) {
            val autoLastLabel = campusFormatTimestamp(currentAuto.lastRefreshAt)
            val targetIdx = schedules.indexOfFirst { it.id == currentAuto.scheduleId }
            val scheduleMissing = scheduleProfiles != null && targetIdx < 0
            CampusCouiGroup(
                backdrop = backdrop,
                footer = stringResource(R.string.campus_account_fallback_hint),
            ) {
                CampusCouiItem(
                    title = currentAuto.schoolName,
                    summary = currentAuto.connection.localizedLabel(context.resources),
                )
                CampusCouiDivider()
                CampusCouiDropdownItem(
                    title = stringResource(R.string.settings_detail_apply_refresh_to),
                    summary = targetMessage ?: when {
                        scheduleProfiles == null -> stringResource(R.string.settings_detail_reading_schedules)
                        schedules.isEmpty() -> stringResource(R.string.settings_detail_create_schedule_first)
                        scheduleMissing -> stringResource(R.string.settings_detail_choose_schedule)
                        else -> null
                    },
                    items = schedules.map { it.name },
                    selectedIndex = targetIdx.coerceAtLeast(0),
                    onSelectedIndexChange = { idx ->
                        val target = schedules.getOrNull(idx) ?: return@CampusCouiDropdownItem
                        if (fetching || switchingTarget || (target.id == currentAuto.scheduleId && !scheduleMissing)) return@CampusCouiDropdownItem
                        switchingTarget = true
                        targetMessage = null
                        scope.launch {
                            try {
                                targetMessage = AutoRefreshScheduleCoordinator.selectTargetSchedule(context, currentAuto, target.id)
                                autoRefresh = AutoRefreshScheduleStore.load(context)
                                onDataChanged()
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (failure: Exception) {
                                targetMessage = failure.message ?: context.getString(R.string.settings_detail_target_schedule_failed)
                            } finally {
                                switchingTarget = false
                            }
                        }
                    },
                    enabled = !fetching && !switchingTarget && schedules.isNotEmpty(),
                    backdrop = backdrop,
                    config = appState?.config,
                )
                CampusCouiDivider()
                if (!currentAuto.canCheckInBackground) {
                    CampusCouiItem(
                        title = stringResource(R.string.settings_detail_background_check),
                        summary = stringResource(
                            if (currentAuto.connection == RefreshConnection.BrowserOnly) {
                                R.string.settings_detail_check_in_browser
                            } else {
                                R.string.settings_detail_restore_after_validation
                            }
                        ),
                    )
                } else {
                    CampusCouiDropdownItem(
                        title = stringResource(R.string.settings_detail_auto_refresh),
                        summary = stringResource(
                            if (currentAuto.automatic) R.string.settings_detail_auto_refresh_summary
                            else R.string.settings_detail_manual_refresh_summary
                        ),
                        items = frequencyLabels,
                        selectedIndex = AutoRefreshFrequency.selectedIndex(
                            currentAuto.automatic,
                            currentAuto.frequencyMinutes,
                        ),
                        onSelectedIndexChange = { idx ->
                            val updated = AutoRefreshScheduleStore.update(context) {
                                it.copy(
                                    automatic = idx != 0,
                                    frequencyMinutes = if (idx == 2) AutoRefreshFrequency.WeeklyMinutes
                                    else AutoRefreshFrequency.DailyMinutes,
                                )
                            }
                            AutoRefreshScheduleWorker.updateSchedule(context, updated)
                            autoRefresh = updated
                            onDataChanged()
                        },
                        enabled = !switchingTarget,
                        backdrop = backdrop,
                        config = appState?.config,
                    )
                }
                CampusCouiDivider()
                CampusCouiItem(
                    title = stringResource(R.string.settings_detail_last_successful_check),
                    summary = currentAuto.lastResult.takeIf { it.isNotBlank() },
                    value = autoLastLabel.ifEmpty { stringResource(R.string.settings_detail_not_refreshed) },
                )
            }
            CampusCouiGroup(
                backdrop = backdrop,
                title = stringResource(R.string.settings_detail_login_connection),
            ) {
                val cleanedAdapter = currentAuto.adapterName
                    .removeSuffix("（纯接口试验）")
                    .removeSuffix("（纯接口实验）")
                if (cleanedAdapter.isNotBlank()) {
                    CampusCouiItem(
                        title = stringResource(R.string.settings_detail_edu_system),
                        value = cleanedAdapter,
                    )
                    CampusCouiDivider()
                }
                if (!scheduleMissing) {
                    CampusCouiItem(
                        title = stringResource(R.string.settings_detail_revalidate_connection),
                        summary = if (savedAutoAdapter != null) {
                            stringResource(R.string.settings_detail_relogin_verify)
                        } else autoConnectionStatus,
                        enabled = !fetching && !switchingTarget,
                        trailing = {
                            Icon(
                                imageVector = CouiIcons.Next,
                                contentDescription = null,
                                tint = CouiTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(width = 12.dp, height = 24.dp),
                            )
                        },
                        onClick = {
                            val adapter = savedAutoAdapter
                            if (adapter != null) {
                                authLauncher.launch(
                                    SwuUnifiedAuthActivity.intent(context, adapter, currentAuto.scheduleId)
                                )
                            } else {
                                autoCatalogRetry++
                            }
                        },
                    )
                    CampusCouiDivider()
                    if (currentAuto.bindingId != null) {
                        CampusCouiItem(
                            title = stringResource(R.string.settings_detail_open_edu_page),
                            summary = if (savedAutoAdapter != null) {
                                stringResource(R.string.settings_detail_manual_fetch_compare)
                            } else autoConnectionStatus,
                            enabled = !fetching && !switchingTarget,
                            trailing = {
                                Icon(
                                    imageVector = CouiIcons.Next,
                                    contentDescription = null,
                                    tint = CouiTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(width = 12.dp, height = 24.dp),
                                )
                            },
                            onClick = {
                                val adapter = savedAutoAdapter
                                if (adapter != null) {
                                    authLauncher.launch(
                                        AppComponentNames.intentFor(context, AppComponentNames.EduImportActivity)
                                            .putExtra("edu_adapter", adapter.toIntentKey())
                                            .putExtra(AutoRefreshWebSession.BindingExtra, currentAuto.bindingId)
                                            .putExtra(AutoRefreshWebSession.RestoreSessionExtra, true)
                                    )
                                } else {
                                    autoCatalogRetry++
                                }
                            },
                        )
                        CampusCouiDivider()
                    }
                }
                CampusCouiItem(
                    title = stringResource(R.string.settings_detail_campus_network),
                    summary = stringResource(R.string.settings_detail_campus_network_summary),
                )
            }
            CampusCouiActionBar {
                if (pendingReview?.belongsTo(currentAuto) == true) {
                    CampusCouiButton(
                        text = stringResource(R.string.campus_update_review_pending, pendingReview!!.count),
                        onClick = {
                            AutoRefreshReviewStore.reopenReview()
                            onReviewStaged()
                        },
                        primary = true,
                    )
                }
                CampusCouiButton(
                    text = stringResource(if (fetching) R.string.settings_detail_checking else R.string.settings_detail_check_schedule_now),
                    onClick = ::fetchNow,
                    primary = pendingReview?.belongsTo(currentAuto) != true,
                    loading = fetching,
                )
            }
            return@CampusPageScaffold
        }

        val lastLabel = campusFormatTimestamp(meta.update.lastUpdatedAt)
        val selectedScheduleId = meta.update.targetScheduleId?.takeIf { id -> schedules.any { it.id == id } }
            ?: appState?.config?.id?.takeIf { id -> schedules.any { it.id == id } }
            ?: schedules.firstOrNull()?.id
        val packTargetIdx = schedules.indexOfFirst { it.id == selectedScheduleId }
        val packFreqIdx = CampusTimetableFrequency.selectedIndex(meta.update.intervalHours)
        CampusCouiGroup(
            backdrop = backdrop,
            footer = stringResource(R.string.campus_update_hint),
        ) {
            CampusCouiItem(
                title = pack?.name?.resolve() ?: stringResource(R.string.campus_shell_no_pack),
                summary = if (lastLabel.isNotEmpty()) {
                    stringResource(R.string.campus_service_update_last, lastLabel)
                } else stringResource(R.string.campus_service_update_never),
            )
            val currentPack = pack
            if (currentPack != null && spec != null) {
                CampusCouiDivider()
                CampusCouiDropdownItem(
                    title = stringResource(R.string.settings_detail_apply_refresh_to),
                    summary = targetMessage ?: when {
                        scheduleProfiles == null -> stringResource(R.string.settings_detail_reading_schedules)
                        schedules.isEmpty() -> stringResource(R.string.settings_detail_create_schedule_first)
                        else -> null
                    },
                    items = schedules.map { it.name },
                    selectedIndex = packTargetIdx.coerceAtLeast(0),
                    onSelectedIndexChange = { idx ->
                        val target = schedules.getOrNull(idx) ?: return@CampusCouiDropdownItem
                        val binding = packBindingId ?: return@CampusCouiDropdownItem
                        if (fetching || switchingTarget || meta.update.targetScheduleId == target.id) return@CampusCouiDropdownItem
                        switchingTarget = true
                        targetMessage = null
                        scope.launch {
                            try {
                                meta = CampusTimetableRefreshCoordinator.selectTargetSchedule(
                                    context = context,
                                    packId = currentPack.id,
                                    expectedBindingId = binding,
                                    targetScheduleId = target.id,
                                )
                                onDataChanged()
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (failure: Exception) {
                                targetMessage = failure.message ?: context.getString(R.string.settings_detail_target_schedule_failed)
                            } finally {
                                switchingTarget = false
                            }
                        }
                    },
                    enabled = !fetching && !switchingTarget && schedules.isNotEmpty(),
                    backdrop = backdrop,
                    config = appState?.config,
                )
                CampusCouiDivider()
                CampusCouiItem(
                    title = stringResource(R.string.settings_detail_auto_refresh),
                    summary = stringResource(R.string.campus_update_unified_hint),
                    value = frequencyLabels[packFreqIdx],
                    trailing = {
                        Icon(
                            imageVector = CouiIcons.Next,
                            contentDescription = null,
                            tint = CouiTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(width = 12.dp, height = 24.dp),
                        )
                    },
                    onClick = onOpenSchoolAccount,
                )
            }
            CampusCouiDivider()
            CampusCouiItem(
                title = stringResource(R.string.settings_detail_last_successful_check),
                summary = if (meta.update.lastUpdatedAt > 0L) {
                    stringResource(
                        R.string.campus_update_diff_summary,
                        meta.update.lastAdded,
                        meta.update.lastRemoved,
                        meta.update.lastChanged,
                        meta.update.lastTotal,
                    )
                } else null,
                value = lastLabel.ifEmpty { stringResource(R.string.settings_detail_not_refreshed) },
            )
        }

        if (pack != null && spec != null) {
            CampusCouiGroup(
                backdrop = backdrop,
                title = stringResource(R.string.settings_detail_login_connection),
            ) {
                CampusCouiItem(
                    title = stringResource(R.string.settings_detail_campus_network),
                    summary = stringResource(R.string.settings_detail_campus_network_summary),
                )
            }
        }

        if (!configured) {
            CampusCouiEmptyGroup(
                message = stringResource(R.string.campus_need_config),
                backdrop = backdrop,
                actionText = stringResource(R.string.campus_action_go_school),
                onAction = onOpenSchoolAccount,
            )
        } else if (spec == null) {
            CampusCouiNoticeGroup(text = stringResource(R.string.campus_cap_unsupported), backdrop = backdrop)
        } else if (diff == null) {
            CampusCouiActionBar {
                CampusCouiButton(
                    text = stringResource(if (fetching) R.string.campus_update_fetching else R.string.campus_update_fetch),
                    onClick = ::fetchNow,
                    primary = true,
                    loading = fetching,
                )
            }
        }

        val activePending = pendingReview?.takeIf { it.isCampusPackReview && it.adapterId == pack?.id }
        if (activePending != null) {
            CampusCouiActionBar {
                CampusCouiButton(
                    text = stringResource(R.string.campus_update_review_pending, activePending.count),
                    onClick = {
                        AutoRefreshReviewStore.reopenReview()
                        onReviewStaged()
                    },
                    primary = true,
                )
            }
        }

        val currentDiff = diff
        val currentResult = fetched
        if (currentDiff != null && currentResult != null) {
            val hasChanges = currentDiff.added.isNotEmpty() || currentDiff.removed.isNotEmpty() || currentDiff.changed.isNotEmpty()
            if (!hasChanges) {
                CampusCouiNoticeGroup(text = stringResource(R.string.campus_update_no_diff), backdrop = backdrop, isSuccess = true)
            } else {
                CampusCouiGroup(backdrop = backdrop) {
                    CampusCouiItem(
                        title = stringResource(
                            R.string.campus_update_diff_summary,
                            currentDiff.added.size,
                            currentDiff.removed.size,
                            currentDiff.changed.size,
                            currentResult.courses.size,
                        ),
                    )
                }
                if (activePending == null && appState != null && onImportDraft != null) {
                    CampusCouiActionBar {
                        CampusCouiButton(
                            text = stringResource(R.string.campus_action_open_import_preview),
                            onClick = { onImportDraft(campusTimetableToImportDraft(appState, currentResult)) },
                            primary = true,
                        )
                    }
                }
            }

            if (currentResult.skippedCount > 0) {
                CampusCouiNoticeGroup(
                    text = stringResource(R.string.campus_update_skipped_notice, currentResult.skippedCount),
                    backdrop = backdrop,
                    isError = false,
                )
            }
            if (currentDiff.added.isNotEmpty()) {
                DiffGroup(
                    title = stringResource(R.string.campus_update_added),
                    tint = CampusControlTokens.statusSuccess(CouiTheme.isDark),
                    backdrop = backdrop,
                    rows = currentDiff.added.take(20).map { c ->
                        val slot = stringResource(R.string.campus_update_slot_format, c.weekday, c.startSection, c.endSection)
                        c.name to listOfNotNull(slot, c.room.takeIf { it.isNotBlank() }).joinToString(" · ")
                    },
                )
            }
            if (currentDiff.changed.isNotEmpty()) {
                DiffGroup(
                    title = stringResource(R.string.campus_update_changed),
                    tint = CampusControlTokens.statusWarning(CouiTheme.isDark),
                    backdrop = backdrop,
                    rows = currentDiff.changed.take(20).map { c ->
                        val slot = stringResource(R.string.campus_update_slot_format, c.weekday, c.startSection, c.endSection)
                        c.name to listOfNotNull(slot, c.room.takeIf { it.isNotBlank() }).joinToString(" · ")
                    },
                )
            }
            if (currentDiff.removed.isNotEmpty()) {
                DiffGroup(
                    title = stringResource(R.string.campus_update_removed),
                    tint = CampusControlTokens.statusError(CouiTheme.isDark),
                    backdrop = backdrop,
                    rows = currentDiff.removed.take(20).map { c ->
                        val slot = stringResource(
                            R.string.campus_update_slot_format,
                            c.weekday,
                            c.periods.minOrNull() ?: 0,
                            c.periods.maxOrNull() ?: 0,
                        )
                        c.name to listOfNotNull(slot, c.location?.takeIf { it.isNotBlank() }).joinToString(" · ")
                    },
                )
            }
        }
    }
}

@Composable
private fun DiffGroup(
    title: String,
    tint: Color,
    backdrop: Backdrop?,
    rows: List<Pair<String, String>>,
) {
    CampusCouiGroup(backdrop = backdrop, title = title) {
        rows.forEachIndexed { index, (name, detail) ->
            if (index > 0) CampusCouiDivider()
            CampusCouiItem(
                title = name,
                summary = detail,
                trailing = { CampusCouiBadge(label = "•", selected = true, tint = tint) },
            )
        }
    }
}
