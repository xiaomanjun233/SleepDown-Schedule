package com.xiaomanjun.sleepdownschedule.feature.agent


import com.xiaomanjun.sleepdownschedule.*

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.net.HttpURLConnection
import java.net.URL
import com.xiaomanjun.sleepdownschedule.core.ai.agentTextFromJson
import com.xiaomanjun.sleepdownschedule.feature.ai.files.AiMaterialWorkspace
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiImportSettings
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderPresets
import com.xiaomanjun.sleepdownschedule.feature.ai.model.StructuredOutputMode
import com.xiaomanjun.sleepdownschedule.feature.ai.model.isOfficialOpenAIBaseUrl
import com.xiaomanjun.sleepdownschedule.feature.ai.model.normalizeAiBaseUrlForProvider
import com.xiaomanjun.sleepdownschedule.feature.ai.model.normalizedForRequest
import com.xiaomanjun.sleepdownschedule.feature.ai.model.putChatSamplingAndReasoning
import com.xiaomanjun.sleepdownschedule.feature.ai.model.toProviderConfig
import com.xiaomanjun.sleepdownschedule.feature.ai.model.usesMimoProtocol
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportHttpPhase
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportInteraction
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportNetworkContext
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiServiceResponseException
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.ChatCompletionSseAccumulator
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.finishAiImportStream
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.forEachSseDataLine
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.formatAiRequestError
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.openAiPostConnection
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.parseSseJsonObject
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.postJson
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.readAiBoundedText

private val AgentChatJson = Json { ignoreUnknownKeys = true; isLenient = true }

internal fun AiImportSettings.usesOfficialOpenAiEndpoint(): Boolean =
    profile.id == AiProviderPresets.openAI.id &&
        isOfficialOpenAIBaseUrl(normalizeAiBaseUrlForProvider(profile.id, profile.baseUrl))

internal fun AiImportSettings.usesDeepSeekChatEndpoint(): Boolean =
    profile.id == AiProviderPresets.deepSeek.id ||
        runCatching {
            URL(normalizeAiBaseUrlForProvider(profile.id, profile.baseUrl)).host
                .equals("api.deepseek.com", ignoreCase = true)
        }.getOrDefault(false)

/**
 * OpenAI-compatible Chat Completions wire transport.
 *
 * Agent orchestration and local tool execution stay in [DayAgentService]; this class owns request
 * serialization, authentication, HTTP, and streaming response normalization.
 */
