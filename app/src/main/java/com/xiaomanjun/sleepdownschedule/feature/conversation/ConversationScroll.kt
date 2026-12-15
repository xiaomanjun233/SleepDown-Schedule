package com.xiaomanjun.sleepdownschedule.feature.conversation

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll

internal suspend fun LazyListState.scrollToConversationEnd() {
    val last = layoutInfo.totalItemsCount - 1
    if (last < 0) return
    scrollToItem(last)
    val layout = layoutInfo
    layout.visibleItemsInfo.lastOrNull()?.let {
        scrollBy((it.offset + it.size + layout.afterContentPadding - layout.viewportEndOffset).coerceAtLeast(0).toFloat())
    }
}

@Composable
internal fun Modifier.followConversationBottom(list: LazyListState, startAtEnd: Boolean = false): Modifier {
    var following by remember(list) { mutableStateOf(startAtEnd) }
    val input = remember(list) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0f && list.canScrollBackward) {
                    following = false
                }
                return Offset.Zero
            }
        }
    }
    LaunchedEffect(list) {
        snapshotFlow { list.layoutInfo to list.isScrollInProgress }.collect { (layout, scrolling) ->
            if (layout.totalItemsCount == 0 || scrolling || list.isScrollInProgress) return@collect
            if (!list.canScrollForward) {
                following = true
            } else if (following) {
                withFrameNanos { }
                if (following && !list.isScrollInProgress && list.canScrollForward) list.scrollToConversationEnd()
            }
        }
    }
    return nestedScroll(input)
}
