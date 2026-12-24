package com.xiaomanjun.sleepdownschedule.feature.conversation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner

/** Opening or recalling a message can replace the field. Only the mounted field requests focus. */
@Stable
internal class ComposerFocus {
    private var pending by mutableStateOf(false)

    fun request() { pending = true }

    @Composable
    fun fieldModifier(): Modifier {
        val requester = remember { FocusRequester() }
        val keyboard = LocalSoftwareKeyboardController.current
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        if (pending) LaunchedEffect(requester) {
            pending = false
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) && requester.requestFocus()) {
                keyboard?.show()
            }
        }
        return Modifier.focusRequester(requester)
    }
}
