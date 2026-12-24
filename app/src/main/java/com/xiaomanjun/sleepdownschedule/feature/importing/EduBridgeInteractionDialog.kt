package com.xiaomanjun.sleepdownschedule.feature.importing

import android.content.res.Resources
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.xiaomanjun.sleepdownschedule.AppState
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.ScheduleConfigEntity
import com.xiaomanjun.sleepdownschedule.feature.importing.shiguang.ShiguangBridgeHost
import com.xiaomanjun.sleepdownschedule.feature.importing.web.EduPromptCredentialType
import com.xiaomanjun.sleepdownschedule.feature.importing.web.eduPromptCredentialType
import com.xiaomanjun.sleepdownschedule.glass.ui.appPanelForegroundColor
import com.xiaomanjun.sleepdownschedule.ui.designsystem.DialogCapsuleField
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertAction
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertActionStyle
import com.xiaomanjun.sleepdownschedule.ui.designsystem.LiquidAlertDialog
import com.xiaomanjun.sleepdownschedule.ui.designsystem.SleepDownPickerDialog
import org.json.JSONArray
import org.json.JSONObject

private fun decodeEduBridgeValidationResult(encoded: String?, resources: Resources): String? {
    if (encoded.isNullOrBlank() || encoded == "null") return null
    return runCatching {
        val value = JSONArray("[$encoded]").opt(0)
        when (value) {
            null, JSONObject.NULL -> null
            else -> value.toString().takeIf { it.isNotBlank() }
        }
    }.getOrElse { resources.getString(R.string.import_bridge_validation_failed) }
}

private fun validateEduBridgePrompt(
    bridge: ShiguangBridgeHost,
    request: EduBridgeInteractionRequest.Prompt,
    value: String,
    resources: Resources,
    onResult: (String?) -> Unit
) {
    val validator = request.validator
    if (validator.isNullOrBlank()) {
        onResult(null)
        return
    }
    val script = """
        (function () {
            try {
                var result = window._shiguangValidatePrompt(${JSONObject.quote(request.requestId)}, ${JSONObject.quote(value)});
                if (result === false || result == null || result === "") return null;
                return String(result);
            } catch (error) {
                return error && error.message ? error.message : String(error);
            }
        })();
    """.trimIndent()
    if (!bridge.evaluateJavascript(script) { onResult(decodeEduBridgeValidationResult(it, resources)) }) {
        onResult(resources.getString(R.string.import_bridge_page_closed))
    }
}

@Composable
internal fun EduBridgeInteractionDialog(
    request: EduBridgeInteractionRequest?, bridge: ShiguangBridgeHost, state: AppState,
    onFinished: () -> Unit,
    resolveInteraction: (String, String) -> Unit = bridge::resolveInteraction
) = EduBridgeInteractionDialog(request, bridge, state.config, onFinished, resolveInteraction)

