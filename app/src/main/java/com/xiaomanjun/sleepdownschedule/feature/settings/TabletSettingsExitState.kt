package com.xiaomanjun.sleepdownschedule.feature.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.xiaomanjun.sleepdownschedule.model.navigation.SettingsPage

/** Sidebar, system back and settings navigation share one decision, including a retained draft. */
internal class TabletSettingsExitState(
    private val currentPage: () -> SettingsPage,
    private val scheduleDirty: () -> Boolean,
    private val showSchedule: () -> Unit
) {
    private val intercepting = mutableStateMapOf<SettingsPage, Boolean>()
    private var nextId = 0
    private var pending by mutableStateOf<Request?>(null)
    var adjustmentsSaving by mutableStateOf(false)

    val awaitingDecision get() = pending != null
    val interceptsBack get() = awaitingDecision || adjustmentsSaving ||
        currentPage() in intercepting || scheduleDirty()

    fun setInterception(page: SettingsPage, required: Boolean) {
        if (required) intercepting[page] = true else intercepting.remove(page)
    }

    fun request(checkScheduleDraft: Boolean = true, onApproved: () -> Unit) {
        if (awaitingDecision || adjustmentsSaving) return
        val page = currentPage()
        val target = when {
            page in intercepting -> {
                if (page == SettingsPage.PeriodSchemes) return // The routine editor owns its modal.
                page
            }
            checkScheduleDraft && scheduleDirty() -> SettingsPage.Schedule
            else -> return onApproved()
        }
        if (target != page) showSchedule()
        pending = Request(++nextId, target, onApproved)
    }

    fun requestFor(page: SettingsPage): Request? = pending?.takeIf { it.page == page }

    fun cancel() {
        pending = null
    }

    // AnimatedContent can keep the outgoing page alive. Even the same page can have a newer request.
    inner class Request(val id: Int, val page: SettingsPage, private val onApproved: () -> Unit) {
        fun finish(approved: Boolean) {
            if (pending !== this) return
            pending = null
            if (approved && currentPage() == page) onApproved()
        }
    }
}
