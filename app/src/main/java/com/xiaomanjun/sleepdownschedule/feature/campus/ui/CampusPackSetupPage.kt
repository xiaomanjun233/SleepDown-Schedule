package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.layout.rememberCouiImeInsets
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.CouiTheme
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.ui.interaction.pageVerticalScroll
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusFieldKind
import com.xiaomanjun.sleepdownschedule.domain.campus.browserEntry
import com.xiaomanjun.sleepdownschedule.domain.campus.portalField
import com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh.SwuUnifiedAuthActivity

@Composable
internal fun CampusPackSetupPage(
    setup: CampusAccountRoute.PackSetup,
    backdrop: Backdrop?,
    panelBackdrop: Backdrop?,
    embeddedInSettings: Boolean,
    settingsDark: Boolean,
    onRetryDownload: () -> Unit,
    onSubmit: (Map<String, String>, Boolean) -> Unit,
    onBack: () -> Unit,
) = key(setup) {
    val context = LocalContext.current
    val fields = setup.fields
    val pack = fields?.pack
    val summary = setup.summary
    val downloadError = setup.downloadError
    val title = pack?.name?.resolve()
        ?: summary?.name?.resolve()
        ?: setup.packId

    CampusRawPageScaffold(
        title = title,
        onBack = onBack,
        backdrop = backdrop,
        panelBackdrop = panelBackdrop,
        embeddedInSettings = embeddedInSettings,
        settingsDark = settingsDark,
    ) { padding, _ ->
        val colors = CouiTheme.colorScheme
        val imeInsets = rememberCouiImeInsets()
        val sideInset = LocalCampusSecondaryHorizontalInset.current
        val columnModifier = if (!embeddedInSettings && sideInset > 0.dp) {
            Modifier.fillMaxWidth()
        } else {
            Modifier.widthIn(max = CampusControlTokens.MaxContentWidth).fillMaxWidth()
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = columnModifier
                    .windowInsetsPadding(imeInsets)
                    .pageVerticalScroll(rememberScrollState())
                    .padding(
                        start = sideInset,
                        end = sideInset,
                        top = padding.calculateTopPadding() + 4.dp,
                        bottom = padding.calculateBottomPadding() + 28.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (pack == null || fields == null) {
                    CampusCouiGroup(backdrop = backdrop, topSpacing = 4.dp) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 22.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            CouiText(
                                text = stringResource(
                                    if (downloadError != null) R.string.campus_download_dialog_failed
                                    else R.string.campus_download_dialog_title
                                ),
                                kind = CouiTextKind.ItemTitle,
                                color = colors.onSurface,
                            )
                            Text(
                                text = title,
                                color = colors.onSurfaceVariant,
                                fontSize = 13.sp,
                            )
                            if (downloadError == null) {
                                LinearProgressIndicator(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = CampusControlTokens.accentSchool(CouiTheme.isDark),
                                    trackColor = colors.onSurface.copy(alpha = 0.14f),
                                )
                            } else {
                                Text(
                                    text = downloadError,
                                    color = CampusControlTokens.statusError(CouiTheme.isDark),
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CampusCouiButton(
                                    text = stringResource(R.string.campus_action_cancel),
                                    onClick = onBack,
                                    primary = false,
                                    modifier = Modifier.weight(1f),
                                )
                                if (downloadError != null) {
                                    CampusCouiButton(
                                        text = stringResource(R.string.campus_action_retry),
                                        onClick = onRetryDownload,
                                        primary = true,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                    return@Column
                }

                val draftValues = remember(fields) {
                    mutableStateMapOf<String, String>().apply { putAll(fields.defaults) }
                }
                val reuseSecrets = fields.canReuseSecrets(draftValues)
                val revealedSecrets = remember(fields) { mutableStateMapOf<String, Boolean>() }
                val busy = setup.submitting != null
                val testingLogin = setup.submitting == LoginAction.Verify
                var feedback by remember(pack.id) { mutableStateOf<String?>(null) }
                var feedbackError by remember(pack.id) { mutableStateOf(false) }

                var pendingCookieKey by remember(pack.id) { mutableStateOf<String?>(null) }
                val browser = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                    val key = pendingCookieKey
                    pendingCookieKey = null
                    if (key != null && result.resultCode == Activity.RESULT_OK) {
                        SwuUnifiedAuthActivity.consumeCapturedCookie(result.data)?.let { cookie ->
                            setup.failure = null
                            draftValues[key] = cookie
                            feedback = context.getString(if (pack.webLogin != null) R.string.campus_web_pending else R.string.campus_cookie_filled)
                            feedbackError = false
                        }
                    }
                }
                // Only declared cookie fields can request a browser. Keep results in the draft until save/test.
                for (field in pack.fields.filter { if (pack.webLogin == null) it.looksLikeCookie else it.key == "cookie" }) {
                    val browserUrl = pack.browserEntry(draftValues)
                    CampusCouiGroup(backdrop = backdrop, topSpacing = 4.dp) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Public,
                                    contentDescription = null,
                                    tint = CampusControlTokens.accentSchool(CouiTheme.isDark),
                                    modifier = Modifier.size(18.dp),
                                )
                                CouiText(
                                    text = if (pack.fields.count { it.looksLikeCookie } > 1) field.label.resolve()
                                        else stringResource(R.string.campus_setup_open_browser),
                                    kind = CouiTextKind.ItemTitle,
                                    color = colors.onSurface,
                                )
                            }
                            Text(
                                text = if (browserUrl != null) {
                                    feedback?.takeUnless { feedbackError } ?: pack.webLogin?.guide?.resolve()
                                        ?: stringResource(R.string.campus_setup_browser_hint)
                                } else stringResource(R.string.campus_webview_login_no_url),
                                color = colors.onSurfaceVariant,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                            )
                            CampusCouiButton(
                                text = stringResource(R.string.campus_setup_open_browser),
                                enabled = !busy,
                                onClick = {
                                    val url = pack.browserEntry(draftValues)
                                    if (url.isNullOrBlank()) {
                                        feedback = context.getString(R.string.campus_webview_login_no_url)
                                        feedbackError = true
                                    } else {
                                        feedback = null
                                        if (pack.webLogin == null) pack.portalField()?.let { draftValues[it.key] = url }
                                        pendingCookieKey = field.key
                                        browser.launch(
                                            SwuUnifiedAuthActivity.campusCookieIntent(
                                                context = context,
                                                title = pack.name.resolve(),
                                                initialUrl = url,
                                                packId = pack.id,
                                                guide = pack.webLogin?.guide?.resolve() ?: pack.description.resolve(),
                                                sessionDirectory = pack.webLogin?.directory,
                                            )
                                        )
                                    }
                                },
                                primary = true,
                            )
                        }
                    }
                }

                // 2. Account & parameter fields (flexible capsule inputs).
                if (pack.fields.isNotEmpty()) {
                    CampusCouiGroup(
                        backdrop = backdrop,
                        title = stringResource(R.string.campus_setup_credentials_title),
                        topSpacing = 0.dp,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            pack.description.resolve().takeIf { it.isNotBlank() }?.let { desc ->
                                Text(
                                    text = desc,
                                    color = colors.onSurfaceVariant,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                )
                            }
                            if (pack.requiresCaptcha) {
                                Text(
                                    text = stringResource(R.string.campus_school_captcha_hint),
                                    color = colors.onSurfaceVariant,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                )
                            }
                            for (field in pack.fields) {
                                if (pack.webLogin != null && field.key in setOf("cookie", "baseUrl")) {
                                    if (field.key == "baseUrl") Text(pack.webLogin.directory, color = colors.onSurfaceVariant, fontSize = 13.sp)
                                    continue
                                }
                                val isSecret = field.kind == CampusFieldKind.SECRET
                                val hasSaved = isSecret && reuseSecrets && field.key in fields.savedSecrets
                                val placeholder = when {
                                    hasSaved -> stringResource(R.string.campus_school_secret_saved_hint)
                                    field.defaultValue.isNotEmpty() -> field.defaultValue
                                    else -> field.label.resolve()
                                }
                                val revealed = revealedSecrets[field.key] == true
                                CampusFlexibleCapsuleInput(
                                    value = draftValues[field.key].orEmpty(),
                                    onValueChange = {
                                        if (!busy) {
                                            setup.failure = null
                                            draftValues[field.key] = it
                                        }
                                    },
                                    label = field.label.resolve() + if (field.required) " *" else "",
                                    placeholder = placeholder,
                                    backdrop = backdrop,
                                    isSecret = isSecret,
                                    secretVisible = revealed,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = when (field.kind) {
                                            CampusFieldKind.SECRET -> KeyboardType.Password
                                            CampusFieldKind.URL -> KeyboardType.Uri
                                            CampusFieldKind.TEXT -> KeyboardType.Text
                                        }
                                    ),
                                    trailing = if (isSecret) {
                                        {
                                            Icon(
                                                imageVector = if (revealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                contentDescription = null,
                                                tint = colors.onSurfaceVariant,
                                                modifier = Modifier
                                                    .size(20.dp)
                                                    .clickable(role = Role.Button) { revealedSecrets[field.key] = !revealed },
                                            )
                                        }
                                    } else null,
                                )
                            }
                            val credentialHint = if (fields.unreadable && feedback == null)
                                stringResource(R.string.campus_credentials_unreadable) else null
                            (setup.failure ?: feedback ?: credentialHint)?.let { msg ->
                                Text(
                                    text = msg,
                                    color = if (setup.failure != null || feedbackError || credentialHint != null) CampusControlTokens.statusError(CouiTheme.isDark)
                                    else CampusControlTokens.statusSuccess(CouiTheme.isDark),
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                if (pack.webLogin == null) CampusCouiButton(
                                    text = stringResource(R.string.campus_action_save),
                                    onClick = { onSubmit(draftValues, false) },
                                    enabled = !busy,
                                    loading = setup.submitting == LoginAction.Save,
                                    primary = true,
                                    modifier = Modifier.weight(1f),
                                )
                                CampusCouiButton(
                                    text = stringResource(
                                        if (testingLogin) R.string.campus_action_testing
                                        else if (pack.webLogin != null) R.string.campus_web_verify
                                        else R.string.campus_action_test_login
                                    ),
                                    onClick = { onSubmit(draftValues, true) },
                                    enabled = !busy,
                                    primary = pack.webLogin != null,
                                    loading = testingLogin,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
