package com.xiaomanjun.sleepdownschedule.feature.agent

import com.xiaomanjun.sleepdownschedule.core.ai.AgentHarness

import com.xiaomanjun.sleepdownschedule.*
import java.net.HttpURLConnection
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import com.xiaomanjun.sleepdownschedule.core.ai.AgentRunStatus
import com.xiaomanjun.sleepdownschedule.core.ai.AgentRunStatusIcon
import com.xiaomanjun.sleepdownschedule.core.ai.AgentTaskInput
import com.xiaomanjun.sleepdownschedule.feature.ai.chatgpt.ChatGptInferenceSessions
import com.xiaomanjun.sleepdownschedule.feature.ai.chatgpt.ChatGptUsageStatus
import com.xiaomanjun.sleepdownschedule.feature.ai.chatgpt.chatGptInferenceError
import com.xiaomanjun.sleepdownschedule.feature.ai.chatgpt.chatGptResponsesBody
import com.xiaomanjun.sleepdownschedule.feature.ai.files.AiMaterialWorkspace
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiAuthType
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiImportSettings
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderPresets
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiReasoningEffort
import com.xiaomanjun.sleepdownschedule.feature.ai.model.isOfficialMimoEndpoint
import com.xiaomanjun.sleepdownschedule.feature.ai.model.isOfficialOpenAIBaseUrl
import com.xiaomanjun.sleepdownschedule.feature.ai.model.mimoResponsesEffort
import com.xiaomanjun.sleepdownschedule.feature.ai.model.normalizeAiBaseUrlForProvider
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportHttpPhase
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportInteraction
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportNetworkContext
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiServiceResponseException
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.ResponsesSseAccumulator
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.finishAiImportStream
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.forEachSseDataLine
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.formatAiRequestError
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.openAiPostConnection
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.optionalArray
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.parseSseJsonObject
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.postJson
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.readAiBoundedText
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.readChatGptResponse
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.requireCompletedResponsesStatus

private val AgentResponsesJson = Json { ignoreUnknownKeys = true; isLenient = true }

internal data class AgentResponsesTurn(
    val outputItems: List<JsonObject>,
    val calls: List<AgentToolCall>,
    val content: String,
    val unparsedToolCallCount: Int,
    val usage: AgentTokenUsage
)

/**
 * Responses API Agent transport for official and compatible providers.
 *
 * The app deliberately uses `store=false` and replays complete Responses output items, including
 * opaque reasoning items, so schedule context stays stateless without breaking reasoning/tool
 * continuity.
 */
