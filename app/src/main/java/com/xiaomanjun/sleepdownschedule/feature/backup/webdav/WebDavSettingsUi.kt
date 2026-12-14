package com.xiaomanjun.sleepdownschedule.feature.backup.webdav

import com.xiaomanjun.sleepdownschedule.data.repository.scheduleData
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownSecondaryPageList
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.kyant.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.AppState
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentBottomPadding
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.*
import com.xiaomanjun.sleepdownschedule.ui.scaffold.detailContentTopPadding
import com.xiaomanjun.sleepdownschedule.ui.settings.GlassPreferenceCategory
import com.xiaomanjun.sleepdownschedule.ui.settings.GlassPreferenceSection
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsDivider
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsGroup
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsNavigationRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsTextFieldRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SettingsToggleRow
import com.xiaomanjun.sleepdownschedule.ui.settings.SleepDownLiquidDropdownPreference
import com.xiaomanjun.sleepdownschedule.feature.backup.*
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.*
import com.xiaomanjun.sleepdownschedule.ui.designsystem.DialogCapsuleField
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertDialog

@Composable
internal fun WebDavSettingsScreen(state: AppState, backdrop: Backdrop?, onOpenPreview: (Uri) -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext
    val scope = rememberCoroutineScope()
    var address by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    // Deliberately not rememberSaveable: no credentials in saved-instance-state bundles.
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var loaded by remember { mutableStateOf(false) }
    var savedConnection by remember { mutableStateOf<WebDavConnection?>(null) }
    val connectionSaved = savedConnection != null
    var editingConnection by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val automation by WebDavAutomation.state.collectAsState()
    var files by remember { mutableStateOf<List<WebDavEntry>>(emptyList()) }
    var listed by remember { mutableStateOf(false) }
    var filename by remember { mutableStateOf("SleepDown-${LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))}.sleepdown") }
    var job by remember { mutableStateOf<Job?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var overwrite by remember { mutableStateOf<WebDavEntry?>(null) }
    val editable = loaded && busy == null

    LaunchedEffect(Unit) {
        try {
            withContext(Dispatchers.IO) { WebDavCredentials.read(context) }?.let {
                address = it.address; username = it.username; password = it.password
                savedConnection = it
            }
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            message = "无法解密已保存的连接，请重新填写。"
        } finally { loaded = true }
        WebDavAutomation.load(context)
    }

    fun connection() = WebDavConnection(address.trim(), username, password)
    fun runTask(label: String, settings: WebDavConnection? = savedConnection, action: suspend (WebDavClient) -> Unit) {
        if (!editable) return
        val target = settings ?: return
        busy = label; message = null
        job = scope.launch {
            try {
                val client = WebDavClient(target)
                action(client)
            } catch (cancelled: CancellationException) {
                message = "已取消。远端提交结果如未收到确认，请刷新列表核对。"
                throw cancelled
            } catch (error: Exception) {
                // Do not log server responses, URLs, authentication material or provider exceptions.
                message = (error as? WebDavFailure)?.reason?.message ?: "操作未完成，请检查连接与本机存储后重试。"
            } finally { busy = null; job = null }
        }
    }
    fun connect() {
        val candidate = connection()
        runTask("正在验证连接…", candidate) { client ->
            val remoteFiles = client.list()
            withContext(Dispatchers.IO) { WebDavCredentials.save(context, candidate) }
            savedConnection = candidate
            files = remoteFiles; listed = true
            message = "连接成功"
            passwordVisible = false
            focusManager.clearFocus()
            editingConnection = false
        }
    }
    fun upload(existing: WebDavEntry? = null) {
        val name = existing?.name ?: filename.trim()
        if (!WebDavClient.validName(name)) { message = "请输入不含斜杠的 .sleepdown 文件名"; return }
        runTask("正在生成并上传备份…") { client ->
            val temporary = withContext(Dispatchers.IO) { File.createTempFile("webdav-upload-", ".sleepdown", context.cacheDir) }
            try {
                val archive = BackupExportService(app, app.scheduleData.database).export()
                withContext(Dispatchers.IO) { temporary.writeVerifiedBackup(archive) }
                currentCoroutineContext().ensureActive()
                val uploadedEtag = client.upload(temporary, name, overwrite = existing != null, etag = existing?.etag)
                WebDavAutomation.update(context) { it.copy(lastUploadAt = System.currentTimeMillis(), lastUploadedName = name, lastUploadedEtag = uploadedEtag) }
                message = "上传完成：$name"
                // A list failure must not misreport a completed commit as a failed upload.
                files = try { client.list().also { listed = true } } catch (error: Exception) {
                    if (error is CancellationException) throw error
                    message = "备份已上传，列表刷新失败，可稍后重试。"; files
                }
            } catch (error: WebDavFailure) {
                if (error.reason == WebDavFailure.Reason.COLLISION) {
                    files = client.list(); listed = true
                    overwrite = files.firstOrNull { it.name == name }
                    message = "远端已有同名备份，请确认覆盖或更换名称。"
                } else throw error
            } finally { withContext(NonCancellable + Dispatchers.IO) { temporary.delete() } }
        }
    }
    fun download(entry: WebDavEntry) = runTask("正在下载并校验备份…") { client ->
        val temporary = withContext(Dispatchers.IO) {
            val directory = File(context.cacheDir, "webdav").apply { mkdirs() }
            directory.listFiles()?.filter { it.isFile && System.currentTimeMillis() - it.lastModified() > 86_400_000L }
                ?.forEach { it.delete() }
            File.createTempFile("restore-", ".sleepdown", directory)
        }
        var handedOff = false
        try {
            client.download(entry, temporary)
            // The shared preview verifies this private file on IO before allowing restore.
            currentCoroutineContext().ensureActive()
            onOpenPreview(FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", temporary))
            WebDavAutomation.acknowledge(context, entry)
            handedOff = true
        } finally { if (!handedOff) withContext(NonCancellable + Dispatchers.IO) { temporary.delete() } }
    }

    fun cancelConnectionEdit() {
        job?.cancel()
        address = savedConnection?.address.orEmpty()
        username = savedConnection?.username.orEmpty()
        password = savedConnection?.password.orEmpty()
        passwordVisible = false
        message = null
        editingConnection = false
        focusManager.clearFocus()
    }
    BackHandler(enabled = editingConnection && connectionSaved) { cancelConnectionEdit() }
    Crossfade(
        targetState = when { !loaded -> 0; editingConnection || !connectionSaved -> 1; else -> 2 },
        animationSpec = tween(300), label = "webdav-login",
        modifier = Modifier.fillMaxSize()
    ) { page ->
        if (page == 0) {
            Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (page == 1) {
            SleepDownSecondaryPageList(contentTopPadding = detailContentTopPadding(),
                contentBottomPadding = detailContentBottomPadding(), modifier = Modifier.imePadding()) {
                item {
                    GlassPreferenceSection("连接 WebDAV") {
                        GlassPreferenceCategory("输入网盘或 NAS 的 WebDAV 连接信息")
                        SettingsGroup(backdrop, state.config, Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                WebDavConnectionField("文件夹地址", address, { address = it }, state.config,
                                    enabled = editable, placeholder = "https://…/备份/", keyboardType = KeyboardType.Uri,
                                    imeAction = ImeAction.Next,
                                    keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }))
                                WebDavConnectionField("用户名", username, { username = it }, state.config,
                                    enabled = editable, placeholder = "用户名", keyboardType = KeyboardType.Ascii,
                                    imeAction = ImeAction.Next,
                                    keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }))
                                WebDavConnectionField("密码 / 应用密码", password, { password = it }, state.config,
                                    enabled = editable, placeholder = "密码 / 应用密码", keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Done,
                                    keyboardActions = KeyboardActions(onDone = {
                                        if (editable && address.isNotBlank()) { focusManager.clearFocus(); connect() }
                                    }),
                                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                    trailingContent = {
                                        IconButton(onClick = { passwordVisible = !passwordVisible }, enabled = editable,
                                            modifier = Modifier.size(48.dp)) {
                                            Icon(if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                contentDescription = if (passwordVisible) "隐藏密码" else "显示密码")
                                        }
                                    })
                                Button(onClick = { focusManager.clearFocus(); connect() },
                                    enabled = editable && address.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                                    Text(busy ?: "连接并保存")
                                }
                                if (busy != null) TextButton(onClick = { job?.cancel() }) { Text("取消连接") }
                                else if (connectionSaved) TextButton(onClick = { cancelConnectionEdit() }) { Text("返回备份") }
                            }
                        }
                        GlassPreferenceCategory("验证成功后保存，密码仅加密存储在本机")
                        message?.let { GlassPreferenceCategory(it) }
                    }
                }
            }
        } else {
            SleepDownSecondaryPageList(contentTopPadding = detailContentTopPadding(),
                contentBottomPadding = detailContentBottomPadding()) {
                item {
                    GlassPreferenceSection("WebDAV 连接") {
                        SettingsGroup(backdrop, state.config, Modifier.fillMaxWidth()) {
                            SettingsNavigationRow(if (connectionSaved) "连接设置" else "配置连接",
                                savedConnection?.address ?: "填写地址、用户名和密码后连接", enabled = editable,
                                onClick = {
                                    address = savedConnection?.address.orEmpty()
                                    username = savedConnection?.username.orEmpty()
                                    password = savedConnection?.password.orEmpty()
                                    passwordVisible = false
                                    message = null; editingConnection = true
                                })
                        }
                        GlassPreferenceCategory("备份内容与本地导出一致（不含 API Key、WebDAV 密码与账号登录状态）。备份文件未加密，请妥善保管。")
                        if (savedConnection?.address?.startsWith("http://", true) == true)
                            GlassPreferenceCategory("当前为 HTTP 连接，传输未加密，建议使用 HTTPS")
                    }
                }
                if (connectionSaved) {
                item {
                    GlassPreferenceSection("自动备份与恢复") {
                        SettingsGroup(backdrop, state.config, Modifier.fillMaxWidth()) {
                            SettingsToggleRow("自动备份", "联网时按周期自动备份到云端", automation.backup,
                                backdrop, enabled = editable && connectionSaved, onCheckedChange = {
                                    WebDavAutomation.configure(context, it, automation.restoreCheck, automation.intervalHours)
                                })
                            SettingsDivider()
                            SleepDownLiquidDropdownPreference(items = WebDavAutomation.frequencies.map { it.second },
                                selectedIndex = WebDavAutomation.frequencies.indexOfFirst { it.first == automation.intervalHours }.coerceAtLeast(0),
                                title = "备份频率", backdrop = backdrop, config = state.config, enabled = editable && connectionSaved,
                                onSelectedIndexChange = { index -> WebDavAutomation.frequencies.getOrNull(index)?.let {
                                    WebDavAutomation.configure(context, automation.backup, automation.restoreCheck, it.first)
                                } })
                            SettingsDivider()
                            SettingsToggleRow("自动检查云端备份", "发现云端有更新备份时提醒你恢复", automation.restoreCheck,
                                backdrop, enabled = editable && connectionSaved, onCheckedChange = {
                                    WebDavAutomation.configure(context, automation.backup, it, automation.intervalHours)
                                })
                        }
                        GlassPreferenceCategory("自动备份不会清理云端旧文件，可按需在网盘中整理；下方列表随时支持手动选择恢复。")
                        if (automation.status.isNotBlank()) GlassPreferenceCategory(automation.status)
                        automation.pending?.takeIf { automation.restoreCheck }?.let { entry ->
                            SettingsGroup(backdrop, state.config, Modifier.fillMaxWidth()) {
                                SettingsNavigationRow("发现云端备份", entry.name + " · 下载后预览并确认恢复", enabled = editable && connectionSaved,
                                    onClick = { download(entry) })
                            }
                        }
                    }
                }
                item {
                    GlassPreferenceSection("上传当前数据") {
                        SettingsGroup(backdrop, state.config, Modifier.fillMaxWidth()) {
                            SettingsTextFieldRow("文件名", filename, { filename = it }, enabled = editable)
                            SettingsDivider()
                            SettingsNavigationRow("手动上传", "将当前数据上传到云端目录，若同名文件已存在会提示确认覆盖", enabled = editable,
                                onClick = { val existing = files.firstOrNull { it.name == filename.trim() }
                                    if (existing != null) overwrite = existing else upload() })
                        }
                    }
                }
                item {
                    SettingsGroup(backdrop, state.config, Modifier.fillMaxWidth()) {
                        SettingsNavigationRow("远端备份", if (listed) "${files.size} 份 · 点击刷新" else "点击获取列表", enabled = editable,
                            onClick = { runTask("正在获取列表…") { client -> files = client.list(); listed = true; message = "列表已更新" } })
                    }
                }
                items(files, key = { it.name }) { entry ->
                    SettingsGroup(backdrop, state.config, Modifier.fillMaxWidth()) {
                        SettingsNavigationRow(entry.name,
                            listOfNotNull(entry.size?.let { "${it / 1024} KB" }, entry.modified, "下载后检查并确认恢复").joinToString(" · "),
                            enabled = editable, onClick = { download(entry) })
                    }
                }
                }
                item {
                    busy?.let { GlassPreferenceCategory(it); TextButton(onClick = { job?.cancel() }) { Text("取消") } }
                    message?.let { GlassPreferenceCategory(it) }
                }
            }
        }
    }
    overwrite?.let { entry ->
        LiquidAlertDialog(title = "覆盖远端备份？", message = "将用当前数据替换「${entry.name}」。该远端文件原有内容将被覆盖，本机数据不会改变。",
            actions = listOf(LiquidAlertAction("取消", LiquidAlertActionStyle.Cancel) { overwrite = null },
                LiquidAlertAction("覆盖", LiquidAlertActionStyle.Destructive) { overwrite = null; upload(entry) }), config = state.config, onDismissRequest = { overwrite = null })
    }
}

@Composable
private fun WebDavConnectionField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    config: ScheduleConfigEntity,
    enabled: Boolean,
    placeholder: String,
    keyboardType: KeyboardType,
    imeAction: ImeAction,
    keyboardActions: KeyboardActions,
    visualTransformation: VisualTransformation = if (keyboardType == KeyboardType.Password)
        PasswordVisualTransformation() else VisualTransformation.None,
    trailingContent: (@Composable () -> Unit)? = null
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, modifier = Modifier.padding(start = 16.dp),
            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        DialogCapsuleField(value, onValueChange, placeholder, config,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
            keyboardType = keyboardType, enabled = enabled,
            imeAction = imeAction, keyboardActions = keyboardActions,
            visualTransformation = visualTransformation, trailingContent = trailingContent,
            fieldTextColor = MaterialTheme.colorScheme.onSurface)
    }
}
