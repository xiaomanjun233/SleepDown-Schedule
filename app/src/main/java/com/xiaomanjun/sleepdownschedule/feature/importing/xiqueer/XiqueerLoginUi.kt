package com.xiaomanjun.sleepdownschedule.feature.importing.xiqueer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.itos.coui.dialog.CouiLoadingIndicator
import com.kyant.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.core.ui.controls.ConicGlowProgressBar
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.DialogCapsuleField
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.DialogLiquidButton
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LiquidDialogSize
import com.xiaomanjun.sleepdownschedule.core.ui.designsystem.LiquidDialogSurface
import com.xiaomanjun.sleepdownschedule.core.ui.scaffold.detailContentTopPadding
import com.xiaomanjun.sleepdownschedule.core.ui.settings.SettingsActionButton
import com.xiaomanjun.sleepdownschedule.core.ui.settings.SleepDownLiquidDropdownPreference
import com.xiaomanjun.sleepdownschedule.core.ui.theme.appUsesDarkTheme
import com.xiaomanjun.sleepdownschedule.model.ScheduleConfigEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal data class XiqueerLogin(
    val session: XiqueerSession,
    val terms: List<XiqueerTerm>,
    val term: XiqueerTerm?
)

@Composable
internal fun XiqueerLoginScreen(
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    login: XiqueerLogin?,
    previousSchool: XiqueerSchool?,
    previousTerm: XiqueerTerm?,
    connecting: Boolean,
    onLoginChange: (XiqueerLogin?) -> Unit,
    onFetch: suspend (XiqueerSession, XiqueerTerm, (Int, Int) -> Unit) -> Unit
) {
    var query by remember { mutableStateOf(previousSchool?.name.orEmpty()) }
    var schools by remember { mutableStateOf(listOfNotNull(previousSchool)) }
    var school by remember { mutableStateOf(previousSchool) }
    var account by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf("") }
    var weekProgress by remember { mutableStateOf<Float?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val busy = job != null

    fun runRequest(label: String, onError: String, action: suspend () -> Unit) {
        if (job != null) return
        focus.clearFocus()
        error = null
        status = label
        weekProgress = null
        job = scope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: XiqueerSignInRequired) {
                onLoginChange(null)
                error = "喜鹊儿登录已失效，请重新登录"
            } catch (failure: IllegalStateException) {
                error = failure.message ?: onError
            } catch (_: Exception) {
                error = onError
            } finally {
                job = null
            }
        }
    }

    fun search() {
        if (query.isBlank()) return
        runRequest("正在搜索学校…", "学校搜索失败，请检查网络后重试") {
            schools = XiqueerClient.searchSchools(query)
            school = schools.singleOrNull()
            if (schools.isEmpty()) error = "未找到学校，请试试完整校名或其他关键词"
        }
    }

    fun signIn() {
        val selectedSchool = school ?: return
        if (account.isBlank() || password.isEmpty()) return
        runRequest("正在登录喜鹊儿…", "登录失败，请检查网络后重试") {
            val session = XiqueerClient.login(selectedSchool, account.trim(), password)
            password = ""
            visible = false
            val terms = XiqueerClient.terms(session)
            check(terms.isNotEmpty()) { "该账号没有可选的学期" }
            val preferred = previousTerm?.takeIf { previousSchool?.code == selectedSchool.code }
            val selected = if (preferred == null) terms.firstOrNull(XiqueerTerm::current) ?: terms.first()
                else terms.firstOrNull { it.code == preferred.code }
            onLoginChange(XiqueerLogin(session, terms, selected))
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(top = detailContentTopPadding())
            .imePadding().navigationBarsPadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(Modifier.widthIn(max = 540.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (login == null) {
                DialogCapsuleField(
                    value = query,
                    onValueChange = { query = it; schools = emptyList(); school = null; error = null },
                    placeholder = "学校名称",
                    config = config,
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "学校名称" },
                    fieldTextColor = MaterialTheme.colorScheme.onSurface,
                    enabled = !busy,
                    imeAction = ImeAction.Search,
                    keyboardActions = KeyboardActions(onSearch = { search() }),
                    trailingContent = { TextButton(onClick = ::search, enabled = !busy && query.isNotBlank()) { Text("搜索") } }
                )
                if (schools.isNotEmpty()) {
                    SleepDownLiquidDropdownPreference(
                        items = listOf("请选择学校") + schools.map(XiqueerSchool::name),
                        selectedIndex = schools.indexOf(school) + 1,
                        title = "登录学校",
                        backdrop = backdrop,
                        config = config,
                        enabled = !busy,
                        onSelectedIndexChange = { school = schools.getOrNull(it - 1); error = null }
                    )
                }
                DialogCapsuleField(
                    value = account,
                    onValueChange = { account = it; error = null },
                    placeholder = "喜鹊儿账号",
                    config = config,
                    modifier = Modifier.fillMaxWidth().semantics {
                        contentDescription = "喜鹊儿账号"
                        contentType = ContentType.Username
                    },
                    fieldTextColor = MaterialTheme.colorScheme.onSurface,
                    enabled = !busy,
                    imeAction = ImeAction.Next,
                    keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Next) })
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DialogCapsuleField(
                        value = password,
                        onValueChange = { password = it; error = null },
                        placeholder = "密码",
                        config = config,
                        modifier = Modifier.fillMaxWidth().semantics {
                            contentDescription = "密码"
                            contentType = ContentType.Password
                        },
                        fieldTextColor = MaterialTheme.colorScheme.onSurface,
                        enabled = !busy,
                        keyboardType = KeyboardType.Password,
                        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardActions = KeyboardActions(onDone = { signIn() }),
                        trailingContent = {
                            IconButton(onClick = { visible = !visible }, enabled = !busy) {
                                Icon(
                                    if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (visible) "隐藏密码" else "显示密码"
                                )
                            }
                        }
                    )
                    Text(
                        "密码为小写字母+大写字母+数字+特殊字符的组合",
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                SettingsActionButton("登录", backdrop, ::signIn, Modifier.fillMaxWidth(),
                    enabled = !busy && school != null && account.isNotBlank() && password.isNotEmpty())
            } else {
                Text(login.session.school.name, style = MaterialTheme.typography.titleMedium)
                SleepDownLiquidDropdownPreference(
                    items = listOf("请选择学期") + login.terms.map { if (it.current) "${it.name}（当前）" else it.name },
                    selectedIndex = login.terms.indexOf(login.term) + 1,
                    title = "学期",
                    backdrop = backdrop,
                    config = config,
                    enabled = !busy,
                    onSelectedIndexChange = { onLoginChange(login.copy(term = login.terms.getOrNull(it - 1))); error = null }
                )
                SettingsActionButton(if (connecting) "验证并连接" else "获取课表", backdrop, onClick = {
                    val term = login.term ?: return@SettingsActionButton
                    runRequest("正在获取课表…", "课表获取失败，请检查网络后重试") {
                        onFetch(login.session, term) { week, total ->
                            status = "正在获取第 $week / $total 周课表…"
                            weekProgress = (week - 1).toFloat() / total
                        }
                    }
                }, modifier = Modifier.fillMaxWidth(), enabled = !busy && login.term != null)
                if (!busy) TextButton(onClick = { onLoginChange(null); error = null }) { Text("切换账号") }
            }
            if (busy) {
                XiqueerLoadingPanel(status, weekProgress, config, backdrop) { job?.cancel() }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

@Composable
private fun XiqueerLoadingPanel(
    status: String,
    progress: Float?,
    config: ScheduleConfigEntity,
    backdrop: Backdrop?,
    onCancel: () -> Unit
) {
    val dark = appUsesDarkTheme(config)
    LiquidDialogSurface(backdrop, config, Modifier.fillMaxWidth(), size = LiquidDialogSize.Compact) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (progress == null) CouiLoadingIndicator(Modifier.size(20.dp).progressSemantics(), dark = dark)
                Text(status, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                DialogLiquidButton(backdrop, "取消", onCancel, shadowEnabled = false)
            }
            progress?.let {
                ConicGlowProgressBar(
                    progress = it,
                    accent = MaterialTheme.colorScheme.primary,
                    darkSurface = dark,
                    modifier = Modifier.progressSemantics(it)
                )
            }
        }
    }
}