internal class OpenAiResponsesAgentRunner(
    private val interaction: AiImportInteraction? = null,
    private val onReasoning: ((String) -> Unit)? = null,
    private val request: ((AiImportSettings, JsonObject) -> String)? = null,
    private val materials: AiMaterialWorkspace? = null
) {
    fun readOnlyAnswer(settings: AiImportSettings, instructions: String, input: String): AgentResponsesTurn =
        parseAgentResponsesTurn(post(settings, responsesBody(
            settings, instructions, listOf(buildJsonObject { put("role", "user"); put("content", input) }),
            stream = false, includeTools = false, includeMemoryTool = false,
            excludedTools = emptySet(), reasoningEffort = settings.profile.reasoningEffort
        )))

    fun chat(
        settings: AiImportSettings,
        chatMessages: List<JsonObject>,
        includeMemoryTool: Boolean,
        onStatus: (AgentRunStatus) -> Unit,
        onDelta: (String) -> Unit,
        onStreamReset: () -> Unit,
        executeTool: (AgentToolCall) -> AgentToolResult,
        cachedTools: Set<AgentToolName> = emptySet(),
        cachedResults: Map<String, AgentToolResult> = emptyMap(),
        validateAnswer: (String) -> String? = { null },
        telemetry: DayAgentTurnTelemetry,
        harness: AgentHarness = AgentHarness(MaxAgentToolRounds, checkActive = { interaction?.checkActive() }),
        turnTools: AgentTurnToolSession = AgentTurnToolSession(cachedResults, harness, executeTool),
        importWorkspace: Boolean = false,
        acceptSteering: () -> List<AgentTaskInput> = { interaction?.acceptSteering().orEmpty() }
    ): String {
        val includeImageDetail = settings.usesOfficialOpenAiEndpoint() ||
            settings.profile.id == AiProviderPresets.chatGpt.id
        val instructions = chatMessages
            .filter { it["role"]?.jsonPrimitive?.contentOrNull == "system" }
            .mapNotNull { it["content"]?.jsonPrimitive?.contentOrNull }
            .joinToString("\n\n")
        val input = chatMessages
            .filterNot { it["role"]?.jsonPrimitive?.contentOrNull == "system" }
            .map { toResponsesInputMessage(it, includeImageDetail) }
            .toMutableList()
        val loop = AgentDecisionLoop(
            harness, turnTools, telemetry, importWorkspace, cachedTools,
            { interaction?.hasSteering() == true }, validateAnswer, onStatus, onDelta
        )
        var toolAvailabilityRetryRequested = false
        val initialReadRequired = settings.profile.id == AiProviderPresets.chatGpt.id &&
            !importWorkspace && agentNeedsScheduleRead(chatMessages)

        return harness.run(step = step@ { round ->
            val supplements = acceptSteering()
            input += supplements.map { toResponsesInputMessage(agentUserMessage(it.text, it.allImages), includeImageDetail) }
            loop.beginStep(supplements.isNotEmpty())
            telemetry.requestStarted()
            val requireRead = (initialReadRequired && round == 0) ||
                (toolAvailabilityRetryRequested && round == 1)
            val decision = parseAgentResponsesTurn(
                post(
                    settings,
                    responsesBody(
                        settings = settings,
                        instructions = instructions + "\n\n" + loop.instruction,
                        input = input,
                        stream = interaction != null,
                        includeTools = true,
                        includeMemoryTool = includeMemoryTool,
                        excludedTools = loop.excludedTools,
                        reasoningEffort = settings.profile.reasoningEffort,
                        importWorkspace = importWorkspace,
                        requireRead = requireRead
                    ),
                    imageCount = countResponsesInputImages(input)
                )
            )
            telemetry.recordUsage(decision.usage)
            telemetry.recordDecisionRound(decision.calls.size)
            // Preserve opaque reasoning even when retrying an empty response without tool calls.
            input += com.xiaomanjun.sleepdownschedule.core.ai.newResponseItems(input, decision.outputItems).map { it.jsonObject }
            if (decision.calls.isEmpty()) {
                if (interaction?.hasSteering() == true) return@step AgentHarness.Next.Continue
                val toolFeedback = if (settings.profile.id == AiProviderPresets.chatGpt.id && round <= 1)
                    agentLocalToolAvailabilityFeedback(decision.content) else null
                if ((toolFeedback != null || requireRead) && round == 0) {
                    toolAvailabilityRetryRequested = true
                    input += buildJsonObject {
                        put("role", "user")
                        put("content", toolFeedback ?: "本轮是读取应用课表的请求。请先调用已提供的只读课表函数，再根据返回的真实数据回答。")
                    }
                    onStatus(AgentRunStatus(AgentRunStatusIcon.THINKING, "重新核对应用工具"))
                    return@step AgentHarness.Next.Continue
                }
                if ((toolFeedback != null || requireRead) && toolAvailabilityRetryRequested) {
                    val outputTypes = decision.outputItems.mapNotNull {
                        it["type"]?.jsonPrimitive?.contentOrNull?.takeIf { type -> type.matches(Regex("[a-z_]{1,40}")) }
                    }.distinct().take(6).joinToString(",").ifBlank { "empty" }
                    ChatGptUsageStatus.failed(diagnostic = "local_tools_not_returned; output_types=$outputTypes")
                    val diagnostic = "ChatGPT 本次未返回可执行的课表工具调用，本次没有修改课程。可在 AI 设置查看调用诊断。"
                    onDelta(diagnostic)
                    return@step AgentHarness.Next.Complete(diagnostic)
                }
                return@step loop.answer(decision.content) { feedback ->
                    input += buildJsonObject { put("role", "user"); put("content", feedback) }
                }
            }
            loop.tools(decision.calls, decision.content) { results ->
                results.forEach { result ->
                    if (!com.xiaomanjun.sleepdownschedule.core.ai.responseToolReceipt(input, result.callId)) {
                        input += buildJsonObject {
                            put("type", "function_call_output")
                            put("call_id", result.callId)
                            put("output", result.content)
                        }
                    } else if (!result.success) {
                        input += buildJsonObject { put("role", "user"); put("content", result.content) }
                    }
                }
                input += agentMaterialImageMessages(results).map { toResponsesInputMessage(it, includeImageDetail) }
            }
        }, converge = {
            fun body(stage: String, stream: Boolean, problem: AgentPlanValidationException? = null) =
                responsesBody(
                    settings = settings,
                    instructions = instructions + "\n\n" + stage,
                    input = if (problem == null) input else input + listOf(
                        buildJsonObject { put("role", "assistant"); put("content", problem.answer) },
                        buildJsonObject { put("role", "user"); put("content", problem.feedback) }
                    ),
                    stream = stream,
                    includeTools = false,
                    includeMemoryTool = false,
                    excludedTools = emptySet(),
                    reasoningEffort = settings.profile.reasoningEffort
                )
            loop.finish(onStreamReset, stream = { instruction, delta ->
                stream(settings, body(instruction, true), delta, telemetry::recordUsage)
            }, repair = { instruction, problem ->
                val turn = parseAgentResponsesTurn(post(settings, body(instruction, false, problem)))
                telemetry.recordUsage(turn.usage)
                turn.content
            })
        })
    }

    private fun responsesBody(
        settings: AiImportSettings,
        instructions: String,
        input: List<JsonObject>,
        stream: Boolean,
        includeTools: Boolean,
        includeMemoryTool: Boolean,
        excludedTools: Set<AgentToolName>,
        reasoningEffort: AiReasoningEffort,
        importWorkspace: Boolean = false,
        requireRead: Boolean = false
    ): JsonObject = buildJsonObject {
        put("model", settings.profile.defaultModel)
        put("store", false)
        put("stream", stream)
        put("instructions", instructions)
        val policy = com.xiaomanjun.sleepdownschedule.core.ai.AgentContextPolicy(settings.profile.contextWindowTokens)
        val projection = policy.project(input, responses = true).messages
        policy.requireFits(projection)
        put("input", JsonArray(projection))
        put("reasoning", buildJsonObject {
            put("effort", if (isOfficialMimoEndpoint(settings.profile.baseUrl)) mimoResponsesEffort(reasoningEffort) else reasoningEffort.apiValue)
            if (
                settings.profile.id == AiProviderPresets.openAI.id &&
                isOfficialOpenAIBaseUrl(settings.profile.baseUrl)
            ) {
                put("summary", "auto")
            }
        })
        when (settings.profile.id) {
            AiProviderPresets.deepSeek.id -> put("max_output_tokens", 393216)
            AiProviderPresets.mimo.id,
            AiProviderPresets.mimoTokenPlan.id,
            AiProviderPresets.dailyFree.id -> put("max_output_tokens", 131072)
        }
        if (includeTools) {
            val tools = agentResponsesToolDefinitions(includeMemoryTool,
                if (requireRead) emptySet() else excludedTools, importWorkspace = importWorkspace,
                materialSource = materials?.hasReadableText == true,
                materialImages = materials?.canView == true && AiProviderPresets.supportsImageInput(settings.profile),
                workspaceTools = materials?.taskWorkspace?.definitions(responses = false, strict = true).orEmpty())
            put("tools", if (requireRead) agentReadRecoveryTools(tools) else tools)
            put("tool_choice", if (requireRead) "required" else "auto")
        }
    }

    private fun post(settings: AiImportSettings, body: JsonObject, imageCount: Int = 0): String {
        request?.let { return it(settings, body) }
        if (interaction != null) {
            val path = settings.profile.responsesPath.trim('/')
            val base = if (path.isEmpty()) settings.profile.baseUrl.trim().trimEnd('/')
                else normalizeAiBaseUrlForProvider(settings.profile.id, settings.profile.baseUrl).trimEnd('/')
            return postJson(if (path.isEmpty()) base else "$base/$path", settings.apiKey, body.toString(),
                settings.profile.authType, settings.profile.id,
                AiImportNetworkContext("AGENT", imageCount = imageCount, interaction = interaction, onReasoningUpdate = onReasoning, onPhase = interaction.onHttpPhase))
        }
        if (settings.profile.id == AiProviderPresets.chatGpt.id) {
            val connection = open(settings, body, stream = false)
            return try {
                checkChatGptResponse(connection)
                connection.readChatGptResponse(checkActive = { interaction?.checkActive() })
            } finally {
                ChatGptInferenceSessions.release(connection)
                connection.disconnect()
            }
        }
        val connection = open(settings, body, stream = false)
        val code = connection.responseCode
        val source = if (code in 200..299) connection.inputStream else connection.errorStream
        val response = source?.bufferedReader()?.use { it.readAiBoundedText() }.orEmpty()
        connection.disconnect()
        if (code !in 200..299) {
            throw AiServiceResponseException(formatAiRequestError(code, response, settings.profile.id), response, httpStatus = code)
        }
        return response
    }

    private fun stream(
        settings: AiImportSettings,
        body: JsonObject,
        onDelta: (String) -> Unit,
        onUsage: (AgentTokenUsage) -> Unit
    ): String {
        fun phase(value: AiImportHttpPhase) {
            interaction?.checkActive()
            interaction?.onTransportPhase?.invoke(value)
        }
        phase(AiImportHttpPhase.REQUEST_CREATED)
        phase(AiImportHttpPhase.BODY_WRITE_START)
        val connection = open(settings, body, stream = true)
        try {
        phase(AiImportHttpPhase.BODY_WRITE_END)
        val code = connection.responseCode
        phase(AiImportHttpPhase.HEADERS_RECEIVED)
        val chatGpt = settings.profile.id == AiProviderPresets.chatGpt.id
        if (chatGpt) checkChatGptResponse(connection)
        if (code !in 200..299) {
            val error = connection.errorStream?.bufferedReader()?.use { it.readAiBoundedText() }.orEmpty()
            throw AiServiceResponseException(formatAiRequestError(code, error, settings.profile.id), error, httpStatus = code)
        }
        if (chatGpt) {
            val result = AgentResponsesTextAccumulator()
            var receivedEvent = false
            val response = connection.readChatGptResponse(checkActive = { interaction?.checkActive() }) { payload ->
                if (!receivedEvent) { receivedEvent = true; phase(AiImportHttpPhase.FIRST_EVENT) }
                val event = parseSseJsonObject(payload) ?: return@readChatGptResponse
                result.consume(event).takeIf(String::isNotEmpty)?.let(onDelta)
            }
            val turn = parseAgentResponsesTurn(response)
            onUsage(turn.usage)
            val answer = if (receivedEvent) result.finish() else turn.content
                .takeIf(String::isNotBlank)?.also(onDelta) ?: throw MissingAgentBodyException()
            return finishAiImportStream(answer, publishFinal = {
                interaction?.publishStream(false, force = true) { answer }
            }, onEnd = { phase(AiImportHttpPhase.STREAM_END) })
        }
        if (!connection.contentType.orEmpty().contains("text/event-stream", ignoreCase = true)) {
            phase(AiImportHttpPhase.BODY_READ_START)
            val response = connection.inputStream.bufferedReader().use { it.readAiBoundedText() }
            interaction?.checkActive()
            val turn = parseAgentResponsesTurn(response)
            onUsage(turn.usage)
            val content = turn.content
                .takeIf(String::isNotBlank)
                ?: throw MissingAgentBodyException()
            onDelta(content)
            return finishAiImportStream(content, publishFinal = {
                interaction?.publishStream(false, force = true) { content }
            }, onEnd = { phase(AiImportHttpPhase.STREAM_END) })
        }

        val result = AgentResponsesTextAccumulator()
        val importStream = if (interaction != null || chatGpt) ResponsesSseAccumulator(requireCompleted = chatGpt) else null
        var firstEvent = true
        connection.forEachSseDataLine(checkActive = { interaction?.checkActive() }) { data ->
            if (firstEvent) {
                firstEvent = false
                phase(AiImportHttpPhase.FIRST_EVENT)
            }
            importStream?.consume(data)
            importStream?.activities?.forEach { interaction?.publishActivity(it) }
            importStream?.let { interaction?.publishStream(it.reasoning.isNotEmpty()) { it.courseOutput } }
            val event = parseSseJsonObject(data) ?: return@forEachSseDataLine
            val usage = agentTokenUsage(event)
            if (!usage.isEmpty) onUsage(usage)
            result.consume(event).takeIf(String::isNotEmpty)?.let(onDelta)
        }
        if (chatGpt) ChatGptInferenceSessions.checkActive(connection)
        importStream?.toResponseJson()
        val answer = result.finish()
        return finishAiImportStream(answer, publishFinal = {
            interaction?.publishStream(importStream?.reasoning?.isNotEmpty() == true, force = true) { answer }
        }, onEnd = { phase(AiImportHttpPhase.STREAM_END) })
        } catch (error: Throwable) {
            interaction?.checkActive()
            throw error
        } finally {
            ChatGptInferenceSessions.release(connection)
            connection.disconnect()
        }
    }

    private fun open(settings: AiImportSettings, body: JsonObject, stream: Boolean = false): HttpURLConnection {
        if (settings.profile.id == AiProviderPresets.chatGpt.id) {
            val bodyBytes = chatGptResponsesBody(body).toString().toByteArray(Charsets.UTF_8)
            val connection = openAiPostConnection(
                url = "https://api.openai.com/v1/responses",
                apiKey = "",
                authType = AiAuthType.ChatGptOAuth,
                accept = "text/event-stream",
                model = settings.profile.defaultModel
            )
            return try {
                interaction?.attach(connection)
                connection.setFixedLengthStreamingMode(bodyBytes.size)
                connection.outputStream.use { it.write(bodyBytes) }
                connection
            } catch (error: Throwable) {
                ChatGptInferenceSessions.release(connection)
                connection.disconnect()
                throw error
            }
        }
        val path = settings.profile.responsesPath.trim('/')
        val base = if (path.isEmpty()) {
            // 未显式配置路径：直接使用下发的完整地址，不再 normalize 剥掉 /responses 等后缀
            settings.profile.baseUrl.trim().trimEnd('/')
        } else {
            normalizeAiBaseUrlForProvider(settings.profile.id, settings.profile.baseUrl).trimEnd('/')
        }
        val endpoint = if (path.isEmpty()) base else "$base/$path"
        val bodyBytes = body.toString().toByteArray(Charsets.UTF_8)
        return openAiPostConnection(
            url = endpoint,
            apiKey = settings.apiKey,
            authType = settings.profile.authType,
            contentType = "application/json; charset=utf-8",
            accept = if (stream) "text/event-stream" else "application/json"
        ).apply {
            try {
                interaction?.attach(this)
                setFixedLengthStreamingMode(bodyBytes.size)
                outputStream.use { it.write(bodyBytes) }
            } catch (error: Throwable) {
                disconnect()
                interaction?.checkActive()
                throw error
            }
        }
    }

    private fun checkChatGptResponse(connection: HttpURLConnection) {
        val status = connection.responseCode
        if (status !in 200..299) {
            val body = connection.errorStream?.bufferedReader()?.use { it.readAiBoundedText().take(16_384) }.orEmpty()
            error(chatGptInferenceError(status, body, connection.getHeaderField("x-request-id")))
        }
    }
}
private fun countResponsesInputImages(input: List<JsonObject>): Int =
    input.sumOf { message ->
        val content = message["content"] as? JsonArray ?: return@sumOf 0
        content.count { (it as? JsonObject)?.get("type")?.jsonPrimitive?.contentOrNull == "input_image" }
    }

