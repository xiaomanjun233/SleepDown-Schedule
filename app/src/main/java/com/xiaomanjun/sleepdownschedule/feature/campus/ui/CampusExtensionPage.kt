package com.xiaomanjun.sleepdownschedule.feature.campus.ui

import android.content.Intent
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.sleepdown.backdrop.Backdrop
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusFieldKind
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusServiceLink
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusServiceQuery

@Composable
internal fun CampusExtensionPage(
    section: CampusServiceId,
    records: CampusRecordsSnapshot,
    backdrop: Backdrop?,
    panelBackdrop: Backdrop?,
    onOpenSchoolAccount: () -> Unit,
    onBack: () -> Unit,
) {
    val pack = records.pack ?: return
    val extension = records.extension ?: return
    val services = if (section == CampusServiceId.Classrooms) listOfNotNull(extension.classrooms) else extension.utilities
    var selected by remember { mutableStateOf(services.singleOrNull()) }
    val service = selected
    if (service == null) {
        CampusRecordsScaffold(
            title = stringResource(R.string.campus_utilities_title),
            onBack = onBack, backdrop = backdrop, panelBackdrop = panelBackdrop, actions = {},
        ) {
            item {
                CampusCouiGroup(backdrop, title = stringResource(R.string.campus_service_choose_bill)) {
                    services.forEachIndexed { index, entry ->
                        if (index > 0) CampusCouiDivider()
                        CampusCouiItem(title = entry.title.resolve(), onClick = { selected = entry })
                    }
                }
            }
        }
        return
    }
    val back: () -> Unit = { if (services.size > 1) selected = null else onBack() }
    key(service.id) {
        when (service) {
            is CampusServiceLink -> CampusServiceLinkPage(service, backdrop, panelBackdrop, back)
            is CampusServiceQuery -> {
                // Never save profile input in a Bundle or prefill from another identity.
                var confirmed by remember { mutableStateOf<Map<String, String>?>(null) }
                val input = confirmed
                if (service.auth.fields.isNotEmpty() && input == null) {
                    CampusServiceAccountPage(service, backdrop, panelBackdrop, back) { confirmed = it }
                } else {
                    CampusServiceQueryPage(
                        pack, service, input.orEmpty(), backdrop, panelBackdrop,
                        onOpenSchoolAccount = onOpenSchoolAccount,
                        onEditProfile = if (input != null) ({ confirmed = null }) else null,
                        onBack = back,
                    )
                }
            }
        }
    }
}

@Composable
private fun CampusServiceAccountPage(
    service: CampusServiceQuery,
    backdrop: Backdrop?,
    panelBackdrop: Backdrop?,
    onBack: () -> Unit,
    onContinue: (Map<String, String>) -> Unit,
) {
    val fields = service.auth.fields
    var input by remember { mutableStateOf(fields.associate { it.key to it.defaultValue }) }
    CampusRecordsScaffold(
        title = service.title.resolve(), onBack = onBack, backdrop = backdrop, panelBackdrop = panelBackdrop, actions = {},
    ) {
        item {
            CampusCouiGroup(
                backdrop, title = service.auth.label?.resolve(),
                footer = stringResource(R.string.campus_service_account_note),
            ) {
                fields.forEachIndexed { index, field ->
                    if (index > 0) CampusCouiDivider()
                    val secret = field.kind == CampusFieldKind.SECRET
                    val label = field.label.resolve()
                    CampusCouiTextFieldRow(
                        value = input[field.key].orEmpty(),
                        onValueChange = { input = input + (field.key to it) },
                        label = label,
                        placeholder = if (field.required) stringResource(R.string.campus_service_enter, label)
                            else stringResource(R.string.campus_service_optional),
                        isSecret = secret,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = when (field.kind) {
                                CampusFieldKind.SECRET -> KeyboardType.Password
                                CampusFieldKind.URL -> KeyboardType.Uri
                                CampusFieldKind.TEXT -> KeyboardType.Text
                            },
                        ),
                    )
                }
            }
            CampusCouiButton(
                text = stringResource(R.string.campus_service_continue),
                onClick = { onContinue(input) },
                enabled = fields.all { !it.required || !input[it.key].isNullOrBlank() },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
                backdrop = backdrop,
            )
        }
    }
}

@Composable
private fun CampusServiceLinkPage(
    service: CampusServiceLink,
    backdrop: Backdrop?,
    panelBackdrop: Backdrop?,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var failed by remember { mutableStateOf(false) }
    fun launch(intent: Intent?) {
        failed = intent == null || runCatching { context.startActivity(intent) }.isFailure
    }
    CampusRecordsScaffold(
        title = service.title.resolve(), onBack = onBack, backdrop = backdrop, panelBackdrop = panelBackdrop, actions = {},
    ) {
        item {
            CampusCouiGroup(backdrop) {
                service.packageName?.let { target ->
                    CampusCouiItem(
                        title = requireNotNull(service.appName).resolve(),
                        summary = service.guide?.resolve(),
                        onClick = { launch(context.packageManager.getLaunchIntentForPackage(target)) },
                    )
                }
                service.url?.let { url ->
                    if (service.packageName != null) CampusCouiDivider()
                    CampusCouiItem(
                        title = service.webTitle?.resolve() ?: stringResource(R.string.campus_service_web),
                        summary = url.toUri().host,
                        onClick = { launch(Intent(Intent.ACTION_VIEW, url.toUri()).addCategory(Intent.CATEGORY_BROWSABLE)) },
                    )
                }
            }
            if (failed) CampusCouiNoticeGroup(stringResource(R.string.campus_service_launch_failed), backdrop, isError = true)
        }
    }
}
