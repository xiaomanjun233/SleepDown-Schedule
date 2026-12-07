package com.xiaomanjun.sleepdownschedule.feature.settings

import android.content.Intent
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
import com.xiaomanjun.sleepdownschedule.CourseScheduleApp
import com.xiaomanjun.sleepdownschedule.EduImportActivity
import com.xiaomanjun.sleepdownschedule.core.ui.chrome.DockScrollPadding
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.*
import com.xiaomanjun.sleepdownschedule.core.ui.scaffold.detailContentTopPadding
import com.xiaomanjun.sleepdownschedule.core.ui.scaffold.settingsPageBackground
import com.xiaomanjun.sleepdownschedule.core.ui.settings.GlassPreferenceSection
import com.xiaomanjun.sleepdownschedule.core.ui.settings.SettingsActionButton
import com.xiaomanjun.sleepdownschedule.core.ui.settings.SettingsDivider
import com.xiaomanjun.sleepdownschedule.core.ui.settings.SettingsGroup
import com.xiaomanjun.sleepdownschedule.core.ui.settings.SettingsInfoRow
import com.xiaomanjun.sleepdownschedule.core.ui.settings.SettingsNavigationRow
import com.xiaomanjun.sleepdownschedule.core.ui.settings.SleepDownLiquidDropdownPreference
import com.xiaomanjun.sleepdownschedule.core.wallpaper.loadWallpaperSource
import com.xiaomanjun.sleepdownschedule.feature.importing.EduAdapter
import com.xiaomanjun.sleepdownschedule.feature.importing.EduAdapterSource
import com.xiaomanjun.sleepdownschedule.feature.importing.EduSchoolPickerScreen
import com.xiaomanjun.sleepdownschedule.feature.importing.shiguang.ShiguangWarehouseUpdater
import com.xiaomanjun.sleepdownschedule.feature.importing.shiguang.describeAdapterRefresh
import com.xiaomanjun.sleepdownschedule.feature.importing.toIntentKey
import com.xiaomanjun.sleepdownschedule.feature.importing.xiqueer.XiqueerReconnectBindingExtra
import com.xiaomanjun.sleepdownschedule.feature.importing.xiqueer.XiqueerRefreshTargetExtra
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
            catalogError = "学校列表读取失败，请重试"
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
                adapterRefreshMessage = "更新失败，继续使用当前适配列表：${error.message ?: "网络请求失败"}"
            } finally {
                manualRefreshing = false
                showRefreshingDialog = false
            }
        }
    }
    val authLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {}
    fun launchConnection(adapter: EduAdapter, scheduleId: Int, bindingId: String? = null) {
        val intent = if (adapter.source == EduAdapterSource.XIQUEER) {
            Intent(context, EduImportActivity::class.java)
                .putExtra("edu_adapter", adapter.toIntentKey())
                .putExtra(XiqueerRefreshTargetExtra, scheduleId)
                .putExtra(XiqueerReconnectBindingExtra, bindingId)
        } else SwuUnifiedAuthActivity.intent(context, adapter, scheduleId)
        authLauncher.launch(intent)
    }
    val saved = profile
    if (saved != null) {
        val repository = (context.applicationContext as CourseScheduleApp).repository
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
                    launchConnection(it, saved.scheduleId, saved.bindingId)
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
                adapters == null -> "正在检查学校支持状态"
                else -> "该入口已更新，请退出后重新选择学校"
            },
            onRetryCatalog = { retry++ }
        )
    } else if (adapters != null && catalogError == null) {
        EduSchoolPickerScreen(
            state = state,
            backdrop = backdrop,
            availableAdapters = adapters,
            onSelect = { selected ->
                launchConnection(selected, state.config.id)
            }
        )
    } else {
        Box(Modifier.fillMaxSize().padding(top = detailContentTopPadding()), contentAlignment = Alignment.Center) {
            if (catalogError == null) CircularProgressIndicator()
            else Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(catalogError!!)
                SettingsActionButton("重新加载", backdrop, onClick = { retry++ })
            }
        }
    }
    if (showRefreshingDialog) LiquidAlertDialog(
        title = "正在更新适配器",
        message = "正在获取最新适配列表，完成后会重新检查可用于自动刷新的学校。",
        actions = listOf(
            LiquidAlertAction("后台继续", LiquidAlertActionStyle.Secondary) {
                showRefreshingDialog = false
            }
        ),
        config = state.config,
        onDismissRequest = { showRefreshingDialog = false }
    )
    adapterRefreshMessage?.let { result ->
        LiquidAlertDialog(
            title = "适配器刷新结果",
            message = result,
            actions = listOf(LiquidAlertAction("知道了", LiquidAlertActionStyle.Primary) {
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
        }.onFailure { message = "设置保存失败，请重试" }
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
                targetMessage = failure.message ?: "目标课表设置失败，请重试"
            } finally {
                switchingTarget = false
            }
        }
    }
    val lastRefresh = remember(profile.lastRefreshAt) {
        if (profile.lastRefreshAt <= 0) "尚未刷新"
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
                                image.asImageBitmap(), "个人头像", Modifier.fillMaxSize(), contentScale = ContentScale.Crop
                            ) else Icon(
                                MiuixIcons.ContactsCircle, "默认头像", Modifier.size(54.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(profile.schoolName, style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold, color = foreground)
                        Text(
                            profile.connection.label,
                            style = MaterialTheme.typography.bodyMedium, color = foreground.copy(alpha = 0.62f)
                        )
                        DialogLiquidButton(
                            backdrop = backdrop,
                            label = "编辑头像",
                            onClick = { avatarLauncher.launch("image/*") },
                            modifier = Modifier.widthIn(min = 96.dp).height(32.dp),
                            monochromeNeutral = true
                        )
                    }
                    SettingsDivider()
                    SettingsInfoRow("教务系统", profile.adapterName)
                }
            }
            item(key = "refresh") {
                GlassPreferenceSection("课表更新") {
                    SettingsGroup(backdrop, state.config, Modifier.fillMaxWidth()) {
                        SleepDownLiquidDropdownPreference(
                            items = schedules.map { it.name },
                            selectedIndex = targetIndex,
                            title = "将自动刷新应用于",
                            summary = targetMessage ?: when {
                                scheduleProfiles == null -> "正在读取课表"
                                schedules.isEmpty() -> "创建课表后可选择"
                                targetUnavailable -> "请选择要更新的课表"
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
                            SettingsInfoRow("后台检查", if (profile.connection == RefreshConnection.BrowserOnly)
                                "可在教务页面手动核对" else "连接验证后恢复")
                        } else SleepDownLiquidDropdownPreference(
                            items = AutoRefreshFrequency.options,
                            selectedIndex = AutoRefreshFrequency.selectedIndex(profile.automatic, profile.frequencyMinutes, profile.checkOnOpen),
                            title = "自动刷新",
                            summary = when {
                                !profile.automatic -> "使用下方按钮检查课表"
                                profile.checkOnOpen -> "应用进入前台时检查，有变动时提醒确认"
                                else -> "系统在有网时定期检查，有变动时提醒确认"
                            },
                            backdrop = backdrop,
                            config = state.config,
                            modifier = Modifier.fillMaxWidth(),
                            insideMargin = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                            enabled = !switchingTarget,
                            onSelectedIndexChange = { index ->
                                updateProfile { AutoRefreshFrequency.applySelection(it, index) }
                            }
                        )
                        SettingsDivider()
                        SettingsInfoRow("最近成功检查", lastRefresh)
                        Column(
                            Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SettingsActionButton(
                                if (hasPendingReview) "核对课表变化"
                                else if (refreshing) "正在检查…"
                                else if (profile.connection == RefreshConnection.BrowserOnly) "打开教务核对"
                                else if (!profile.canCheckInBackground) "重新验证连接"
                                else "立即检查课表",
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
                GlassPreferenceSection("登录与连接") {
                    SettingsGroup(backdrop, state.config, Modifier.fillMaxWidth()) {
                        profile.xiqueer?.let {
                            SettingsInfoRow("学期", it.term.name)
                            SettingsDivider()
                        }
                        if (!targetUnavailable) {
                            SettingsNavigationRow(
                                title = "重新验证连接",
                                subtitle = when {
                                    !reconnectAvailable -> connectionStatus
                                    profile.xiqueer != null -> "重新登录喜鹊儿并验证课表"
                                    else -> "前往学校教务页重新登录并验证"
                                },
                                enabled = !busy,
                                onClick = { if (reconnectAvailable) onReconnect() else onRetryCatalog() }
                            )
                            SettingsDivider()
                            if (profile.bindingId != null && profile.xiqueer == null) {
                                SettingsNavigationRow(
                                    title = "打开教务页面",
                                    subtitle = if (reconnectAvailable) "手动打开教务页拉取课表并对比差异" else connectionStatus,
                                    enabled = !busy,
                                    onClick = { if (reconnectAvailable) onManualRefresh() else onRetryCatalog() }
                                )
                                SettingsDivider()
                            }
                        }
                        if (profile.xiqueer != null) {
                            SettingsInfoRow("登录会话", "登录失效时，重新连接喜鹊儿即可恢复检查。")
                        } else {
                            SettingsInfoRow("校园网络", "部分学校需要连接校园网或校园 VPN 才能访问教务系统；登录状态失效时请重新登录。")
                        }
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
            "退出登录", contentBackdrop, glowing = true, destructive = true,
            onClick = { showLogout = true },
            enabled = !busy,
            modifier = Modifier.align(Alignment.BottomCenter).imePadding().navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 18.dp).fillMaxWidth()
        )
    }
    cropUri?.let { uri ->
        AutoRefreshAvatarCropDialog(
            uri = Uri.parse(uri), show = cropVisible, config = state.config, backdrop = backdrop,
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
                    throw IllegalStateException("头像保存失败，请重试")
                }
            }
        )
    }
    if (showLogout) LiquidAlertDialog(
        title = "退出自动刷新登录？",
        message = "将清除本机保存的登录状态与头像，已导入的课表不受影响。",
        actions = listOf(
            LiquidAlertAction("取消", LiquidAlertActionStyle.Cancel) { showLogout = false },
            LiquidAlertAction("退出登录", LiquidAlertActionStyle.Destructive) {
                scope.launch {
                    try {
                        AutoRefreshScheduleCoordinator.logout(context)
                        deleteStoredAvatar(context.filesDir, profile.avatarPath)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        refreshResultMessage = "退出教务登录失败，请重试"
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
            title = "课表刷新结果",
            message = result,
            actions = listOf(LiquidAlertAction("知道了", LiquidAlertActionStyle.Primary) {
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
