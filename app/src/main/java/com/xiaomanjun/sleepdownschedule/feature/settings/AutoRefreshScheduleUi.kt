package com.xiaomanjun.sleepdownschedule.feature.settings

import com.xiaomanjun.sleepdownschedule.data.repository.scheduleData
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kyant.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.AppState
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.DockScrollPadding
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.*
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentTopPadding
import com.xiaomanjun.sleepdownschedule.ui.scaffold.settingsPageBackground
import com.xiaomanjun.sleepdownschedule.ui.settings.GlassPreferenceSection
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsActionButton
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsDivider
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsGroup
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsInfoRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsNavigationRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SleepDownLiquidDropdownPreference
import com.xiaomanjun.sleepdownschedule.core.wallpaper.loadWallpaperSource
import com.xiaomanjun.sleepdownschedule.feature.importing.EduAdapter
import com.xiaomanjun.sleepdownschedule.feature.importing.EduSchoolPickerScreen
import com.xiaomanjun.sleepdownschedule.feature.importing.shiguang.ShiguangWarehouseUpdater
import com.xiaomanjun.sleepdownschedule.feature.importing.shiguang.describeAdapterRefresh
import com.xiaomanjun.sleepdownschedule.feature.importing.toIntentKey
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.*
import com.xiaomanjun.sleepdownschedule.glass.GlassBackdropDomain
import com.xiaomanjun.sleepdownschedule.glass.glassBackdropProducer
import com.xiaomanjun.sleepdownschedule.glass.rememberGlassLayerBackdrop
import com.xiaomanjun.sleepdownschedule.model.ScheduleProfileEntity
import java.io.File
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ContactsCircle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.DialogLiquidButton
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertDialog
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownSecondaryPageList
import com.xiaomanjun.sleepdownschedule.ui.designsystem.sleepDownPanelForegroundColor

