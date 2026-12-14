package com.xiaomanjun.sleepdownschedule.feature.backup

import com.xiaomanjun.sleepdownschedule.data.repository.scheduleData
import android.net.Uri
import android.provider.DocumentsContract
import android.text.format.Formatter
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownSecondaryPageList
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.*
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.identity.AppIdentity
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentBottomPadding
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.*
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentTopPadding
import com.xiaomanjun.sleepdownschedule.ui.settings.GlassPreferenceSection
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsActionButton
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsActionRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsDivider
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsGroup
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsInfoRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsNavigationRow
import java.io.File
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertDialog

private data class BackupRestorePreviewState(
    val archive: DecodedBackupArchive,
    val operationId: String,
    val report: BackupPreviewReport
)

private data class BackupGuidePage(
    val iconRes: Int,
    val title: String,
    val message: String,
    val tint: Color? = null,
)

/** Settings-facing SAF bridge. Selecting and previewing a backup never mutates app data. */
@Composable
fun BackupRestoreSettingsScreen(
    state: AppState,
    backdrop: Backdrop?,
    onOpenPreview: (Uri) -> Unit = {},
    onOpenWebDav: () -> Unit = {}
) {
    val context = LocalContext.current
    val app = remember(context) { context.applicationContext }
    val scope = rememberCoroutineScope()
    val topPadding = detailContentTopPadding()
    val documentExport = remember(app) { BackupDocumentExport(File(app.cacheDir, "backup_exports")) }
    var preparedBackupName by rememberSaveable { mutableStateOf<String?>(null) }
    var busyLabel by remember { mutableStateOf<String?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }

    fun showFailure(title: String, guidance: String, error: Throwable) {
        Log.e("SleepDownBackup", title, error)
        statusIsError = true
        val detail = error.message?.take(240)?.takeIf { it.isNotBlank() }
        statusMessage = "$title${detail?.let { "：$it" }.orEmpty()}。$guidance"
    }

    val exportLauncher = rememberLauncherForActivityResult(
        // A generic octet-stream makes some OEM document providers force a `.bin` suffix even
        // when the suggested display name ends in `.sleepdown`.
        contract = ActivityResultContracts.CreateDocument(BackupDocumentMimeType)
    ) { destination ->
        val prepared = preparedBackupName
        preparedBackupName = null
        scope.launch {
            if (destination == null) {
                prepared?.let { withContext(Dispatchers.IO) { documentExport.discard(it) } }
                busyLabel = null
                return@launch
            }
            busyLabel = "正在保存并校验备份…"
            statusMessage = null
            statusIsError = false
            var saved = false
            try {
                val bytes = withContext(Dispatchers.IO) {
                    checkNotNull(prepared) { "待保存的备份已失效，请重新点击保存" }
                    Log.i("SleepDownBackup", "Local export saving; provider=${destination.authority}")
                    documentExport.save(
                        prepared,
                        openDestination = { app.contentResolver.openOutputStream(destination, "wt") },
                        readDestination = { app.contentResolver.openInputStream(destination) }
                    )
                }
                saved = true
                Log.i("SleepDownBackup", "Local export verified; bytes=$bytes")
                statusMessage = "备份已保存（${Formatter.formatFileSize(app, bytes)}）。应用里的课表和设置没有变化。"
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                showFailure(
                    title = "备份没有保存成功",
                    guidance = "请重新选择保存位置，并确认设备还有足够的可用空间",
                    error = error
                )
            } finally {
                withContext(NonCancellable + Dispatchers.IO) {
                    // This URI is the new document just returned by CreateDocument, never an imported backup.
                    if (!saved) runCatching { DocumentsContract.deleteDocument(app.contentResolver, destination) }
                    prepared?.let { documentExport.discard(it) }
                }
                busyLabel = null
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { source ->
        source?.let(onOpenPreview)
    }

    SleepDownSecondaryPageList(
        contentTopPadding = topPadding,
        contentBottomPadding = detailContentBottomPadding(),
    ) {
        item(key = "backup-scope") {
            BackupGuideCarousel(
                sectionTitle = "备份内容",
                pages = listOf(
                    BackupGuidePage(
                        R.drawable.ic_material_event,
                        "全部课表与课程",
                        "包含全部课表、课程、上课周次、节次时间及自定义作息。",
                        tint = Color(0xFF4B8DFF),
                    ),
                    BackupGuidePage(
                        R.drawable.ic_material_settings_backup_restore,
                        "个性化设置",
                        "包含卡片样式、外观主题、首页布局、课程提醒、AI 设置与小组件样式。",
                        tint = Color(0xFF8C78E8),
                    ),
                    BackupGuidePage(
                        R.drawable.ic_material_photo_library,
                        "图片与导入记录",
                        "包含正在使用的课表与小组件壁纸、AI 助理图片及 AI 导入历史。",
                        tint = Color(0xFF39A89A),
                    ),
                    BackupGuidePage(
                        R.drawable.ic_material_verified_user,
                        "敏感信息留在本机",
                        "API Key、教务登录状态与系统权限不会被备份。备份文件未加密，请勿分享给他人。",
                        tint = Color(0xFFE09B3F),
                    )
                ),
                backdrop = backdrop,
                config = state.config
            )
        }
        item(key = "backup-actions") {
            GlassPreferenceSection("本地备份") {
                SettingsGroup(backdrop = backdrop, config = state.config, modifier = Modifier.fillMaxWidth()) {
                    SettingsActionRow(
                        title = "导出备份",
                        subtitle = "将当前课表与设置导出为 .sleepdown 文件",
                        buttonText = "保存",
                        iconRes = R.drawable.ic_share_schedule,
                        backdrop = backdrop,
                        onClick = {
                            if (busyLabel == null && preparedBackupName == null) {
                                busyLabel = "正在整理并检查备份…"
                                statusMessage = null
                                statusIsError = false
                                scope.launch {
                                    var prepared: String? = null
                                    var pickerOpened = false
                                    try {
                                        withContext(Dispatchers.IO) {
                                            val archive = BackupExportService(app, app.scheduleData.database).export()
                                            prepared = documentExport.prepare(archive)
                                        }
                                        Log.i("SleepDownBackup", "Local export prepared and validated")
                                        preparedBackupName = prepared
                                        exportLauncher.launch(defaultBackupFileName())
                                        pickerOpened = true
                                    } catch (error: CancellationException) {
                                        throw error
                                    } catch (error: Exception) {
                                        showFailure("无法生成备份", "尚未创建导出文件，现有数据没有变化", error)
                                    } finally {
                                        if (!pickerOpened) {
                                            preparedBackupName = null
                                            withContext(NonCancellable + Dispatchers.IO) {
                                                prepared?.let { documentExport.discard(it) }
                                            }
                                        }
                                        busyLabel = null
                                    }
                                }
                            }
                        }
                    )
                    SettingsDivider()
                    SettingsActionRow(
                        title = "从备份恢复",
                        subtitle = "选择备份文件后可先预览内容，确认前不会修改当前数据",
                        buttonText = "选择",
                        iconRes = R.drawable.ic_download,
                        backdrop = backdrop,
                        onClick = {
                            if (busyLabel == null) importLauncher.launch(arrayOf("*/*"))
                        }
                    )
                }
            }
        }
        item(key = "webdav") {
            GlassPreferenceSection("WebDAV 备份") {
                SettingsGroup(backdrop, state.config, Modifier.fillMaxWidth()) {
                    SettingsNavigationRow("远端备份与恢复", "连接个人网盘或 NAS，管理手动与自动备份", onClick = onOpenWebDav)
                }
            }
        }
        if (busyLabel != null || statusMessage != null) {
            item(key = "backup-status") {
                BackupTaskStatusSection(
                    busyLabel = busyLabel,
                    statusMessage = statusMessage,
                    statusIsError = statusIsError,
                    backdrop = backdrop,
                    config = state.config
                )
            }
        }
    }
}

@Composable
fun BackupRestorePreviewScreen(
    state: AppState,
    backdrop: Backdrop?,
    source: Uri
) {
    val context = LocalContext.current
    val app = remember(context) { context.applicationContext }
    val scope = rememberCoroutineScope()
    val topPadding = detailContentTopPadding()
    var busyLabel by remember(source) { mutableStateOf<String?>("正在检查备份文件…") }
    var statusMessage by remember(source) { mutableStateOf<String?>(null) }
    var statusIsError by remember(source) { mutableStateOf(false) }
    var preview by remember(source) { mutableStateOf<BackupRestorePreviewState?>(null) }
    var showReplaceConfirmation by remember(source) { mutableStateOf(false) }

    fun showFailure(title: String, guidance: String, error: Throwable) {
        Log.e("SleepDownBackup", title, error)
        statusIsError = true
        statusMessage = "$title。$guidance"
    }

    LaunchedEffect(source) {
        preview = null
        showReplaceConfirmation = false
        busyLabel = "正在检查备份文件…"
        statusMessage = null
        statusIsError = false
        runCatching {
            withContext(Dispatchers.IO) {
                val input = context.contentResolver.openInputStream(source)
                    ?: error("系统未能打开备份文件")
                val archive = input.use { BackupCodec.decode(it) }
                AppIdentity.requireTrustedBackupSource(
                    archive.manifest.sourcePackageName,
                    app.packageName
                )
                val operationId = newBackupRestoreOperationId()
                val restoreService = BackupRestoreService(app, app.scheduleData.database)
                val existing = restoreService.readTargetSnapshot()
                val plan = BackupImportPlanBuilder.build(archive, operationId, existing)
                BackupRestorePreviewState(
                    archive = archive,
                    operationId = operationId,
                    report = BackupPreviewReportBuilder.build(archive, plan)
                )
            }
        }.onSuccess { nextPreview ->
            preview = nextPreview
        }.onFailure { error ->
            if (error is CancellationException) throw error
            showFailure(
                title = "无法读取这份备份",
                guidance = "它可能不是 SleepDown 备份、文件不完整，或来自暂不支持的版本；你现有的数据没有变化",
                error = error
            )
        }
        busyLabel = null
    }

    fun restorePreview(previewState: BackupRestorePreviewState) {
        // Claim the submission before launch/recomposition, including callbacks retained by the
        // closing confirmation dialog. A delayed callback must not reuse an already handled preview.
        if (busyLabel != null || preview !== previewState) return
        busyLabel = "正在恢复，请不要关闭应用…"
        showReplaceConfirmation = false
        scope.launch {
            statusMessage = null
            statusIsError = false
            try {
                // Read the latest target again immediately before Replace, because data may have
                // changed after this preview was created.
                val result = BackupRestoreService(app, app.scheduleData.database).restore(
                    archive = previewState.archive,
                    operationId = previewState.operationId,
                    replaceConfirmed = true
                )
                preview = null
                val warningSuffix = if (result.warnings.isEmpty()) {
                    ""
                } else {
                    "，另有 ${result.warnings.size} 项内容需在恢复后核对"
                }
                statusMessage = "恢复完成$warningSuffix。"
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                showFailure(
                    title = "恢复没有完成",
                    guidance = "请重新打开 SleepDown 查看结果，未完成的恢复会自动继续处理。",
                    error = error
                )
            } finally {
                busyLabel = null
            }
        }
    }

    SleepDownSecondaryPageList(
        contentTopPadding = topPadding,
        contentBottomPadding = detailContentBottomPadding(),
    ) {
        if (busyLabel != null || statusMessage != null) {
            item(key = "backup-preview-status") {
                BackupTaskStatusSection(
                    busyLabel = busyLabel,
                    statusMessage = statusMessage,
                    statusIsError = statusIsError,
                    backdrop = backdrop,
                    config = state.config
                )
            }
        }
        preview?.let { previewState ->
            item(key = "backup-preview-content") {
                BackupPreviewContent(
                    preview = previewState,
                    backdrop = backdrop,
                    config = state.config,
                    canRestore = busyLabel == null,
                    onConfirm = {
                        if (busyLabel == null && preview === previewState) showReplaceConfirmation = true
                    }
                )
            }
        }
    }

    val previewState = preview
    if (showReplaceConfirmation && previewState != null && busyLabel == null) {
        val report = previewState.report
        val replacementMessage = if (report.requiresExplicitReplaceConfirmation) {
            "确认后将替换当前课表、设置及相关图片，且无法撤销。API Key、登录状态与系统权限不受影响。"
        } else {
            "确认后将把这份备份中的课表、设置与图片恢复到应用。"
        }
        LiquidAlertDialog(
            title = if (report.requiresExplicitReplaceConfirmation) {
                "要用这份备份替换当前数据吗？"
            } else {
                "要恢复这份备份吗？"
            },
            message = replacementMessage,
            actions = listOf(
                LiquidAlertAction("返回检查", LiquidAlertActionStyle.Cancel) {
                    showReplaceConfirmation = false
                },
                LiquidAlertAction(
                    if (report.requiresExplicitReplaceConfirmation) "替换并恢复" else "确认恢复",
                    if (report.requiresExplicitReplaceConfirmation) LiquidAlertActionStyle.Destructive
                    else LiquidAlertActionStyle.Primary
                ) {
                    showReplaceConfirmation = false
                    restorePreview(previewState)
                }
            ),
            config = state.config,
            onDismissRequest = { showReplaceConfirmation = false }
        )
    }
}

@Composable
private fun BackupTaskStatusSection(
    busyLabel: String?,
    statusMessage: String?,
    statusIsError: Boolean,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity
) {
    GlassPreferenceSection("当前进度") {
        SettingsGroup(backdrop = backdrop, config = config, modifier = Modifier.fillMaxWidth()) {
            busyLabel?.let { label ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    Text(label, style = MaterialTheme.typography.bodyMedium)
                }
            }
            statusMessage?.let { message ->
                if (busyLabel != null) SettingsDivider()
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = if (statusIsError) "需要处理" else "已完成",
                        style = MaterialTheme.typography.titleSmall,
                        color = if (statusIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (statusIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun BackupPreviewContent(
    preview: BackupRestorePreviewState,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity,
    canRestore: Boolean,
    onConfirm: () -> Unit
) {
    val report = preview.report
    val visibleWarnings = report.warnings
        .filterNot { it.code == BackupImportWarningCode.MISSING_ASSET }
        .distinctBy { it.code }
    val nonMigratableItems = report.nonMigratableItems
        .map(String::trim)
        .filter(String::isNotEmpty)
        .distinct()
        .filterNot { item ->
            item.contains("小组件") && visibleWarnings.any {
                it.code == BackupImportWarningCode.WIDGET_INSTANCE_REQUIRES_REBUILD
            }
        }
    val hasAttentionItems = report.missingAssetCount > 0 ||
        visibleWarnings.isNotEmpty() || nonMigratableItems.isNotEmpty()
    val contentPages = listOf(
        BackupGuidePage(
            R.drawable.ic_material_restore,
            "备份来源",
            "来自 SleepDown ${report.sourceAppVersionName}，保存于 ${formatBackupCreatedAt(report.createdAt)}。",
            tint = Color(0xFF4F8EE8)
        ),
        BackupGuidePage(
            R.drawable.ic_material_event,
            "课表与作息",
            "${report.scheduleCount} 份课表、${report.courseCount} 门课程、${report.periodSchemeCount} 套作息，共 ${report.periodCount} 个节次。",
            tint = Color(0xFF45A36B)
        ),
        BackupGuidePage(
            R.drawable.ic_material_settings_backup_restore,
            "助手与小组件",
            "包含 ${report.agentSessionCount} 天助手会话、${report.agentMessageCount} 条消息和 ${report.widgetAppearanceCount} 份小组件样式。",
            tint = Color(0xFF8A72D6)
        ),
        BackupGuidePage(
            R.drawable.ic_material_photo_library,
            "壁纸与图片",
            if (report.missingAssetCount == 0) {
                "${report.presentAssetCount} 张壁纸或图片都可以恢复。"
            } else {
                "${report.presentAssetCount} 张可以恢复，${report.missingAssetCount} 张在备份中找不到。"
            },
            tint = Color(0xFFE28A45)
        )
    )
    val checkPages = buildList {
        add(
            BackupGuidePage(
                R.drawable.ic_material_verified_user,
                if (!hasAttentionItems) "检查完成，可以恢复" else "检查完成，有内容需留意",
                if (!hasAttentionItems) {
                    "备份文件完整，可以继续恢复。"
                } else {
                    "课表和设置可以恢复；其余提示请左右滑动查看。"
                },
                tint = Color(0xFF43A36F),
            )
        )
        if (report.missingAssets.isNotEmpty()) {
            add(
                BackupGuidePage(
                    R.drawable.ic_material_photo_library,
                    "部分图片会跳过",
                    report.missingAssets
                        .map { backupAssetPurposeLabel(it.purpose) }
                        .distinct()
                        .joinToString("、", postfix = "在备份中找不到，其余内容仍可恢复。"),
                    tint = Color(0xFFE26D5A)
                )
            )
        }
        visibleWarnings.forEach { warning ->
            add(
                BackupGuidePage(
                    R.drawable.ic_material_settings_backup_restore,
                    "恢复提示",
                    userFacingBackupWarning(warning),
                    tint = Color(0xFFD99A36),
                )
            )
        }
        nonMigratableItems.forEachIndexed { index, item ->
            add(
                BackupGuidePage(
                    R.drawable.ic_material_verified_user,
                    "恢复后需要重新设置",
                    item,
                    tint = if (index % 2 == 0) Color(0xFF5A86D6) else Color(0xFF7B72D2),
                )
            )
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        BackupGuideCarousel("备份里有什么", contentPages, backdrop, config)
        BackupGuideCarousel("恢复前检查", checkPages, backdrop, config)
        GlassPreferenceSection("准备恢复") {
            SettingsGroup(backdrop = backdrop, config = config, modifier = Modifier.fillMaxWidth()) {
                SettingsInfoRow(
                    "用这份备份恢复",
                    if (report.requiresExplicitReplaceConfirmation) {
                        "点击「继续恢复」后还会再确认一次，确认后将使用这份备份替换当前数据。"
                    } else {
                        "点击「继续恢复」后还会再确认一次，确认后将恢复备份内容。"
                    }
                )
                SettingsDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    if (canRestore) {
                        SettingsActionButton(
                            label = "继续恢复",
                            backdrop = backdrop,
                            onClick = onConfirm,
                            modifier = Modifier.fillMaxWidth(),
                            destructive = true
                        )
                    } else {
                        Text("正在恢复，请稍候…", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun BackupGuideCarousel(
    sectionTitle: String,
    pages: List<BackupGuidePage>,
    backdrop: Backdrop?,
    config: ScheduleConfigEntity
) {
    if (pages.isEmpty()) return
    val pagerState = rememberPagerState(pageCount = { pages.size })
    GlassPreferenceSection(sectionTitle) {
        SettingsGroup(backdrop = backdrop, config = config, modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(272.dp)
                ) { pageIndex ->
                    val page = pages[pageIndex]
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 22.dp, vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            painter = painterResource(page.iconRes),
                            contentDescription = null,
                            modifier = Modifier.size(52.dp),
                            tint = page.tint ?: MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = page.title,
                            modifier = Modifier.padding(top = 15.dp),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = page.message,
                            modifier = Modifier.padding(top = 7.dp),
                            style = if (page.message.length > 56) {
                                MaterialTheme.typography.bodySmall
                            } else {
                                MaterialTheme.typography.bodyMedium
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                SleepDownPagerIndicator(
                    pagerState = pagerState,
                    pageCount = pages.size,
                    modifier = Modifier.padding(bottom = 12.dp),
                    backdrop = backdrop,
                )
            }
        }
    }
}

private fun formatBackupCreatedAt(value: String): String = runCatching {
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        .withZone(ZoneId.systemDefault())
        .format(Instant.parse(value))
}.getOrDefault(value)

private fun defaultBackupFileName(): String =
    "SleepDown-Backup-${SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())}.sleepdown"

private fun backupAssetPurposeLabel(purpose: String): String = when (purpose) {
    BackupAssetPurpose.SCHEDULE_WALLPAPER -> "课表壁纸"
    BackupAssetPurpose.WIDGET_WALLPAPER -> "小组件壁纸"
    BackupAssetPurpose.AGENT_ATTACHMENT -> "助手图片"
    BackupAssetPurpose.AI_IMPORT_HISTORY_CONTEXT -> "AI 导入记录中的文件"
    BackupAssetPurpose.AI_IMPORT_SCREENSHOT -> "AI 导入截图"
    else -> "相关图片或文件"
}

private fun userFacingBackupWarning(warning: BackupImportWarning): String = when (warning.code) {
    BackupImportWarningCode.MISSING_ASSET -> "有图片或文件已找不到，恢复时会自动跳过"
    BackupImportWarningCode.WIDGET_INSTANCE_REQUIRES_REBUILD ->
        "小组件样式会保留，但桌面上的小组件需要重新添加"
    BackupImportWarningCode.NO_ACTIVE_SCHEDULE_SELECTED ->
        "备份没有标记当前课表，恢复后会自动选中第一份课表"
}

private const val BackupDocumentMimeType = "application/vnd.sleepdown"
