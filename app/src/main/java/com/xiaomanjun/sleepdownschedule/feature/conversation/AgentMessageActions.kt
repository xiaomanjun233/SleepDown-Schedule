package com.xiaomanjun.sleepdownschedule.feature.conversation

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.xiaomanjun.sleepdownschedule.R
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

internal fun copyAgentText(context: Context, text: String) {
    val clean = text.trim()
    if (clean.isEmpty()) return
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("SleepDown Agent", clean))
    Toast.makeText(context, R.string.ai_copied, Toast.LENGTH_SHORT).show()
}

/**
 * Compact subtle action bar displayed directly underneath Agent messages:
 * copy (all text messages) and optional recall-resend (user messages).
 */
@Composable
internal fun AgentMessageActionBar(
    copyText: String,
    tint: Color,
    modifier: Modifier = Modifier,
    onRecall: (() -> Unit)? = null,
) {
    val canCopy = copyText.isNotBlank()
    if (!canCopy && onRecall == null) return
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var copied by remember(copyText) { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1_400)
            copied = false
        }
    }
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        if (canCopy) {
            MessageAction(
                icon = if (copied) R.drawable.ic_agent_done else R.drawable.ic_agent_copy,
                description = stringResource(R.string.ai_copy), tint = tint
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                copyAgentText(context, copyText)
                copied = true
            }
        }
        if (onRecall != null) {
            MessageAction(R.drawable.ic_agent_recall, stringResource(R.string.ai_recall), tint) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onRecall()
            }
        }
    }
}

@Composable
private fun MessageAction(icon: Int, description: String, tint: Color, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        modifier = Modifier.size(width = 28.dp, height = 26.dp)
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(icon), contentDescription = description,
            tint = tint.copy(alpha = if (pressed) 0.36f else 0.62f),
            modifier = Modifier.size(14.dp),
        )
    }
}