@Composable
fun AutoRefreshScheduleSettingsScreen(
    state: AppState,
    backdrop: Backdrop?,
    warehouseRefreshRequest: Int = 0
) {
    val context = LocalContext.current
    val profile by AutoRefreshScheduleStore.observe(context).collectAsState()
    var adapters by remember { mutableStateOf<List<EduAdapter>?>(null) }
    var catalogError by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    var manualRefreshing by remember { mutableStateOf(false) }
    var showRefreshingDialog by remember { mutableStateOf(false) }
    var adapterRefreshMessage by remember { mutableStateOf<String?>(null) }
    var handledWarehouseRefreshRequest by remember { mutableIntStateOf(warehouseRefreshRequest) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(retry) {
        catalogError = null
        try {
            // Match the education tools page: reading the visible index never waits for network
            // refresh or a scan/download of every school's script. Login checks only the choice.
            adapters = ShiguangApiAdapterCatalog.loadLoginAdapters(context)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            catalogError = context.getString(R.string.settings_detail_school_list_failed)
        }
    }
    LaunchedEffect(warehouseRefreshRequest) {
        if (warehouseRefreshRequest == handledWarehouseRefreshRequest || manualRefreshing) return@LaunchedEffect
        handledWarehouseRefreshRequest = warehouseRefreshRequest
        manualRefreshing = true
        showRefreshingDialog = true
        scope.launch {
            try {
                val previousAdapters = adapters.orEmpty()
                val result = ShiguangWarehouseUpdater.refresh(context)
                val refreshedAdapters = ShiguangApiAdapterCatalog.loadLoginAdapters(context)
                adapters = refreshedAdapters
                catalogError = null
                adapterRefreshMessage = describeAdapterRefresh(previousAdapters, refreshedAdapters, result.changed)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                adapterRefreshMessage = context.getString(R.string.settings_detail_adapter_update_failed, error.message ?: context.getString(R.string.network_request_failed))
            } finally {
                manualRefreshing = false
                showRefreshingDialog = false
            }
        }
    }
    val authLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {}
    val saved = profile
    if (saved != null) {
        val repository = context.scheduleData.repository
        val schedules by repository.scheduleProfiles.collectAsStateWithLifecycle(initialValue = null)
        val savedAdapter = ShiguangApiAdapterCatalog.find(
            adapters.orEmpty(), saved.schoolId, saved.adapterId, saved.adapterSource
        )
        val scheduleMissing = schedules?.none { it.id == saved.scheduleId } == true
        AutoRefreshDashboardContent(
            state = state,
            scheduleProfiles = schedules,
            backdrop = backdrop,
            profile = saved.copy(
                connection = if (scheduleMissing) RefreshConnection.ScheduleMissing else saved.connection,
                adapterName = savedAdapter?.adapterName
                    ?: saved.adapterName.removeSuffix("（纯接口试验）").removeSuffix("（纯接口实验）")
            ),
            onReconnect = {
                savedAdapter?.let {
                    authLauncher.launch(SwuUnifiedAuthActivity.intent(context, it, saved.scheduleId))
                }
            },
            reconnectAvailable = savedAdapter != null,
            onManualRefresh = {
                savedAdapter?.let {
                    authLauncher.launch(android.content.Intent(context, com.xiaomanjun.sleepdownschedule.EduImportActivity::class.java)
                        .putExtra("edu_adapter", it.toIntentKey())
                        .putExtra(AutoRefreshWebSession.BindingExtra, saved.bindingId)
                        .putExtra(AutoRefreshWebSession.RestoreSessionExtra, true))
                }
            },
            connectionStatus = when {
                catalogError != null -> catalogError!!
                adapters == null -> context.getString(R.string.settings_detail_checking_school_support)
                else -> context.getString(R.string.settings_detail_adapter_updated_reselect)
            },
            onRetryCatalog = { retry++ }
        )
    } else if (adapters != null && catalogError == null) {
        EduSchoolPickerScreen(
            state = state,
            backdrop = backdrop,
            availableAdapters = adapters,
            onSelect = { selected ->
                authLauncher.launch(SwuUnifiedAuthActivity.intent(context, selected, state.config.id))
            }
        )
    } else {
        Box(Modifier.fillMaxSize().padding(top = detailContentTopPadding()), contentAlignment = Alignment.Center) {
            if (catalogError == null) CircularProgressIndicator()
            else Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(catalogError!!)
                SettingsActionButton(context.getString(R.string.settings_detail_reload), backdrop, onClick = { retry++ })
            }
        }
    }
    if (showRefreshingDialog) LiquidAlertDialog(
        title = context.getString(R.string.settings_detail_updating_adapter),
        message = context.getString(R.string.settings_detail_fetch_adapter_list),
        actions = listOf(
            LiquidAlertAction(context.getString(R.string.settings_detail_continue_background), LiquidAlertActionStyle.Secondary) {
                showRefreshingDialog = false
            }
        ),
        config = state.config,
        onDismissRequest = { showRefreshingDialog = false }
    )
    adapterRefreshMessage?.let { result ->
        LiquidAlertDialog(
            title = context.getString(R.string.settings_detail_adapter_refresh_result),
            message = result,
            actions = listOf(LiquidAlertAction(context.getString(R.string.settings_detail_got_it), LiquidAlertActionStyle.Primary) {
                adapterRefreshMessage = null
            }),
            config = state.config,
            onDismissRequest = { adapterRefreshMessage = null }
        )
    }
}

