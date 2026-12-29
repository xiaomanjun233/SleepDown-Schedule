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
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.model.AppState
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.R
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
            message = context.getString(R.string.webdav_decrypt_failed)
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
                message = context.getString(R.string.webdav_cancelled)
                throw cancelled
            } catch (error: Exception) {
                // Do not log server responses, URLs, authentication material or provider exceptions.
                message = (error as? WebDavFailure)?.reason?.message ?: context.getString(R.string.webdav_operation_failed)
            } finally { busy = null; job = null }
        }
    }
    fun connect() {
        val candidate = connection()
        runTask(context.getString(R.string.webdav_connecting), candidate) { client ->
            val remoteFiles = client.list()
            withContext(Dispatchers.IO) { WebDavCredentials.save(context, candidate) }
            savedConnection = candidate
            files = remoteFiles; listed = true
            message = context.getString(R.string.webdav_connected)
            passwordVisible = false
            focusManager.clearFocus()
            editingConnection = false
        }
    }
    fun upload(existing: WebDavEntry? = null) {
        val name = existing?.name ?: filename.trim()
        if (!WebDavClient.validName(name)) { message = context.getString(R.string.webdav_filename_invalid); return }
        runTask(context.getString(R.string.webdav_uploading)) { client ->
            val temporary = withContext(Dispatchers.IO) { File.createTempFile("webdav-upload-", ".sleepdown", context.cacheDir) }
            try {
                val archive = BackupExportService(app, app.scheduleData.database).export()
                withContext(Dispatchers.IO) { temporary.writeVerifiedBackup(archive) }
                currentCoroutineContext().ensureActive()
                val uploadedEtag = client.upload(temporary, name, overwrite = existing != null, etag = existing?.etag)
                WebDavAutomation.update(context) { it.copy(lastUploadAt = System.currentTimeMillis(), lastUploadedName = name, lastUploadedEtag = uploadedEtag) }
                message = context.getString(R.string.webdav_upload_complete, name)
                // A list failure must not misreport a completed commit as a failed upload.
                files = try { client.list().also { listed = true } } catch (error: Exception) {
                    if (error is CancellationException) throw error
                    message = context.getString(R.string.webdav_upload_list_failed); files
                }
            } catch (error: WebDavFailure) {
                if (error.reason == WebDavFailure.Reason.COLLISION) {
                    files = client.list(); listed = true
                    overwrite = files.firstOrNull { it.name == name }
                    message = context.getString(R.string.webdav_collision)
                } else throw error
            } finally { withContext(NonCancellable + Dispatchers.IO) { temporary.delete() } }
        }
    }
    fun download(entry: WebDavEntry) = runTask(context.getString(R.string.webdav_download_checking)) { client ->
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
                    GlassPreferenceSection(context.getString(R.string.webdav_connect_section)) {
                        GlassPreferenceCategory(context.getString(R.string.webdav_connect_hint))
                        SettingsGroup(backdrop, state.config, Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                WebDavConnectionField(context.getString(R.string.webdav_folder_address), address, { address = it }, state.config,
                                    enabled = editable, placeholder = context.getString(R.string.webdav_address_placeholder), keyboardType = KeyboardType.Uri,
                                    imeAction = ImeAction.Next,
                                    keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }))
                                WebDavConnectionField(context.getString(R.string.webdav_username), username, { username = it }, state.config,
                                    enabled = editable, placeholder = context.getString(R.string.webdav_username_placeholder), keyboardType = KeyboardType.Ascii,
                                    imeAction = ImeAction.Next,
                                    keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Next) }))
                                WebDavConnectionField(context.getString(R.string.webdav_password), password, { password = it }, state.config,
                                    enabled = editable, placeholder = context.getString(R.string.webdav_password_placeholder), keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Done,
                                    keyboardActions = KeyboardActions(onDone = {
                                        if (editable && address.isNotBlank()) { focusManager.clearFocus(); connect() }
                                    }),
                                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                    trailingContent = {
                                        IconButton(onClick = { passwordVisible = !passwordVisible }, enabled = editable,
                                            modifier = Modifier.size(48.dp)) {
                                            Icon(if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                contentDescription = if (passwordVisible) context.getString(R.string.webdav_hide_password) else context.getString(R.string.webdav_show_password))
                                        }
                                    })
                                if (address.trimStart().startsWith("http://", ignoreCase = true)) {
                                    Text(context.getString(R.string.webdav_http_warning), color = MaterialTheme.colorScheme.error)
                                }
                                Button(onClick = { focusManager.clearFocus(); connect() },
                                    enabled = editable && address.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                                    Text(busy ?: context.getString(R.string.webdav_connect_save))
                                }
                                if (busy != null) TextButton(onClick = { job?.cancel() }) { Text(context.getString(R.string.webdav_cancel_connection)) }
                                else if (connectionSaved) TextButton(onClick = { cancelConnectionEdit() }) { Text(context.getString(R.string.webdav_back_backup)) }
                            }
                        }
                        GlassPreferenceCategory(context.getString(R.string.webdav_saved_hint))
                        message?.let { GlassPreferenceCategory(it) }
                    }
                }
            }
        } else {
            SleepDownSecondaryPageList(contentTopPadding = detailContentTopPadding(),
                contentBottomPadding = detailContentBottomPadding()) {
                item {
                    GlassPreferenceSection(context.getString(R.string.webdav_connection_section)) {
                        SettingsGroup(backdrop, state.config, Modifier.fillMaxWidth()) {
                            SettingsNavigationRow(if (connectionSaved) context.getString(R.string.webdav_connection_settings) else context.getString(R.string.webdav_configure_connection),
                                savedConnection?.address ?: context.getString(R.string.webdav_connection_summary), enabled = editable,
                                onClick = {
                                    address = savedConnection?.address.orEmpty()
                                    username = savedConnection?.username.orEmpty()
                                    password = savedConnection?.password.orEmpty()
                                    passwordVisible = false
                                    message = null; editingConnection = true
                                })
                        }
                        GlassPreferenceCategory(context.getString(R.string.webdav_content_hint))
                        if (savedConnection?.address?.startsWith("http://", true) == true)
                            GlassPreferenceCategory(context.getString(R.string.webdav_http_warning))
                    }
                }
                if (connectionSaved) {
                item {
                    GlassPreferenceSection(context.getString(R.string.webdav_auto_section)) {
                        SettingsGroup(backdrop, state.config, Modifier.fillMaxWidth()) {
                            SettingsToggleRow(context.getString(R.string.webdav_auto_backup), context.getString(R.string.webdav_auto_backup_summary), automation.backup,
                                backdrop, enabled = editable && connectionSaved, onCheckedChange = {
                                    WebDavAutomation.configure(context, it, automation.restoreCheck, automation.intervalHours)
                                })
                            SettingsDivider()
                            SleepDownLiquidDropdownPreference(items = WebDavAutomation.frequencies.map { it.second },
                                selectedIndex = WebDavAutomation.frequencies.indexOfFirst { it.first == automation.intervalHours }.coerceAtLeast(0),
                                title = context.getString(R.string.webdav_frequency), backdrop = backdrop, config = state.config, enabled = editable && connectionSaved,
                                onSelectedIndexChange = { index -> WebDavAutomation.frequencies.getOrNull(index)?.let {
                                    WebDavAutomation.configure(context, automation.backup, automation.restoreCheck, it.first)
                                } })
                            SettingsDivider()
                            SettingsToggleRow(context.getString(R.string.webdav_auto_check), context.getString(R.string.webdav_auto_check_summary), automation.restoreCheck,
                                backdrop, enabled = editable && connectionSaved, onCheckedChange = {
                                    WebDavAutomation.configure(context, automation.backup, it, automation.intervalHours)
                                })
                        }
                        GlassPreferenceCategory(context.getString(R.string.webdav_auto_hint))
                        if (automation.status.isNotBlank()) GlassPreferenceCategory(automation.status)
                        automation.pending?.takeIf { automation.restoreCheck }?.let { entry ->
                            SettingsGroup(backdrop, state.config, Modifier.fillMaxWidth()) {
                                SettingsNavigationRow(context.getString(R.string.webdav_pending_title), context.getString(R.string.webdav_pending_summary, entry.name), enabled = editable && connectionSaved,
                                    onClick = { download(entry) })
                            }
                        }
                    }
                }
                item {
                    GlassPreferenceSection(context.getString(R.string.webdav_upload_section)) {
                        SettingsGroup(backdrop, state.config, Modifier.fillMaxWidth()) {
                            SettingsTextFieldRow(context.getString(R.string.webdav_filename), filename, { filename = it }, enabled = editable)
                            SettingsDivider()
                            SettingsNavigationRow(context.getString(R.string.webdav_manual_upload), context.getString(R.string.webdav_manual_upload_summary), enabled = editable,
                                onClick = { val existing = files.firstOrNull { it.name == filename.trim() }
                                    if (existing != null) overwrite = existing else upload() })
                        }
                    }
                }
                item {
                    SettingsGroup(backdrop, state.config, Modifier.fillMaxWidth()) {
                        SettingsNavigationRow(context.getString(R.string.webdav_remote_backups), if (listed) context.getString(R.string.webdav_remote_backups_count, files.size) else context.getString(R.string.webdav_remote_backups_load), enabled = editable,
                            onClick = { runTask(context.getString(R.string.webdav_list_loading)) { client -> files = client.list(); listed = true; message = context.getString(R.string.webdav_list_updated) } })
                    }
                }
                items(files, key = { it.name }) { entry ->
                    SettingsGroup(backdrop, state.config, Modifier.fillMaxWidth()) {
                        SettingsNavigationRow(entry.name,
                            listOfNotNull(entry.size?.let { "${it / 1024} KB" }, entry.modified, context.getString(R.string.webdav_download_restore)).joinToString(" · "),
                            enabled = editable, onClick = { download(entry) })
                    }
                }
                }
                item {
                    busy?.let { GlassPreferenceCategory(it); TextButton(onClick = { job?.cancel() }) { Text(context.getString(R.string.webdav_cancel)) } }
                    message?.let { GlassPreferenceCategory(it) }
                }
            }
        }
    }
    overwrite?.let { entry ->
        LiquidAlertDialog(title = context.getString(R.string.webdav_overwrite_title), message = context.getString(R.string.webdav_overwrite_message, entry.name),
            actions = listOf(LiquidAlertAction(context.getString(R.string.webdav_cancel), LiquidAlertActionStyle.Cancel) { overwrite = null },
                LiquidAlertAction(context.getString(R.string.webdav_overwrite), LiquidAlertActionStyle.Destructive) { overwrite = null; upload(entry) }), config = state.config, onDismissRequest = { overwrite = null })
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