internal class DayAgentChatTransport(
    private val interaction: AiImportInteraction? = null,
    private val onReasoning: ((String) -> Unit)? = null
) {
    fun post(settings: AiImportSettings, body: String, imageCount: Int = 0): String {
        if (interaction != null) {
            val path = settings.profile.chatCompletionsPath.trim('/')
            val base = if (path.isEmpty()) settings.profile.baseUrl.trim().trimEnd('/')
                else normalizeAiBaseUrlForProvider(settings.profile.id, settings.profile.baseUrl).trimEnd('/')
            return postJson(if (path.isEmpty()) base else "$base/$path", settings.apiKey, body,
                settings.profile.authType, settings.profile.id,
                AiImportNetworkContext(
                    "AGENT",
                    imageCount = imageCount,
                    interaction = interaction,
                    onReasoningUpdate = onReasoning,
                    onPhase = interaction.onHttpPhase
                ))
        }
        val connection = openConnection(settings, body, stream = false)
        return try {
            connection.readResponse(settings.profile.id)
        } catch (error: Throwable) {
            interaction?.checkActive()
            throw error
        } finally {
            connection.disconnect()
        }
    }

    fun stream(
        settings: AiImportSettings,
        body: String,
        onDelta: (String) -> Unit,
        onUsage: (AgentTokenUsage) -> Unit
    ): String {
        fun phase(value: AiImportHttpPhase) {
            interaction?.checkActive()
            interaction?.onTransportPhase?.invoke(value)
        }
        phase(AiImportHttpPhase.REQUEST_CREATED)
        phase(AiImportHttpPhase.BODY_WRITE_START)
        val connection = openConnection(settings, body, stream = true)
        return try {
            phase(AiImportHttpPhase.BODY_WRITE_END)
            val code = connection.responseCode
            phase(AiImportHttpPhase.HEADERS_RECEIVED)
            if (code !in 200..299) {
                val error = connection.errorStream
                    ?.bufferedReader()
                    ?.use { it.readAiBoundedText() }
                    .orEmpty()
                    .take(300)
                throw AiServiceResponseException(formatAiRequestError(code, error, settings.profile.id), error, httpStatus = code)
            }
            if (!connection.contentType.orEmpty().contains("text/event-stream", ignoreCase = true)) {
                phase(AiImportHttpPhase.BODY_READ_START)
                val response = connection.inputStream.bufferedReader().use { it.readAiBoundedText() }
                interaction?.checkActive()
                onUsage(parseAgentTokenUsage(response))
                val content = parseFullChatContent(response)
                onDelta(content)
                finishAiImportStream(content, publishFinal = {
                    interaction?.publishStream(false, force = true) { content }
                }, onEnd = { phase(AiImportHttpPhase.STREAM_END) })
            } else {
                val result = StringBuilder()
                val importStream = interaction?.let { ChatCompletionSseAccumulator() }
                var hasFinalContent = false
                var finishReason = ""
                var firstEvent = true
                connection.forEachSseDataLine(checkActive = { interaction?.checkActive() }) { data ->
                    if (firstEvent) {
                        firstEvent = false
                        phase(AiImportHttpPhase.FIRST_EVENT)
                    }
                    val event = (if (importStream == null) parseSseJsonObject(data) else importStream.consumeEvent(data))
                        ?: return@forEachSseDataLine
                    importStream?.activities?.forEach { interaction?.publishActivity(it) }
                    importStream?.let { interaction?.publishStream(it.reasoning.isNotEmpty()) { it.courseOutput } }
                    val usage = agentTokenUsage(event)
                    if (!usage.isEmpty) onUsage(usage)
                    val content = runCatching {
                        val choice = event["choices"]
                            ?.jsonArray
                            ?.firstOrNull()
                            ?.jsonObject
                            ?: return@runCatching ""
                        (choice["finish_reason"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
                            ?.takeIf(String::isNotBlank)?.let { finishReason = it }
                        val streamed = choice["delta"]?.jsonObject
                        agentTextFromJson(streamed?.get("content"))
                            .ifBlank { agentTextFromJson(choice["text"]) }
                    }.getOrNull().orEmpty()
                    if (content.isNotEmpty()) {
                        hasFinalContent = true
                        result.append(content)
                        onDelta(content)
                    }
                }
                check(finishReason == "stop" || (finishReason.isEmpty() && hasFinalContent)) { "AI 最终回复未正常结束，请重试。" }
                if (!hasFinalContent) throw MissingAgentBodyException()
                finishAiImportStream(result.toString(), publishFinal = {
                    interaction?.publishStream(importStream?.reasoning?.isNotEmpty() == true, force = true) { result.toString() }
                }, onEnd = { phase(AiImportHttpPhase.STREAM_END) })
            }
        } catch (error: Throwable) {
            interaction?.checkActive()
            throw error
        } finally {
            connection.disconnect()
        }
    }

    fun body(
        settings: AiImportSettings,
        messages: List<Pair<String, String>>,
        stream: Boolean
    ): String = buildJsonObject {
        put("model", settings.profile.defaultModel)
        put("stream", stream)
        if (AiProviderPresets.isManagedFreeId(settings.profile.id) && settings.profile.managedReasoningOptions != null) {
            put("reasoning_effort", settings.profile.reasoningEffort.apiValue)
        } else put("temperature", 0.55)
        put("messages", buildJsonArray {
            messages.forEach { (role, content) ->
                add(buildJsonObject {
                    put("role", role)
                    put("content", content)
                })
            }
        })
        if (!stream && settings.profile.structuredOutputMode == StructuredOutputMode.JSON_OBJECT) {
            put("response_format", buildJsonObject { put("type", "json_object") })
        }
    }.toString()

    fun agentBody(
        settings: AiImportSettings,
        messages: List<JsonObject>,
        stream: Boolean,
        includeTools: Boolean,
        includeMemoryTool: Boolean = false,
        forceMiMoWebSearch: Boolean = false,
        excludedTools: Set<AgentToolName> = emptySet(),
        importWorkspace: Boolean = false,
        materials: com.xiaomanjun.sleepdownschedule.feature.ai.files.AiMaterialWorkspace? = null
    ): String = buildJsonObject {
        val config = settings.toProviderConfig().normalizedForRequest()
        put("model", config.model)
        put("stream", stream)
        when {
            AiProviderPresets.isManagedFreeId(config.providerId) && config.managedReasoningControlled -> {
                put("reasoning_effort", config.reasoningEffort.apiValue)
            }
            settings.usesDeepSeekChatEndpoint() -> {
                putChatSamplingAndReasoning(config)
            }
            else -> {
                put("temperature", 0.35)
            }
        }
        if (config.usesMimoProtocol()) {
            put("max_completion_tokens", 131072)
        }
        if (settings.usesOfficialOpenAiEndpoint()) put("store", false)
        val policy = com.xiaomanjun.sleepdownschedule.core.ai.AgentContextPolicy(config.contextWindowTokens)
        val projection = policy.project(messages, responses = false)
        policy.requireFits(projection.messages)
        put("messages", buildJsonArray { projection.messages.forEach(::add) })
        if (includeTools) {
            put(
                "tools",
                agentToolDefinitions(
                    includeMiMoWebSearch = !importWorkspace && supportsMiMoOfficialWebSearch(
                        providerId = config.providerId,
                        baseUrl = config.baseUrl,
                        model = config.model
                    ),
                    forceMiMoWebSearch = !importWorkspace && forceMiMoWebSearch,
                    includeMemoryTool = includeMemoryTool,
                    // Several compatible providers reject this Chat Completions extension.
                    strictFunctions = settings.usesOfficialOpenAiEndpoint(),
                    excludedTools = excludedTools.filterNot { it.name in projection.rereadTools }.toSet(),
                    importWorkspace = importWorkspace,
                    materialSource = materials?.hasReadableText == true,
                    materialImages = materials?.canView == true && AiProviderPresets.supportsImageInput(settings.profile),
                    workspaceTools = materials?.taskWorkspace?.definitions(
                        responses = false,
                        strict = settings.usesOfficialOpenAiEndpoint()
                    ).orEmpty()
                )
            )
            put("tool_choice", "auto")
        } else if (settings.usesDeepSeekChatEndpoint()) {
            // DeepSeek otherwise occasionally serializes an imagined function as DSML text even
            // though this final-answer request intentionally exposes no native tools.
            put("tool_choice", "none")
        }
    }.toString()

    private fun openConnection(
        settings: AiImportSettings,
        body: String,
        stream: Boolean = false
    ): HttpURLConnection {
        val path = settings.profile.chatCompletionsPath.trim('/')
        val base = if (path.isEmpty()) {
            // 未显式配置路径：直接使用下发的完整地址，不再 normalize 剥掉 /chat/completions 等后缀
            settings.profile.baseUrl.trim().trimEnd('/')
        } else {
            normalizeAiBaseUrlForProvider(settings.profile.id, settings.profile.baseUrl).trimEnd('/')
        }
        val bodyBytes = body.toByteArray(Charsets.UTF_8)
        val connection = openAiPostConnection(
            url = if (path.isEmpty()) base else "$base/$path",
            apiKey = settings.apiKey,
            authType = settings.profile.authType,
            contentType = "application/json; charset=utf-8",
            accept = if (stream) "text/event-stream" else "application/json"
        )
        try {
            interaction?.attach(connection)
            connection.setFixedLengthStreamingMode(bodyBytes.size)
            connection.outputStream.use { it.write(bodyBytes) }
            return connection
        } catch (error: Throwable) {
            connection.disconnect()
            interaction?.checkActive()
            throw error
        }
    }
}

internal fun parseFullChatContent(response: String): String {
    val root = AgentChatJson.parseToJsonElement(response).jsonObject
    val choice = root["choices"]?.jsonArray?.firstOrNull()?.jsonObject
        ?: throw MissingAgentBodyException()
    val message = choice["message"]?.jsonObject
    return agentTextFromJson(message?.get("content"))
        .ifBlank { agentTextFromJson(choice["text"]) }
        .takeIf(String::isNotBlank)
        ?: throw MissingAgentBodyException()
}

internal class MissingAgentBodyException : IllegalStateException("AI 没有返回最终正文")

private fun HttpURLConnection.readResponse(providerId: String): String {
    val code = responseCode
    val stream = if (code in 200..299) inputStream else errorStream
    val text = stream?.bufferedReader()?.use { it.readAiBoundedText() }.orEmpty()
    if (code !in 200..299) {
        throw AiServiceResponseException(formatAiRequestError(code, text, providerId), text, httpStatus = code)
    }
    return text
}
