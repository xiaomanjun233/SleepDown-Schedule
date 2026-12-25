package com.xiaomanjun.sleepdownschedule.core.ui.interaction

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.OverscrollFactory
import androidx.compose.runtime.Composable
import com.itos.coui.scroll.rememberCouiOverscrollFactory

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun rememberHapticOverscrollFactory(firstArrivalTopOnly: Boolean = false): OverscrollFactory =
    rememberCouiOverscrollFactory(
        hapticFeedbackEnabled = true,
        firstArrivalTopOnly = firstArrivalTopOnly,
    )
