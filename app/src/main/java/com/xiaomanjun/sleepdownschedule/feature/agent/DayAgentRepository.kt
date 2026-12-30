package com.xiaomanjun.sleepdownschedule.feature.agent
import com.xiaomanjun.sleepdownschedule.AppDatabase
import com.xiaomanjun.sleepdownschedule.data.repository.ScheduleRepository
import com.xiaomanjun.sleepdownschedule.model.AgentMessageEntity

import com.xiaomanjun.sleepdownschedule.data.repository.scheduleData
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.UUID
import com.xiaomanjun.sleepdownschedule.core.ai.AgentImageAttachment
import com.xiaomanjun.sleepdownschedule.core.ai.AgentRunStatus
import com.xiaomanjun.sleepdownschedule.core.ai.withAgentStatus
import com.xiaomanjun.sleepdownschedule.data.preferences.DayAgentPreferences
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportInteraction

data class RecalledDayAgentMessage(
    val text: String,
    val images: List<AgentImageAttachment>,
    val deletedMessageIds: List<Long>
)

class DayAgentRepository(
    private val context: Context,
    private val database: AppDatabase = context.scheduleData.database
) {
    companion object {
        private val messageMutex = Mutex()
        // Repositories for the screen and the foreground service share the same process and Room DB.
        private val activeInputs = mutableSetOf<Long>()
    }

    private val dao = database.agentDao()
    private val scheduleRepository = ScheduleRepository(database)
    private val service = DayAgentService(context.applicationContext)
    fun observeMessages(scheduleId: Int, date: LocalDate): Flow<List<AgentMessageEntity>> =
        dao.observeMessages(scheduleId, date.toString()).distinctUntilChanged()

    suspend fun recallMessage(
        scheduleId: Int,
        date: LocalDate,
        messageId: Long
    ): RecalledDayAgentMessage? = withContext(Dispatchers.IO) {
        messageMutex.withLock {
            val sessionMessages = dao.getSessionMessages(scheduleId, date.toString())
            val targetIndex = sessionMessages.indexOfFirst { it.id == messageId && it.role == "user" }
            if (targetIndex < 0) return@withLock null
            val parsed = parseAgentMessageContent(sessionMessages[targetIndex].content)
            val directory = File(context.filesDir, "agent_attachments")
            val restoredImages = parsed.attachmentFileNames.mapNotNull { fileName ->
                if (!ManagedAgentAttachmentName.matches(fileName)) return@mapNotNull null
                val file = File(directory, fileName)
                if (!file.isFile) return@mapNotNull null
                val bytes = runCatching { file.readBytes() }.getOrNull() ?: return@mapNotNull null
                val mimeType = when (file.extension.lowercase()) {
                    "png" -> "image/png"
                    "webp" -> "image/webp"
                    else -> "image/jpeg"
                }
                AgentImageAttachment(
                    mimeType = mimeType,
                    base64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP),
                    sourceName = fileName
                )
            }
            val deletedIds = sessionMessages.drop(targetIndex).map { it.id }
            deletedIds.chunked(200).forEach { chunk ->
                dao.deleteMessagesByIds(chunk)
            }
            val referencedNames = dao.getAllMessageContents()
                .flatMap { parseAgentMessageContent(it).attachmentFileNames }
                .toSet()
            val existingNames = directory.listFiles()
                ?.asSequence()
                ?.filter { it.isFile }
                ?.map { it.name }
                ?.toSet()
                .orEmpty()
            orphanedAgentAttachmentNames(existingNames, referencedNames).forEach { fileName ->
                runCatching { File(directory, fileName).delete() }
            }
            RecalledDayAgentMessage(
                text = parsed.text,
                images = restoredImages,
                deletedMessageIds = deletedIds
            )
        }
    }

    suspend fun cleanup(today: LocalDate) {
        messageMutex.withLock {
            // A process death can leave the just-inserted user turn in PENDING forever. Retain it
            // for the UI, but mark old attempts failed so they can never masquerade as live work.
            dao.failPendingMessagesBefore(System.currentTimeMillis() - 10 * 60 * 1_000L, activeInputs.toList())
            val oldest = today.minusDays(2).toString()
            dao.deleteMessagesBefore(oldest)
            dao.deleteSessionsBefore(oldest)
            val referencedNames = dao.getAllMessageContents()
                .flatMap { parseAgentMessageContent(it).attachmentFileNames }
                .toSet()
            val directory = File(context.filesDir, "agent_attachments")
            val existingNames = directory.listFiles()
                ?.asSequence()
                ?.filter { it.isFile }
                ?.map { it.name }
                ?.toSet()
                .orEmpty()
            orphanedAgentAttachmentNames(existingNames, referencedNames).forEach { fileName ->
                runCatching { File(directory, fileName).delete() }
            }
        }
    }

    private suspend fun insertPendingMessage(
        scheduleId: Int,
        date: LocalDate,
        text: String,
        images: List<AgentImageAttachment>
    ): Long = messageMutex.withLock {
        val created = mutableListOf<File>()
        try {
            val names = images.map { attachment ->
                val directory = File(context.filesDir, "agent_attachments").apply { mkdirs() }
                val extension = when (attachment.mimeType.lowercase()) {
                    "image/png" -> "png"
                    "image/webp" -> "webp"
                    else -> "jpg"
                }
                val fileName = "${UUID.randomUUID()}.$extension"
                val target = File(directory, fileName)
                created += target
                target.writeBytes(
                    android.util.Base64.decode(attachment.base64, android.util.Base64.DEFAULT)
                )
                fileName
            }
            // Finish recording the row and its attachment ownership together even on cancellation.
            withContext(NonCancellable) {
                dao.insertMessage(
                    AgentMessageEntity(
                        scheduleId = scheduleId,
                        sessionDate = date.toString(),
                        role = "user",
                        content = agentMessageContent(text, names),
                        createdAt = System.currentTimeMillis(),
                        status = "PENDING"
                    )
                ).also { activeInputs.add(it) }
            }
        } catch (error: Throwable) {
            created.forEach { it.delete() }
            throw error
        }
    }

    suspend fun sendMessage(
        scheduleId: Int,
        facts: DayAgentFacts,
        question: String,
        imageAttachment: AgentImageAttachment? = null,
        onStatus: (AgentRunStatus) -> Unit,
        onDelta: (String) -> Unit,
        onStreamReset: () -> Unit = {},
        interaction: AiImportInteraction? = null,
        imageAttachments: List<AgentImageAttachment> = emptyList()
    ): Result<String> = runCatching {
        require(scheduleId == facts.scheduleId) {
            "课表已切换，请重新发送这条消息"
        }
        val requestClock = ZonedDateTime.now()
        val requestDate = requestClock.toLocalDate()
        require(facts.date == requestDate) {
            "系统日期已变化，请重新发送这条消息"
        }
        val stored = scheduleRepository.snapshot()
        require(stored.config.id == scheduleId) { "课表已切换，请重新发送这条消息" }
        cleanup(facts.date)
        val userMessageId = insertPendingMessage(
            scheduleId, facts.date, question, listOfNotNull(imageAttachment) + imageAttachments
        )
        val acceptedUserIds = mutableListOf<Long>()
        val previousAccepted = interaction?.onAcceptedInputSuspend
        try {
            DayAgentPreferences.noteConversationTurn(context, facts.date)
            interaction?.onAcceptedInputSuspend = { input ->
                acceptedUserIds += insertPendingMessage(scheduleId, facts.date, input.text, input.allImages)
                previousAccepted?.invoke(input)
            }
            val history = dao.getReadySessionMessages(scheduleId, facts.date.toString())
            /*
             * UI facts deliberately stay cheap. Rich period-scheme facts are read here, immediately
             * before the model turn, so GET_PERIODS always reflects the active schedule's persisted
             * database state instead of a stale Compose snapshot.
             */
            val campusSnapshot = runCatching { loadAgentCampusSnapshot(context) }
                .getOrDefault(AgentCampusSnapshot())
            val freshFacts = buildDayAgentFacts(
                courses = stored.courses, periods = stored.periods, config = stored.config,
                date = requestDate, weather = facts.weather,
                scheduleName = stored.schedules.firstOrNull { it.id == scheduleId }?.name,
                now = requestClock.toLocalDateTime(), settingContext = context,
                timetableCatalog = stored.timetableCatalog,
                schedules = stored.schedules.map { AgentScheduleSummary(it.id, it.name, it.isActive) },
                campus = campusSnapshot
            ).copy(
                timeZoneId = requestClock.zone.id,
                utcOffset = requestClock.offset.id
            )
            val currentFacts = runCatching {
                val schemes = scheduleRepository.loadPeriodSchemes(scheduleId)
                freshFacts.copy(
                    periodSchemes = schemes.schemes.map { draft ->
                        AgentPeriodSchemeSnapshot(
                            id = draft.scheme.id,
                            name = draft.scheme.name,
                            mode = draft.scheme.mode,
                            isActive = draft.scheme.id == schemes.activeSchemeId,
                            classDurationMinutes = draft.scheme.classDurationMinutes,
                            breakDurationMinutes = draft.scheme.breakDurationMinutes,
                            morningStartTime = draft.scheme.morningStartTime,
                            noonStartTime = draft.scheme.noonStartTime,
                            afternoonStartTime = draft.scheme.afternoonStartTime,
                            eveningStartTime = draft.scheme.eveningStartTime,
                            specialBreaks = draft.specialBreaks,
                            overriddenPeriods = draft.overriddenPeriods,
                            times = draft.times.sortedBy { it.periodIndex }
                        )
                    },
                    activePeriodSchemeId = schemes.activeSchemeId
                )
            }.getOrElse { freshFacts }
            var executionStatuses = emptyList<AgentRunStatus>()
            fun recordStatus(status: AgentRunStatus) {
                executionStatuses = executionStatuses.withAgentStatus(status)
                onStatus(status)
            }
            val answer = (if (interaction == null) service else DayAgentService(context.applicationContext, interaction)).chat(
                facts = currentFacts,
                history = history,
                question = question,
                imageAttachment = imageAttachment,
                imageAttachments = imageAttachments,
                onStatus = ::recordStatus,
                onDelta = onDelta,
                onStreamReset = onStreamReset
            )
            val cleanAnswer = visibleAgentAnswer(answer)
                .takeIf(String::isNotBlank)
                ?: throw IllegalStateException("AI 没有返回可显示的最终答复，请重试")
            // Recall reads and removes a suffix of the session under the same lock.
            messageMutex.withLock {
                dao.completeTurn(
                    listOf(userMessageId) + acceptedUserIds,
                    AgentMessageEntity(
                        scheduleId = scheduleId,
                        sessionDate = facts.date.toString(),
                        role = "assistant",
                        content = agentMessageWithRunTrace(cleanAnswer, executionStatuses),
                        createdAt = System.currentTimeMillis(),
                        status = "READY"
                    )
                )
            }
            cleanAnswer
        } catch (error: Throwable) {
            withContext(NonCancellable) {
                (listOf(userMessageId) + acceptedUserIds).forEach { id ->
                    runCatching { dao.failPendingInput(id, scheduleId, facts.date.toString()) }
                        .onFailure { error.addSuppressed(it) }
                }
            }
            throw error
        } finally {
            interaction?.onAcceptedInputSuspend = previousAccepted
            withContext(NonCancellable) {
                messageMutex.withLock {
                    activeInputs.remove(userMessageId)
                    activeInputs.removeAll(acceptedUserIds.toSet())
                }
            }
        }
    }
}

private val ManagedAgentAttachmentName =
    Regex("""^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}\.(?:jpg|png|webp)$""")

internal fun agentImportAttachmentFile(filesDir: File, userContent: String): File? {
    val name = parseAgentMessageContent(userContent).attachmentFileName ?: return null
    if (!ManagedAgentAttachmentName.matches(name)) return null
    return File(File(filesDir, "agent_attachments"), name).takeIf(File::isFile)
}

internal fun orphanedAgentAttachmentNames(
    existingNames: Set<String>,
    referencedNames: Set<String>
): Set<String> = existingNames.filterTo(mutableSetOf()) { fileName ->
    ManagedAgentAttachmentName.matches(fileName) && fileName !in referencedNames
}
