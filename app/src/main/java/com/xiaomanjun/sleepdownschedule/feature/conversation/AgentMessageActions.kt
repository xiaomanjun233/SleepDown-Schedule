package com.xiaomanjun.sleepdownschedule.feature.conversation

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
    Toast.makeText(context, "已复制", Toast.LENGTH_SHORT).show()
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
    alignEnd: Boolean = false,
    onRecall: (() -> Unit)? = null,
    copyDescription: String = "复制",
    recallDescription: String = "撤回重发",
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
    val iconTint = tint.copy(alpha = 0.56f)
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(2.dp, if (alignEnd) Alignment.End else Alignment.Start),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (canCopy) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClickLabel = copyDescription) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        copyAgentText(context, copyText)
                        copied = true
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                    contentDescription = copyDescription,
                    tint = iconTint,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        if (onRecall != null) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClickLabel = recallDescription) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onRecall()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = recallDescription,
                    tint = iconTint,
                    modifier = Modifier.size(17.dp),
                )
            }
        }
    }
}