private fun toResponsesInputMessage(message: JsonObject, includeImageDetail: Boolean): JsonObject {
    val role = message["role"]?.jsonPrimitive?.contentOrNull ?: "user"
    val content = message["content"]
    return buildJsonObject {
        put("role", role)
        when (content) {
            is JsonArray -> put("content", buildJsonArray {
                content.forEach { part ->
                    val item = part as? JsonObject ?: return@forEach
                    when (item["type"]?.jsonPrimitive?.contentOrNull) {
                        "text" -> add(buildJsonObject {
                            put("type", "input_text")
                            put("text", item["text"]?.jsonPrimitive?.contentOrNull.orEmpty())
                        })
                        "image_url" -> add(buildJsonObject {
                            put("type", "input_image")
                            put(
                                "image_url",
                                item["image_url"]?.jsonObject
                                    ?.get("url")?.jsonPrimitive?.contentOrNull.orEmpty()
                            )
                            if (includeImageDetail) put("detail", "high")
                        })
                    }
                }
            })
            is JsonPrimitive -> put("content", content.contentOrNull.orEmpty())
            else -> put("content", "")
        }
    }
}

internal fun parseAgentResponsesTurn(response: String): AgentResponsesTurn {
    val root = AgentResponsesJson.parseToJsonElement(response).jsonObject
    check(root["status"]?.jsonPrimitive?.contentOrNull != "incomplete") {
        "AI 回复未完成，未生成可执行计划，请重试。"
    }
    val rawOutputItems = root.optionalArray("output")
        .mapNotNull { it as? JsonObject }
    val calls = mutableListOf<AgentToolCall>()
    val outputItems = rawOutputItems.mapIndexed { index, item ->
        if (item["type"]?.jsonPrimitive?.contentOrNull != "function_call") return@mapIndexed item
        val namespace = item["namespace"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank)
        val rawName = item["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val call = decodeAgentToolCall(
            item["call_id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: "local-${response.hashCode().toUInt()}-$index",
            if (namespace == null) rawName else "$namespace.$rawName", item["arguments"]
        )
        calls += call
        val rawArguments = item["arguments"]
        JsonObject(item + mapOf(
            "call_id" to JsonPrimitive(call.id),
            "arguments" to if (rawArguments is JsonPrimitive && rawArguments.isString) rawArguments
                else JsonPrimitive(rawArguments?.toString() ?: "{}")
        ))
    }
    val content = buildList {
        root["output_text"]?.jsonPrimitive?.contentOrNull
            ?.takeIf(String::isNotBlank)
            ?.let(::add)
        outputItems.forEach { item ->
            if (item["type"]?.jsonPrimitive?.contentOrNull != "message") return@forEach
            item.optionalArray("content").forEach { part ->
                val partObject = part as? JsonObject ?: return@forEach
                if (partObject["type"]?.jsonPrimitive?.contentOrNull == "output_text") {
                    partObject["text"]?.jsonPrimitive?.contentOrNull
                        ?.takeIf(String::isNotBlank)
                        ?.let(::add)
                }
            }
        }
    }.distinct().joinToString("\n")
    return AgentResponsesTurn(
        outputItems = outputItems,
        calls = calls,
        content = content,
        unparsedToolCallCount = calls.count { it.name == AgentToolName.UNKNOWN },
        usage = agentTokenUsage(root)
    )
}

/** Some compatible endpoints deliver final text only in the completed event. */
internal class AgentResponsesTextAccumulator {
    private val text = StringBuilder()
    private var completed = false

    fun consume(event: JsonObject): String = when (event["type"]?.jsonPrimitive?.contentOrNull) {
        "response.output_text.delta" -> event["delta"]?.jsonPrimitive?.contentOrNull.orEmpty()
            .also(text::append)
        "response.completed" -> {
            val response = event["response"] as? JsonObject
                ?: error("AI 完成事件缺少响应正文")
            requireCompletedResponsesStatus(response, response.toString())
            completed = true
            val complete = parseAgentResponsesTurn(response.toString()).content
            if (complete.isBlank()) "" else {
                check(complete.startsWith(text.toString())) { "AI 最终正文与流式内容不一致，请重试。" }
                complete.substring(text.length).also(text::append)
            }
        }
        "response.incomplete" -> error("AI 回复未完成，未生成可执行计划，请重试。")
        "response.failed", "error" -> {
            val response = event["response"] as? JsonObject
            val error = (event["error"] as? JsonObject) ?: (response?.get("error") as? JsonObject)
            error(error?.get("message")?.jsonPrimitive?.contentOrNull ?: "AI 流式响应失败")
        }
        else -> ""
    }

    fun finish(): String {
        check(completed) { "AI 最终回复未收到完成事件，请重试。" }
        return text.toString().takeIf(String::isNotBlank) ?: throw MissingAgentBodyException()
    }
}