@Composable
internal fun EduBridgeInteractionDialog(
    request: EduBridgeInteractionRequest?,
    bridge: ShiguangBridgeHost,
    config: ScheduleConfigEntity,
    onFinished: () -> Unit,
    resolveInteraction: (String, String) -> Unit = bridge::resolveInteraction
) {
    when (request) {
        null -> Unit
        is EduBridgeInteractionRequest.Alert -> {
            LiquidAlertDialog(
                title = request.title,
                message = request.message,
                actions = listOf(
                    LiquidAlertAction(
                        label = request.confirmText,
                        style = LiquidAlertActionStyle.Primary
                    ) {
                        resolveInteraction(request.requestId, "true")
                        onFinished()
                    }
                ),
                config = config,
                onDismissRequest = {
                    resolveInteraction(request.requestId, "false")
                    onFinished()
                }
            )
        }
        is EduBridgeInteractionRequest.Prompt -> key(request.requestId) {
            val resources = LocalContext.current.resources
            val credentialType = remember(request.title, request.message) {
                eduPromptCredentialType(request.title, request.message)
            }
            var value by remember(request.requestId) { mutableStateOf(request.defaultValue) }
            var validationError by remember(request.requestId) { mutableStateOf<String?>(null) }
            fun cancel() {
                resolveInteraction(request.requestId, "null")
                onFinished()
            }
            fun submit() {
                validateEduBridgePrompt(bridge, request, value, resources) { error ->
                    validationError = error
                    if (error == null) {
                        resolveInteraction(request.requestId, JSONObject.quote(value))
                        onFinished()
                    }
                }
            }
            LiquidAlertDialog(
                title = request.title,
                message = request.message,
                actions = listOf(
                    LiquidAlertAction(
                        label = stringResource(R.string.action_cancel),
                        style = LiquidAlertActionStyle.Cancel,
                        onClick = ::cancel
                    ),
                    LiquidAlertAction(
                        label = stringResource(R.string.action_done),
                        style = LiquidAlertActionStyle.Primary,
                        dismissOnClick = false,
                        onClick = ::submit
                    )
                ),
                config = config,
                onDismissRequest = ::cancel,
                messageContent = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (request.message.isNotBlank()) {
                            Text(
                                request.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = LocalContentColor.current.copy(alpha = 0.72f)
                            )
                        }
                        DialogCapsuleField(
                            value = value,
                            onValueChange = {
                                value = it
                                validationError = null
                            },
                            placeholder = request.message.ifBlank { stringResource(R.string.import_bridge_input_placeholder) },
                            config = config,
                            keyboardType = if (credentialType == EduPromptCredentialType.Password) KeyboardType.Password else KeyboardType.Text,
                            modifier = Modifier.fillMaxWidth().semantics {
                                when (credentialType) {
                                    EduPromptCredentialType.Username -> contentType = ContentType.Username
                                    EduPromptCredentialType.Password -> contentType = ContentType.Password
                                    null -> Unit
                                }
                            }
                        )
                        validationError?.let {
                            Text(
                                it,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            )
        }
        is EduBridgeInteractionRequest.SingleSelection -> {
            if (request.options.isEmpty()) {
                fun cancel() {
                    resolveInteraction(request.requestId, "null")
                    onFinished()
                }
                LiquidAlertDialog(
                    title = request.title,
                    message = stringResource(R.string.import_bridge_no_options),
                    actions = listOf(
                        LiquidAlertAction(
                            label = stringResource(R.string.import_bridge_got_it),
                            style = LiquidAlertActionStyle.Primary,
                            onClick = ::cancel
                        )
                    ),
                    config = config,
                    onDismissRequest = ::cancel
                )
                return
            }
            var selectedIndex by remember(request.requestId) {
                mutableIntStateOf(request.defaultIndex.coerceIn(request.options.indices))
            }
            var visible by remember(request.requestId) { mutableStateOf(true) }
            var completion by remember(request.requestId) { mutableStateOf<(() -> Unit)?>(null) }
            fun cancel() {
                resolveInteraction(request.requestId, "null")
                onFinished()
            }
            fun submit() {
                if (selectedIndex !in request.options.indices) return
                resolveInteraction(request.requestId, selectedIndex.toString())
                onFinished()
            }
            fun closeThen(action: () -> Unit) {
                if (!visible) return
                completion = action
                visible = false
            }
            val pickerForeground = appPanelForegroundColor(config)
            val pickerColors = top.yukonga.miuix.kmp.basic.NumberPickerDefaults.colors(
                selectedTextColor = pickerForeground,
                unselectedTextColor = pickerForeground.copy(alpha = 0.34f),
                disabledSelectedTextColor = pickerForeground.copy(alpha = 0.55f),
                disabledUnselectedTextColor = pickerForeground.copy(alpha = 0.22f)
            )
            SleepDownPickerDialog(
                show = visible,
                title = request.title,
                onDismissRequest = { closeThen(::cancel) },
                onDismissFinished = {
                    val action = completion
                    completion = null
                    action?.invoke()
                },
                config = config,
                actions = listOf(
                    LiquidAlertAction(stringResource(R.string.action_cancel), LiquidAlertActionStyle.Cancel, dismissOnClick = false) {
                        closeThen(::cancel)
                    },
                    LiquidAlertAction(stringResource(R.string.action_done), LiquidAlertActionStyle.Primary,
                        enabled = selectedIndex in request.options.indices, dismissOnClick = false) {
                        closeThen(::submit)
                    }
                )
            ) {
                Text(
                    stringResource(R.string.import_bridge_choose_one),
                    modifier = Modifier.fillMaxWidth(),
                    color = pickerForeground.copy(alpha = 0.62f),
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center
                )
                com.xiaomanjun.sleepdownschedule.core.ui.settings.SettingsNumberPicker(
                    value = selectedIndex,
                    onValueChange = { selectedIndex = it },
                    range = request.options.indices,
                    visibleItemCount = 3,
                    label = { request.options[it] },
                    colors = pickerColors,
                    textStyle = top.yukonga.miuix.kmp.theme.MiuixTheme.textStyles.title3.copy(
                        color = pickerForeground,
                        fontWeight = FontWeight.SemiBold
                    ),
                    itemHeight = 46.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (com.xiaomanjun.sleepdownschedule.core.ui.material.LocalVisualEffects.current.usesCouiControls)
                            com.itos.coui.picker.CouiPickerDefaults.height + com.itos.coui.picker.CouiPickerDefaults.padding * 2 else 138.dp)
                )

            }
        }
    }
}
