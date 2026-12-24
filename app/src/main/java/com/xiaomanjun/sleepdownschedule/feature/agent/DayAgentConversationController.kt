package com.xiaomanjun.sleepdownschedule.feature.agent

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.xiaomanjun.sleepdownschedule.AgentMessageEntity
import com.xiaomanjun.sleepdownschedule.R
import com.xiaomanjun.sleepdownschedule.core.ai.AgentImageAttachment
import com.xiaomanjun.sleepdownschedule.core.ai.AgentMailbox
import com.xiaomanjun.sleepdownschedule.core.ai.AgentTaskInput
import com.xiaomanjun.sleepdownschedule.feature.agent.background.DayAgentRunCoordinator
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiImportSettings
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderPresets
import com.xiaomanjun.sleepdownschedule.feature.ai.provider.AiImportSettingsStore
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Owns conversation input, image attachments, queued follow-up edits, message recall, and
 * compact home-response bookkeeping independently of DayAgentConversationDialog's morph rendering.
 */
@Stable
internal class DayAgentConversationController(
    private val context: Context,
    private val scheduleId: Int,
    private val date: LocalDate,
    private val repository: DayAgentRepository,
    private val scope: CoroutineScope,
    initialSending: Boolean,
) {
    val inputState = mutableStateOf("")
    var imageAttachments by mutableStateOf(emptyList<AgentImageAttachment>())
    var attachmentProcessing by mutableStateOf(false)
    var attachmentMenuExpanded by mutableStateOf(false)
    var attachmentError by mutableStateOf<String?>(null)
    var editingInputId by mutableStateOf<String?>(null)
    var agentAiSettings by mutableStateOf(AiImportSettingsStore.load(context))
    var homeResponseVisible by mutableStateOf(initialSending)
    var homeResponseStartId by mutableLongStateOf(0L)
    var homeSubmittedText by mutableStateOf("")

    val actions = AgentConversationActions(context, scheduleId)

    // Keep the shown proposal tied to its original facts. Refreshing the timetable must not
    // silently change a pending confirmation or erase its before/after details after saving.
    val confirmationSnapshots = mutableMapOf<Pair<Long, String>, Pair<DayAgentFacts, ParsedAgentActions>>()

    val attachmentUploadEnabled: Boolean get() = AiProviderPresets.supportsImageInput(agentAiSettings.profile)

    fun updateAiSettings(next: AiImportSettings) {
        agentAiSettings = next
        if (!AiProviderPresets.supportsImageInput(next.profile)) {
            imageAttachments = emptyList()
            attachmentMenuExpanded = false
        }
    }

    fun handlePickedImages(uris: List<Uri>) {
        if (uris.isEmpty() || attachmentProcessing) return
        val inputId = editingInputId
        val previous = imageAttachments
        scope.launch {
            attachmentError = null
            attachmentProcessing = true
            try {
                val images = appendAgentImages(context, uris, previous)
                // A queued message may have been edited, recalled or cleared during compression.
                if (editingInputId == inputId && imageAttachments === previous &&
                    AiProviderPresets.supportsImageInput(agentAiSettings.profile)
                ) {
                    imageAttachments = images
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                attachmentError = error.message ?: context.getString(R.string.assistant_image_read_failed)
            } finally {
                attachmentProcessing = false
            }
        }
    }

    fun submitPending(mode: AgentMailbox.Mode) {
        val question = inputState.value.trim()
        if (question.isBlank() && imageAttachments.isEmpty()) return
        val input = AgentTaskInput(question, images = imageAttachments)
        val accepted = editingInputId?.let { DayAgentRunCoordinator.replaceInput(scheduleId, date, it, input) }
            ?: DayAgentRunCoordinator.submitInput(scheduleId, date, input, mode)
        if (accepted) {
            inputState.value = ""
            imageAttachments = emptyList()
            editingInputId = null
        } else if (editingInputId != null) {
            editingInputId = null
            attachmentError = context.getString(R.string.assistant_queued_already_started)
        } else {
            attachmentError = context.getString(R.string.assistant_queued_limit_reached)
        }
    }

    fun send(
        sending: Boolean,
        messages: List<AgentMessageEntity>,
        facts: DayAgentFacts,
        homePresentation: Boolean,
        hideKeyboard: () -> Unit,
        questionOverride: String? = null,
    ) {
        if (attachmentProcessing) return
        val question = questionOverride?.trim().orEmpty().ifBlank { inputState.value.trim() }
        if (question.isBlank() && imageAttachments.isEmpty()) return
        if (question.length > 6_000) {
            attachmentError = context.getString(R.string.assistant_message_too_long)
            return
        }
        if (editingInputId != null || sending) {
            submitPending(AgentMailbox.Mode.QUEUE)
            return
        }
        val started = DayAgentRunCoordinator.start(
            context = context,
            scheduleId = scheduleId,
            facts = facts,
            question = question,
            imageAttachments = imageAttachments
        )
        if (started && homePresentation) {
            homeResponseStartId = messages.lastOrNull()?.id ?: 0L
            homeSubmittedText = question.ifBlank {
                if (imageAttachments.size <= 1) {
                    context.getString(R.string.assistant_single_image_tag)
                } else {
                    context.getString(R.string.assistant_multi_image_tag, imageAttachments.size)
                }
            }
            homeResponseVisible = true
            hideKeyboard()
        }
        if (started) {
            inputState.value = ""
            imageAttachments = emptyList()
            attachmentMenuExpanded = false
            attachmentError = null
        }
    }

    fun toggleSend(
        sending: Boolean,
        messages: List<AgentMessageEntity>,
        facts: DayAgentFacts,
        homePresentation: Boolean,
        hideKeyboard: () -> Unit,
    ) {
        if (sending && inputState.value.isBlank() && imageAttachments.isEmpty()) {
            DayAgentRunCoordinator.cancel(
                context = context,
                scheduleId = scheduleId,
                date = facts.date
            )
        } else {
            send(
                sending = sending,
                messages = messages,
                facts = facts,
                homePresentation = homePresentation,
                hideKeyboard = hideKeyboard
            )
        }
    }

    fun recallUserMessage(
        messageId: Long,
        facts: DayAgentFacts,
        homePresentation: Boolean,
        compactHomeInput: Boolean,
        onFocusInput: () -> Unit,
    ) {
        DayAgentRunCoordinator.cancel(context, scheduleId, facts.date, recalling = true)
        scope.launch {
            val recalled = repository.recallMessage(scheduleId, facts.date, messageId) ?: return@launch
            val deletedIdSet = recalled.deletedMessageIds.toSet()
            confirmationSnapshots.keys.removeAll { it.first in deletedIdSet }
            actions.forgetFeedback(deletedIdSet)
            editingInputId = null
            attachmentError = null
            attachmentMenuExpanded = false
            inputState.value = recalled.text
            imageAttachments = recalled.images
            if (homePresentation && compactHomeInput && homeResponseVisible) {
                homeSubmittedText = ""
                homeResponseVisible = false
            }
            onFocusInput()
        }
    }

    fun editQueuedInput(input: AgentMailbox.Input<AgentTaskInput>) {
        editingInputId = input.id
        inputState.value = input.value.text
        imageAttachments = input.value.allImages
    }

    fun removeQueuedInput(id: String) {
        DayAgentRunCoordinator.removeInput(scheduleId, date, id)
        if (editingInputId == id) editingInputId = null
    }

    fun guideQueuedInput(facts: DayAgentFacts, id: String) {
        DayAgentRunCoordinator.guideInput(context, scheduleId, facts, id)
    }
}

@Composable
internal fun rememberDayAgentConversationController(
    context: Context,
    scheduleId: Int,
    date: LocalDate,
    repository: DayAgentRepository,
    scope: CoroutineScope,
    initialSending: Boolean,
): DayAgentConversationController = remember(context, scheduleId, date, repository) {
    DayAgentConversationController(
        context = context,
        scheduleId = scheduleId,
        date = date,
        repository = repository,
        scope = scope,
        initialSending = initialSending,
    )
}