@Composable
private fun AutoRefreshDashboardContent(
    state: AppState,
    scheduleProfiles: List<ScheduleProfileEntity>?,
    backdrop: Backdrop?,
    profile: AutoRefreshScheduleProfile,
    reconnectAvailable: Boolean,
    connectionStatus: String,
    onRetryCatalog: () -> Unit,
    onManualRefresh: () -> Unit,
    onReconnect: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    var switchingTarget by remember { mutableStateOf(false) }
    var targetMessage by remember { mutableStateOf<String?>(null) }
    var message by remember(profile.lastResult) { mutableStateOf(profile.lastResult) }
    var refreshResultMessage by remember { mutableStateOf<String?>(null) }
    var reviewOpenRequest by remember { mutableIntStateOf(0) }
    val pendingReview by AutoRefreshReviewStore.observe(context).collectAsState()
    val schedules = scheduleProfiles.orEmpty()
    val targetIndex = schedules.indexOfFirst { it.id == profile.scheduleId }
    val targetUnavailable = scheduleProfiles == null || profile.connection == RefreshConnection.ScheduleMissing
    val hasPendingReview = !targetUnavailable && pendingReview?.belongsTo(profile) == true
    val busy = refreshing || switchingTarget
    var showLogout by remember { mutableStateOf(false) }
    var cropUri by rememberSaveable { mutableStateOf<String?>(null) }
    var cropVisible by rememberSaveable { mutableStateOf(false) }
    var avatar by remember(profile.avatarPath) { mutableStateOf<Bitmap?>(null) }
    val foreground = sleepDownPanelForegroundColor(state.config)
    val pageColor = settingsPageBackground(state.config)
    // Same producer / sibling consumer arrangement as the notification settings floating action.
    val contentBackdrop = rememberGlassLayerBackdrop(GlassBackdropDomain.Content, "auto-refresh-settings-body") {
        drawRect(pageColor)
        drawContent()
    }
    LaunchedEffect(profile.avatarPath) {
        avatar = profile.avatarPath?.let { path ->
            withContext(Dispatchers.IO) {
                loadWallpaperSource(context.applicationContext, Uri.fromFile(File(path)), 512).bitmap
            }
        }
    }
    val avatarLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            cropUri = uri.toString()
            cropVisible = true
        }
    }
    fun updateProfile(transform: (AutoRefreshScheduleProfile) -> AutoRefreshScheduleProfile) {
        runCatching {
            val updated = AutoRefreshScheduleStore.update(context, transform)
            AutoRefreshScheduleWorker.updateSchedule(context, updated)
        }.onFailure { message = context.getString(R.string.settings_detail_settings_save_failed) }
    }
    fun selectTarget(targetId: Int) {
        if (busy || (targetId == profile.scheduleId && !targetUnavailable)) return
        switchingTarget = true
        targetMessage = null
        scope.launch {
            try {
                targetMessage = AutoRefreshScheduleCoordinator.selectTargetSchedule(context, profile, targetId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                targetMessage = failure.message ?: context.getString(R.string.settings_detail_target_schedule_failed)
            } finally {
                switchingTarget = false
            }
        }
    }
    val lastRefresh = remember(profile.lastRefreshAt) {
        if (profile.lastRefreshAt <= 0) context.getString(R.string.settings_detail_not_refreshed)
        else DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(profile.lastRefreshAt))
    }
    Box(Modifier.fillMaxSize()) {
        SleepDownSecondaryPageList(
            contentTopPadding = detailContentTopPadding() + if (com.xiaomanjun.sleepdownschedule.BuildConfig.SLEEPDOWN_COUI_SETTINGS) 0.dp else 12.dp,
            contentBottomPadding = DockScrollPadding,
            modifier = Modifier.fillMaxSize().glassBackdropProducer(contentBackdrop)
        ) {
            item(key = "profile") {
                SettingsGroup(backdrop, state.config, Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.fillMaxWidth().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            Modifier.size(92.dp).clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            val image = avatar
                            if (image != null) Image(
                                 image.asImageBitmap(), context.getString(R.string.settings_detail_avatar), Modifier.fillMaxSize(), contentScale = ContentScale.Crop
                            ) else Icon(
                                 MiuixIcons.ContactsCircle, context.getString(R.string.settings_detail_default_avatar), Modifier.size(54.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(profile.schoolName, style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold, color = foreground)
                        Text(
                            profile.connection.localizedLabel(context.resources),
                            style = MaterialTheme.typography.bodyMedium, color = foreground.copy(alpha = 0.62f)
                        )
                        DialogLiquidButton(
                            backdrop = backdrop,
                             label = context.getString(R.string.settings_detail_edit_avatar),
                            onClick = { avatarLauncher.launch("image/*") },
                            modifier = Modifier.widthIn(min = 96.dp).height(32.dp),
                            monochromeNeutral = true
                        )
                    }
                    SettingsDivider()
                     SettingsInfoRow(context.getString(R.string.settings_detail_edu_system), profile.adapterName)
                }
            }
            item(key = "refresh") {
                GlassPreferenceSection(context.getString(R.string.settings_detail_schedule_update)) {
                    SettingsGroup(backdrop, state.config, Modifier.fillMaxWidth()) {
                        SleepDownLiquidDropdownPreference(
                            items = schedules.map { it.name },
                            selectedIndex = targetIndex,
                            title = context.getString(R.string.settings_detail_apply_refresh_to),
                            summary = targetMessage ?: when {
                                scheduleProfiles == null -> context.getString(R.string.settings_detail_reading_schedules)
                                schedules.isEmpty() -> context.getString(R.string.settings_detail_create_schedule_first)
                                targetUnavailable -> context.getString(R.string.settings_detail_choose_schedule)
                                else -> null
                            },
                            backdrop = backdrop,
                            config = state.config,
                            modifier = Modifier.fillMaxWidth(),
                            insideMargin = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                            enabled = !busy && schedules.isNotEmpty(),
                            onSelectedIndexChange = { index ->
                                schedules.getOrNull(index)?.let { selectTarget(it.id) }
                            }
                        )
                        if (targetUnavailable) return@SettingsGroup
                        SettingsDivider()
                        if (!profile.canCheckInBackground) {
                            SettingsInfoRow(context.getString(R.string.settings_detail_background_check), if (profile.connection == RefreshConnection.BrowserOnly)
                                context.getString(R.string.settings_detail_check_in_browser) else context.getString(R.string.settings_detail_restore_after_validation))
                        } else SleepDownLiquidDropdownPreference(
                            items = listOf(context.getString(R.string.settings_detail_never), context.getString(R.string.settings_detail_daily), context.getString(R.string.settings_detail_weekly)),
                            selectedIndex = AutoRefreshFrequency.selectedIndex(profile.automatic, profile.frequencyMinutes),
                            title = context.getString(R.string.settings_detail_auto_refresh),
                            summary = if (profile.automatic) context.getString(R.string.settings_detail_auto_refresh_summary) else context.getString(R.string.settings_detail_manual_refresh_summary),
                            backdrop = backdrop,
                            config = state.config,
                            modifier = Modifier.fillMaxWidth(),
                            insideMargin = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                            enabled = !switchingTarget,
                            onSelectedIndexChange = { index ->
                                updateProfile { it.copy(
                                    automatic = index != 0,
                                    frequencyMinutes = if (index == 2) AutoRefreshFrequency.WeeklyMinutes else AutoRefreshFrequency.DailyMinutes
                                ) }
                            }
                        )
                        SettingsDivider()
                        SettingsInfoRow(context.getString(R.string.settings_detail_last_successful_check), lastRefresh)
                        Column(
                            Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SettingsActionButton(
                                if (hasPendingReview) context.getString(R.string.settings_detail_refresh_schedule)
                                else if (refreshing) context.getString(R.string.settings_detail_checking)
                                else if (profile.connection == RefreshConnection.BrowserOnly) context.getString(R.string.settings_detail_open_edu_check)
                                else if (!profile.canCheckInBackground) context.getString(R.string.settings_detail_revalidate_connection)
                                else context.getString(R.string.settings_detail_check_schedule_now),
                                backdrop,
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !busy,
                                onClick = {
                                    if (hasPendingReview) {
                                        reviewOpenRequest++
                                    } else if (profile.connection == RefreshConnection.BrowserOnly) {
                                        if (reconnectAvailable) onManualRefresh() else onRetryCatalog()
                                    } else if (!profile.canCheckInBackground) {
                                        if (reconnectAvailable) onReconnect() else onRetryCatalog()
                                    } else {
                                        refreshing = true
                                        scope.launch {
                                            try {
                                                message = AutoRefreshScheduleCoordinator.refreshSaved(context, manual = true).message
                                                if (AutoRefreshReviewStore.load(context) == null) refreshResultMessage = message
                                                else reviewOpenRequest++
                                            } finally {
                                                refreshing = false
                                            }
                                        }
                                    }
                                }
                            )
                            Text(message, color = foreground.copy(alpha = 0.65f),
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            item(key = "connection") {
                GlassPreferenceSection(context.getString(R.string.settings_detail_login_connection)) {
                    SettingsGroup(backdrop, state.config, Modifier.fillMaxWidth()) {
                        if (!targetUnavailable) {
                            SettingsNavigationRow(
                                title = context.getString(R.string.settings_detail_revalidate_connection),
                                subtitle = if (reconnectAvailable) context.getString(R.string.settings_detail_relogin_verify) else connectionStatus,
                                enabled = !busy,
                                onClick = { if (reconnectAvailable) onReconnect() else onRetryCatalog() }
                            )
                            SettingsDivider()
                            if (profile.bindingId != null) {
                                SettingsNavigationRow(
                                    title = context.getString(R.string.settings_detail_open_edu_page),
                                    subtitle = if (reconnectAvailable) context.getString(R.string.settings_detail_manual_fetch_compare) else connectionStatus,
                                    enabled = !busy,
                                    onClick = { if (reconnectAvailable) onManualRefresh() else onRetryCatalog() }
                                )
                                SettingsDivider()
                            }
                        }
                        SettingsInfoRow(context.getString(R.string.settings_detail_campus_network), context.getString(R.string.settings_detail_campus_network_summary))
                    }
                }
            }
        }
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(168.dp)
                .background(Brush.verticalGradient(listOf(
                    pageColor.copy(alpha = 0f), pageColor.copy(alpha = 0.36f),
                    pageColor.copy(alpha = 0.70f), pageColor.copy(alpha = 0.94f)
                )))
        )
        SettingsActionButton(
             context.getString(R.string.settings_detail_sign_out), contentBackdrop, glowing = true, destructive = true,
            onClick = { showLogout = true },
            enabled = !busy,
            modifier = Modifier.align(Alignment.BottomCenter).imePadding().navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 18.dp).fillMaxWidth()
        )
    }
    cropUri?.let { uri ->
        AutoRefreshAvatarCropDialog(
            uri = Uri.parse(uri), show = cropVisible, config = state.config,
            onDismiss = { cropVisible = false },
            onDismissFinished = { cropUri = null },
            onSaved = { path ->
                val oldPath = profile.avatarPath
                try {
                    checkNotNull(AutoRefreshScheduleStore.update(context) {
                        check(it.schoolId == profile.schoolId && it.adapterId == profile.adapterId && it.scheduleId == profile.scheduleId)
                        it.copy(avatarPath = path)
                    })
                    deleteStoredAvatar(context.filesDir, oldPath)
                    cropVisible = false
                } catch (_: Exception) {
                    deleteStoredAvatar(context.filesDir, path)
                     throw IllegalStateException(context.getString(R.string.settings_detail_avatar_save_failed))
                }
            }
        )
    }
    if (showLogout) LiquidAlertDialog(
        title = context.getString(R.string.settings_detail_logout_refresh_title),
        message = context.getString(R.string.settings_detail_logout_refresh_message),
        actions = listOf(
            LiquidAlertAction(context.getString(R.string.action_cancel), LiquidAlertActionStyle.Cancel) { showLogout = false },
            LiquidAlertAction(context.getString(R.string.settings_detail_sign_out), LiquidAlertActionStyle.Destructive) {
                scope.launch {
                    try {
                        AutoRefreshScheduleCoordinator.logout(context)
                        deleteStoredAvatar(context.filesDir, profile.avatarPath)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        refreshResultMessage = context.getString(R.string.settings_detail_logout_failed)
                    } finally {
                        showLogout = false
                    }
                }
            }
        ), config = state.config,
        onDismissRequest = { showLogout = false }
    )
    AutoRefreshReviewHost(state.config, schedules, enabled = !showLogout && !cropVisible && !busy,
        openRequest = reviewOpenRequest)
    refreshResultMessage?.let { result ->
        LiquidAlertDialog(
            title = context.getString(R.string.settings_detail_schedule_refresh_result),
            message = result,
            actions = listOf(LiquidAlertAction(context.getString(R.string.settings_detail_got_it), LiquidAlertActionStyle.Primary) {
                refreshResultMessage = null
            }),
            config = state.config,
            onDismissRequest = { refreshResultMessage = null }
        )
    }
}

private fun deleteStoredAvatar(filesDir: File, path: String?) {
    val target = path?.let(::File) ?: return
    val avatarRoot = File(filesDir, "auto_refresh")
    runCatching {
        if (target.canonicalPath.startsWith(avatarRoot.canonicalPath + File.separator)) target.delete()
    }
}
