package com.xiaomanjun.sleepdownschedule.feature.importing

import android.os.SystemClock
import android.util.Log
import com.xiaomanjun.sleepdownschedule.*
import com.xiaomanjun.sleepdownschedule.core.remoteconfig.*
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive


private fun request(url: String, apiKey: String, method: String, body: ByteArray, contentType: String): String {
    val connection = (URL(url).openConnection() as HttpURLConnection).apply {
        requestMethod = method
        connectTimeout = 30_000
        readTimeout = 600_000
        doOutput = true
        setRequestProperty("Authorization", "Bearer $apiKey")
        setRequestProperty("Content-Type", contentType)
        setRequestProperty("Accept", "application/json")
    }
    return try {
        connection.setFixedLengthStreamingMode(body.size)
        connection.outputStream.use { it.write(body) }
        val status = connection.responseCode
        val stream = if (status in 200..299) connection.inputStream else connection.errorStream
        val text = stream?.bufferedReader()?.use { it.readAiBoundedText() }.orEmpty()
        if (status !in 200..299) throw AiServiceResponseException("AI 请求失败 ($status)：${text.take(300)}", text, httpStatus = status)
        text
    } finally {
        connection.disconnect()
    }
}

private val AiImportRequestSequence = AtomicInteger()

private class AiImportHttpTrace(
    url: String,
    private val providerId: String?,
    private val endpointStyle: AiEndpointStyle,
    private val requestContext: AiImportNetworkContext,
    private val requestBodyBytes: Int
) {
    private val endpoint = URL(url)
    private val startedAt = SystemClock.elapsedRealtime()
    private val requestId = AiImportRequestSequence.incrementAndGet()
        .toString(36)
        .padStart(6, '0')
    private var currentPhase = AiImportHttpPhase.REQUEST_CREATED
    private var eventCount = 0
    private var firstEventElapsedMs: Long? = null
    private var lastEventElapsedMs: Long? = null

    init {
        logPhase(AiImportHttpPhase.REQUEST_CREATED)
        requestContext.interaction?.onTransportPhase?.invoke(AiImportHttpPhase.REQUEST_CREATED)
    }

    /** Counts a received SSE data payload without logging each event. */
    fun onEvent() {
        eventCount++
        if (firstEventElapsedMs == null) firstEventElapsedMs = elapsedMs()
        lastEventElapsedMs = elapsedMs()
    }

    fun mark(phase: AiImportHttpPhase) {
        requestContext.interaction?.checkActive()
        currentPhase = phase
        logPhase(phase)
        requestContext.onPhase(phase)
        requestContext.interaction?.onTransportPhase?.invoke(phase)
        // Header/first-event callbacks are still recorded, but must not replace a summary arriving
        // in the same burst. The stream decoder publishes the actual event's activity instead.
        if (phase == AiImportHttpPhase.HEADERS_RECEIVED || phase == AiImportHttpPhase.FIRST_EVENT) return
        requestContext.interaction?.publishActivity(when (phase) {
            AiImportHttpPhase.REQUEST_CREATED -> "正在连接 AI 服务"
            AiImportHttpPhase.BODY_WRITE_START -> "正在发送导入材料"
            AiImportHttpPhase.BODY_WRITE_END -> "材料已发送，等待模型响应"
            AiImportHttpPhase.HEADERS_RECEIVED -> "已连接，等待模型输出"
            AiImportHttpPhase.FIRST_EVENT -> "正在接收模型响应"
            AiImportHttpPhase.BODY_READ_START -> "正在读取模型结果"
            AiImportHttpPhase.STREAM_END -> "模型输出已接收，正在校验"
        })
    }

    fun fail(error: Throwable) {
        val cause = error.cause
        Log.e(
            AiImportLogTag,
            commonFields() +
                " phase=REQUEST_FAILED failedAt=${currentPhase.name}" +
                " elapsedMs=${elapsedMs()}" +
                eventStats() +
                processImportanceField() +
                // Provider exceptions may contain echoed prompts, credentials or response bodies.
                " failure=${error.javaClass.name}" +
                " cause=${cause?.javaClass?.name.orEmpty()}"
        )
    }

    private fun logPhase(phase: AiImportHttpPhase) {
        val withStats = phase == AiImportHttpPhase.FIRST_EVENT || phase == AiImportHttpPhase.STREAM_END
        Log.d(
            AiImportLogTag,
            commonFields() + " phase=${phase.name} elapsedMs=${elapsedMs()}" +
                if (withStats) eventStats() else ""
        )
    }

    private fun eventStats(): String {
        val first = firstEventElapsedMs?.let { " firstEventElapsedMs=$it" }.orEmpty()
        val last = lastEventElapsedMs?.let { " lastEventElapsedMs=$it" }.orEmpty()
        val sinceLast = if (lastEventElapsedMs != null) {
            " msSinceLastEvent=${elapsedMs() - lastEventElapsedMs!!}"
        } else {
            " msSinceLastEvent=no-event"
        }
        return " eventCount=$eventCount$first$last$sinceLast"
    }

    private fun processImportanceField(): String =
        " processImportance=${requestContext.processImportanceProvider()?.let { "IMPORTANCE_$it" } ?: "unavailable"}"

    private fun commonFields(): String =
        "request=$requestId" +
            " provider=${providerId.orEmpty()}" +
            " endpoint=${endpointStyle.name}" +
            " host=${endpoint.host}" +
            " input=${requestContext.inputType}" +
            " bodyBytes=$requestBodyBytes" +
            " images=${requestContext.imageCount}" +
            " screenshots=${requestContext.screenshotCount}"

    private fun elapsedMs(): Long = SystemClock.elapsedRealtime() - startedAt
}

private fun safeRequest(
    url: String,
    apiKey: String,
    method: String,
    body: ByteArray,
    contentType: String,
    authType: AiAuthType = AiAuthType.ApiKeyBearer,
    providerId: String? = null,
    endpointStyle: AiEndpointStyle,
    requestContext: AiImportNetworkContext
): String {
    val trace = AiImportHttpTrace(url, providerId, endpointStyle, requestContext, body.size)
    val connection = openAiPostConnection(
        url = url,
        apiKey = apiKey,
        authType = authType,
        contentType = contentType,
        accept = "application/json",
        method = method
    )
    requestContext.interaction?.attach(connection)
    return try {
        trace.mark(AiImportHttpPhase.BODY_WRITE_START)
        connection.setFixedLengthStreamingMode(body.size)
        connection.outputStream.use { it.write(body) }
        trace.mark(AiImportHttpPhase.BODY_WRITE_END)
        val status = connection.responseCode
        trace.mark(AiImportHttpPhase.HEADERS_RECEIVED)
        if (status !in 200..299) {
            val text = connection.errorStream?.bufferedReader()?.use { it.readAiBoundedText() }.orEmpty()
            throw AiServiceResponseException(formatAiRequestError(status, text, providerId, connection.getHeaderField("x-request-id")),
                if (authType == AiAuthType.ChatGptOAuth) "" else text, httpStatus = status,
                contextWindowExceeded = isAiContextWindowError(text))
        }
        trace.mark(AiImportHttpPhase.BODY_READ_START)
        val text = connection.inputStream.bufferedReader().use { it.readAiBoundedText() }
        trace.mark(AiImportHttpPhase.STREAM_END)
        text
    } catch (throwable: Throwable) {
        requestContext.interaction?.checkActive()
        trace.fail(throwable)
        if (throwable is AiServiceResponseException) throw throwable
        throw IllegalStateException(formatAiNetworkError(url, throwable), throwable)
    } finally {
        ChatGptInferenceSessions.release(connection)
        connection.disconnect()
    }
}

internal fun postJson(
    url: String,
    apiKey: String,
    body: String,
    authType: AiAuthType = AiAuthType.ApiKeyBearer,
    providerId: String? = null,
    requestContext: AiImportNetworkContext = AiImportNetworkContext("TEXT")
): String {
    requestContext.interaction?.checkActive()
    val started = System.nanoTime()
    val response = when (aiRequestEndpointStyle(url, body)) {
        AiEndpointStyle.CHAT_COMPLETIONS ->
            postChatCompletionStreaming(url, apiKey, body, authType, providerId, requestContext)
        AiEndpointStyle.RESPONSES ->
            postResponsesStreaming(url, apiKey, body, authType, providerId, requestContext)
        else -> safeRequest(
            url,
            apiKey,
            "POST",
            body.toByteArray(Charsets.UTF_8),
            "application/json; charset=utf-8",
            authType,
            providerId,
            AiEndpointStyle.KIMI_FILE_EXTRACT,
            requestContext
        )
    }
    com.xiaomanjun.sleepdownschedule.core.ai.parseAiRequestUsage(response, System.nanoTime() - started)
        ?.let { requestContext.interaction?.onUsage?.invoke(it) }
    return response
}

/** Custom gateways may intentionally use a root URL; request shape still identifies the wire API. */
internal fun aiRequestEndpointStyle(url: String, body: String): AiEndpointStyle {
    val path = runCatching { URL(url).path }.getOrDefault("")
    if (path.contains("/chat/completions")) return AiEndpointStyle.CHAT_COMPLETIONS
    if (path.contains("/responses")) return AiEndpointStyle.RESPONSES
    val request = runCatching { Json.parseToJsonElement(body) as? JsonObject }.getOrNull()
    return when {
        request?.containsKey("messages") == true -> AiEndpointStyle.CHAT_COMPLETIONS
        request?.containsKey("input") == true -> AiEndpointStyle.RESPONSES
        else -> AiEndpointStyle.KIMI_FILE_EXTRACT
    }
}

private fun ensureStreamEnabled(body: String): String {
    val header = body.take(512)
    if (header.contains("\"stream\":true") && !header.contains("\"stream\":false")) return body
    return runCatching {
        val jsonObject = Json.parseToJsonElement(body).jsonObject
        val mutable = jsonObject.toMutableMap()
        mutable["stream"] = JsonPrimitive(true)
        JsonObject(mutable).toString()
    }.getOrDefault(body)
}

private fun postChatCompletionStreaming(
    url: String,
    apiKey: String,
    body: String,
    authType: AiAuthType = AiAuthType.ApiKeyBearer,
    providerId: String? = null,
    requestContext: AiImportNetworkContext
): String {
    val streamedBody = ensureStreamEnabled(body)
    val bodyBytes = streamedBody.toByteArray(Charsets.UTF_8)
    val trace = AiImportHttpTrace(
        url,
        providerId,
        AiEndpointStyle.CHAT_COMPLETIONS,
        requestContext,
        bodyBytes.size
    )
    val connection = openAiPostConnection(
        url = url,
        apiKey = apiKey,
        authType = authType,
        contentType = "application/json; charset=utf-8",
        accept = "text/event-stream"
    )
    requestContext.interaction?.attach(connection)
    return try {
        trace.mark(AiImportHttpPhase.BODY_WRITE_START)
        connection.setFixedLengthStreamingMode(bodyBytes.size)
        connection.outputStream.use { it.write(bodyBytes) }
        trace.mark(AiImportHttpPhase.BODY_WRITE_END)
        val status = connection.responseCode
        trace.mark(AiImportHttpPhase.HEADERS_RECEIVED)
        if (status !in 200..299) {
            val text = connection.errorStream?.bufferedReader()?.use { it.readAiBoundedText() }.orEmpty()
            throw AiServiceResponseException(formatAiRequestError(status, text, providerId, connection.getHeaderField("x-request-id")),
                if (authType == AiAuthType.ChatGptOAuth) "" else text, httpStatus = status,
                contextWindowExceeded = isAiContextWindowError(text))
        }
        if (!connection.contentType.orEmpty().contains("text/event-stream", ignoreCase = true)) {
            trace.mark(AiImportHttpPhase.BODY_READ_START)
            connection.inputStream.bufferedReader().use { it.readAiBoundedText() }
                .also {
                    publishNonStreamingImportActivity(it, AiEndpointStyle.CHAT_COMPLETIONS, requestContext)
                    trace.mark(AiImportHttpPhase.STREAM_END)
                }
        } else {
            val accumulator = ChatCompletionSseAccumulator()
            val reasoningPublisher = AiReasoningStreamPublisher(requestContext.onReasoningUpdate)
            var firstEvent = true
            connection.forEachSseDataLine(checkActive = { requestContext.interaction?.checkActive() }) { payload ->
                trace.onEvent()
                if (firstEvent) {
                    firstEvent = false
                    trace.mark(AiImportHttpPhase.FIRST_EVENT)
                }
                accumulator.consume(payload)
                accumulator.activities.forEach { requestContext.interaction?.publishActivity(it) }
                reasoningPublisher.publish(accumulator.displayReasoning)
                requestContext.interaction?.publishStream(accumulator.reasoning.isNotEmpty(), accumulator.courseOutput)
            }
            finishAiImportStream(accumulator.toCompletionJson(), publishFinal = {
                reasoningPublisher.publish(accumulator.displayReasoning, force = true)
                requestContext.interaction?.publishStream(accumulator.reasoning.isNotEmpty(), accumulator.courseOutput, force = true)
            }, onEnd = { trace.mark(AiImportHttpPhase.STREAM_END) })
        }
    } catch (throwable: Throwable) {
        requestContext.interaction?.checkActive()
        trace.fail(throwable)
        if (throwable is AiServiceResponseException) throw throwable
        throw IllegalStateException(formatAiNetworkError(url, throwable), throwable)
    } finally {
        connection.disconnect()
    }
}

private fun postResponsesStreaming(
    url: String,
    apiKey: String,
    body: String,
    authType: AiAuthType,
    providerId: String?,
    requestContext: AiImportNetworkContext
): String {
    val streamedBody = if (authType == AiAuthType.ChatGptOAuth) {
        chatGptResponsesBody(Json.parseToJsonElement(body).jsonObject).toString()
    } else ensureStreamEnabled(body)
    val bodyBytes = streamedBody.toByteArray(Charsets.UTF_8)
    val trace = AiImportHttpTrace(
        url,
        providerId,
        AiEndpointStyle.RESPONSES,
        requestContext,
        bodyBytes.size
    )
    val connection = openAiPostConnection(
        url = url,
        apiKey = apiKey,
        authType = authType,
        contentType = "application/json; charset=utf-8",
        accept = "text/event-stream",
        model = if (authType == AiAuthType.ChatGptOAuth) {
            Json.parseToJsonElement(streamedBody).jsonObject["model"]?.jsonPrimitive?.contentOrNull
        } else null
    )
    requestContext.interaction?.attach(connection)
    return try {
        trace.mark(AiImportHttpPhase.BODY_WRITE_START)
        connection.setFixedLengthStreamingMode(bodyBytes.size)
        connection.outputStream.use { it.write(bodyBytes) }
        trace.mark(AiImportHttpPhase.BODY_WRITE_END)
        val status = connection.responseCode
        trace.mark(AiImportHttpPhase.HEADERS_RECEIVED)
        if (status !in 200..299) {
            val text = connection.errorStream?.bufferedReader()?.use { it.readAiBoundedText() }.orEmpty()
            throw AiServiceResponseException(formatAiRequestError(status, text, providerId, connection.getHeaderField("x-request-id")),
                if (authType == AiAuthType.ChatGptOAuth) "" else text, httpStatus = status,
                contextWindowExceeded = isAiContextWindowError(text))
        }
        if (authType == AiAuthType.ChatGptOAuth) {
            val activityAccumulator = ResponsesSseAccumulator(requireCompleted = true)
            val reasoningPublisher = AiReasoningStreamPublisher(requestContext.onReasoningUpdate)
            var firstEvent = true
            val response = connection.readChatGptResponse(
                checkActive = { requestContext.interaction?.checkActive() }
            ) { payload ->
                trace.onEvent()
                if (firstEvent) { firstEvent = false; trace.mark(AiImportHttpPhase.FIRST_EVENT) }
                activityAccumulator.consume(payload)
                activityAccumulator.activities.forEach { requestContext.interaction?.publishActivity(it) }
                reasoningPublisher.publish(activityAccumulator.displayReasoning)
                requestContext.interaction?.publishStream(activityAccumulator.reasoning.isNotEmpty(), activityAccumulator.courseOutput)
            }
            finishAiImportStream(response, publishFinal = {
                publishNonStreamingImportActivity(response, AiEndpointStyle.RESPONSES, requestContext)
            }, onEnd = { trace.mark(AiImportHttpPhase.STREAM_END) })
        } else if (!connection.contentType.orEmpty().contains("text/event-stream", ignoreCase = true)) {
            trace.mark(AiImportHttpPhase.BODY_READ_START)
            connection.inputStream.bufferedReader().use { it.readAiBoundedText() }
                .also {
                    publishNonStreamingImportActivity(it, AiEndpointStyle.RESPONSES, requestContext)
                    trace.mark(AiImportHttpPhase.STREAM_END)
                }
        } else {
            val accumulator = ResponsesSseAccumulator(requireCompleted = authType == AiAuthType.ChatGptOAuth)
            val reasoningPublisher = AiReasoningStreamPublisher(requestContext.onReasoningUpdate)
            var firstEvent = true
            connection.forEachSseDataLine(checkActive = { requestContext.interaction?.checkActive() }) { payload ->
                trace.onEvent()
                if (firstEvent) {
                    firstEvent = false
                    trace.mark(AiImportHttpPhase.FIRST_EVENT)
                }
                accumulator.consume(payload)
                accumulator.activities.forEach { requestContext.interaction?.publishActivity(it) }
                reasoningPublisher.publish(accumulator.displayReasoning)
                requestContext.interaction?.publishStream(accumulator.reasoning.isNotEmpty(), accumulator.courseOutput)
            }
            if (authType == AiAuthType.ChatGptOAuth) ChatGptInferenceSessions.checkActive(connection)
            finishAiImportStream(accumulator.toResponseJson(), publishFinal = {
                reasoningPublisher.publish(accumulator.displayReasoning, force = true)
                requestContext.interaction?.publishStream(accumulator.reasoning.isNotEmpty(), accumulator.courseOutput, force = true)
            }, onEnd = { trace.mark(AiImportHttpPhase.STREAM_END) })
        }
    } catch (throwable: Throwable) {
        requestContext.interaction?.checkActive()
        trace.fail(throwable)
        if (throwable is AiServiceResponseException) throw throwable
        throw IllegalStateException(formatAiNetworkError(url, throwable), throwable)
    } finally {
        ChatGptInferenceSessions.release(connection)
        connection.disconnect()
    }
}

/** Terminal local processing must be the last semantic event, after every forced receipt callback. */
internal inline fun <T> finishAiImportStream(result: T, publishFinal: () -> Unit, onEnd: () -> Unit): T {
    publishFinal()
    onEnd()
    return result
}

private fun publishNonStreamingImportActivity(
    response: String,
    style: AiEndpointStyle,
    context: AiImportNetworkContext
) {
    context.interaction?.checkActive()
    val root = parseSseJsonObject(response) ?: return
    if (style == AiEndpointStyle.CHAT_COMPLETIONS) {
        requireUsableChatCompletionStatus(root, response)
        val message = root.optionalArray("choices").firstOrNull()?.jsonObject?.get("message") as? JsonObject ?: return
        val reports = completedImportAssistantReports(chatProviderReasoning(message)) +
            completedImportAssistantReports((message["content"] as? JsonPrimitive)?.contentOrNull.orEmpty())
        orderedImportActivities(reports, chatMessageActivity(message)).forEach { context.interaction?.publishActivity(it) }
        val summary = chatProviderReasoning(message).ifBlank {
            importProgressSummary((message["content"] as? JsonPrimitive)?.contentOrNull.orEmpty())
        }
        AiReasoningStreamPublisher(context.onReasoningUpdate).publish(summary, force = true)
    } else {
        requireCompletedResponsesStatus(root, response)
        val summary = collectResponsesSummaries(root).lastOrNull().orEmpty()
        val reports = (collectResponsesSummaries(root) + responsesAssistantTexts(root)).flatMap { completedImportAssistantReports(it) }
        val progress = reports.lastOrNull().orEmpty()
        orderedImportActivities(reports, summary.takeIf(String::isNotBlank)?.let {
            AiImportActivity(it, AiImportActivitySource.PROVIDER_SUMMARY)
        }).forEach { context.interaction?.publishActivity(it) }
        AiReasoningStreamPublisher(context.onReasoningUpdate).publish(summary.ifBlank { progress }, force = true)
    }
}

/** Publish a bounded reading window at most ten times per second; parsing retains the full result. */
internal class AiReasoningStreamPublisher(
    private val onUpdate: ((String) -> Unit)?,
    private val nanoTime: () -> Long = System::nanoTime
) {
    private var lastPublishedAt: Long? = null
    private var lastText = ""

    fun publish(reasoning: CharSequence, force: Boolean = false) {
        if (onUpdate == null || reasoning.isEmpty()) return
        val text = reasoning.takeLast(4_000).toString()
        if (text == lastText) return
        val now = nanoTime()
        if (!force && lastPublishedAt?.let { now - it < 100_000_000L } == true) return
        lastPublishedAt = now
        lastText = text
        onUpdate(text)
    }
}

internal class ChatCompletionSseAccumulator {
    private val responseBudget = AiStreamResponseBudget()
    val courseOutput: String get() = toolCalls.values.firstNotNullOfOrNull { it.importArguments() } ?: content.toString()
    val content = StringBuilder()
    val reasoning = StringBuilder()
    val displayReasoning: CharSequence get() = reasoning.takeIf { it.isNotEmpty() }
        ?: fullMessage?.let(::chatProviderReasoning)?.takeIf(String::isNotBlank)
        ?: importProgressSummary(fullMessage?.get("content")?.jsonPrimitive?.contentOrNull ?: content)
    var activity: AiImportActivity? = null
        private set
    val activities: List<AiImportActivity> get() = orderedImportActivities(progressReports, activity)
    private var progressReports = emptyList<String>()
    var finishReason = ""
    var sawChunk = false
    private var fullMessage: JsonObject? = null
    private val toolCalls = linkedMapOf<Int, ChatToolCallAccumulator>()
    private var usage: JsonElement? = null
    private val progressTracker = AiImportProgressTracker()
    private val summaryTracker = AiImportProgressTracker()

    fun consume(payload: String) {
        activity = null
        progressReports = emptyList()
        responseBudget.record(payload)
        val chunk = try {
            Json.parseToJsonElement(payload).jsonObject
        } catch (error: IllegalArgumentException) {
            throw AiServiceResponseException("AI 已连接，但流式响应不是有效的 JSON 对象。", "", error)
        }
        if (chunk["error"] != null && chunk["error"] != JsonNull) {
            throw AiServiceResponseException("AI 服务在流式响应中返回错误。", payload)
        }
        chunk["usage"]?.takeUnless { it == JsonNull }?.let { usage = it }
        val choice = chunk.optionalArray("choices").firstOrNull()?.jsonObject ?: return
        sawChunk = true
        val delta = choice["delta"].takeUnless { it == JsonNull }?.jsonObject
        if (delta != null) {
            runCatching { com.xiaomanjun.sleepdownschedule.feature.agent.agentTextFromJson(delta["content"]) }
                .getOrNull()?.takeIf { it.isNotEmpty() }?.let {
                    content.append(it)
                    activity = AiImportActivity("正在接收模型输出（${content.length} 字符）", AiImportActivitySource.STATUS)
                    progressReports = progressTracker.newlyCompleted(content)
                    progressReports.lastOrNull()?.let { report ->
                        activity = AiImportActivity(report, AiImportActivitySource.MODEL_PROGRESS)
                    }
                }
            chatProviderReasoning(delta).takeIf(String::isNotEmpty)?.let {
                reasoning.append(it)
                progressReports = progressReports + summaryTracker.newlyCompleted(reasoning)
                activity = AiImportActivity(importActivityText(reasoning), AiImportActivitySource.PROVIDER_SUMMARY)
            }
            delta.optionalArray("tool_calls").forEachIndexed { fallbackIndex, rawCall ->
                val call = rawCall.jsonObject
                val index = call["index"]?.jsonPrimitive?.intOrNull ?: fallbackIndex
                toolCalls.getOrPut(index, ::ChatToolCallAccumulator).consume(call)
                activity = AiImportActivity("正在接收工具调用（${toolCalls.values.sumOf { it.argumentLength }} 字符）", AiImportActivitySource.STATUS)
            }
            delta["function_call"].takeUnless { it == JsonNull }?.jsonObject?.let { function ->
                toolCalls.getOrPut(0, ::ChatToolCallAccumulator).consumeFunction(function)
                activity = AiImportActivity("正在接收工具调用", AiImportActivitySource.STATUS)
            }
        } else {
            choice["message"].takeUnless { it == JsonNull }?.jsonObject?.let {
                fullMessage = it
                progressReports = summaryTracker.newlyCompleted(chatProviderReasoning(it), completed = true) +
                    progressTracker.newlyCompleted((it["content"] as? JsonPrimitive)?.contentOrNull.orEmpty(), completed = true)
                activity = chatMessageActivity(it)
            }
        }
        choice["finish_reason"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }?.let {
            finishReason = it
            val completed = it in setOf("stop", "tool_calls", "function_call")
            progressReports = progressReports + summaryTracker.newlyCompleted(reasoning, completed) + progressTracker.newlyCompleted(content, completed)
        }
    }

    fun toCompletionJson(): String {
        if (!sawChunk) throw AiServiceResponseException("AI 流式响应里没有收到任何内容。", "")
        if (finishReason !in setOf("stop", "tool_calls", "function_call", "length")) {
            throw AiServiceResponseException("AI 流式响应未正常结束，未采用未完成的课程或工具数据，请重试。", "")
        }
        if (finishReason == "length" && (toolCalls.isNotEmpty() || fullMessage?.optionalArray("tool_calls")?.isNotEmpty() == true)) {
            throw AiServiceResponseException("AI 工具调用被截断，未采用未完成的课程或工具数据，请重试。", "")
        }
        return buildJsonObject {
        usage?.let { put("usage", it) }
        put("choices", buildJsonArray {
            add(buildJsonObject {
                put("message", fullMessage ?: buildJsonObject {
                    put("role", JsonPrimitive("assistant"))
                    put("content", JsonPrimitive(content.toString()))
                    if (reasoning.isNotEmpty()) {
                        put("reasoning_content", JsonPrimitive(reasoning.toString()))
                    }
                    if (toolCalls.isNotEmpty()) {
                        put("tool_calls", buildJsonArray {
                            toolCalls.toSortedMap().values.forEach { add(it.toJson()) }
                        })
                    }
                })
                put("finish_reason", JsonPrimitive(finishReason))
            })
        })
        }.toString()
    }
}

/** Only explicit provider channels are visible; opaque objects and arbitrary thought fields are not. */
private fun chatProviderReasoning(message: JsonObject): String =
    listOf("reasoning_content", "reasoning").firstNotNullOfOrNull { key ->
        (message[key] as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotEmpty)
    }.orEmpty()

private fun chatMessageActivity(message: JsonObject): AiImportActivity {
    chatProviderReasoning(message).takeIf(String::isNotBlank)?.let {
        return AiImportActivity(importActivityText(it), AiImportActivitySource.PROVIDER_SUMMARY)
    }
    latestImportProgressSummary((message["content"] as? JsonPrimitive)?.contentOrNull.orEmpty())
        .takeIf(String::isNotBlank)?.let { return AiImportActivity(it, AiImportActivitySource.MODEL_PROGRESS) }
    return AiImportActivity("模型结果已接收，正在校验", AiImportActivitySource.STATUS)
}

/** Optional streaming arrays may be JSON null in provider deltas and usage-only chunks. */
internal fun JsonObject.optionalArray(field: String): List<JsonElement> = when (val value = get(field)) {
    null, JsonNull -> emptyList()
    is JsonArray -> value
    else -> throw AiServiceResponseException("AI 已连接，但响应字段 $field 应为数组或 null。", "")
}

private class ChatToolCallAccumulator {
    val argumentLength: Int get() = arguments.length
    fun importArguments(): String? = arguments.toString().takeIf { name.toString() == ScheduleImportToolName }
    private var id = ""
    private var type = "function"
    private val name = StringBuilder()
    private val arguments = StringBuilder()

    fun consume(call: JsonObject) {
        call["id"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank)?.let { id = it }
        call["type"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank)?.let { type = it }
        call["function"]?.jsonObject?.let(::consumeFunction)
    }

    fun consumeFunction(function: JsonObject) {
        function["name"]?.jsonPrimitive?.contentOrNull?.let { fragment ->
            // Compatible APIs may repeat the complete name, while OpenAI sends name fragments.
            when {
                fragment == name.toString() -> Unit
                name.isNotEmpty() && fragment.startsWith(name.toString()) -> {
                    name.clear()
                    name.append(fragment)
                }
                else -> name.append(fragment)
            }
        }
        function["arguments"]?.jsonPrimitive?.contentOrNull?.let(arguments::append)
    }

    fun toJson(): JsonObject = buildJsonObject {
        put("id", JsonPrimitive(id.ifBlank { "call_sleepdown" }))
        put("type", JsonPrimitive(type))
        put("function", buildJsonObject {
            put("name", JsonPrimitive(name.toString()))
            put("arguments", JsonPrimitive(arguments.toString()))
        })
    }
}

internal class ResponsesSseAccumulator(private val requireCompleted: Boolean = false) {
    private val responseBudget = AiStreamResponseBudget()
    val courseOutput: String get() = functionCalls.values.firstNotNullOfOrNull { it.importArguments() } ?: outputText.toString()
    private var completedResponse: JsonObject? = null
    private val outputItems = linkedMapOf<String, JsonObject>()
    private val finishedOutputKeys = mutableSetOf<String>()
    private val functionCalls = linkedMapOf<String, ResponsesFunctionCallAccumulator>()
    private val itemKeysByIndex = mutableMapOf<Int, String>()
    private val outputText = StringBuilder()
    private val progressTextByItem = mutableMapOf<String, StringBuilder>()
    private val summaryTextByPart = mutableMapOf<String, StringBuilder>()
    private val summaryTracker = AiImportProgressTracker()
    val reasoning = StringBuilder()
    private val reasoningText = StringBuilder()
    val displayReasoning: CharSequence get() = reasoning.takeIf { it.isNotEmpty() }
        ?: completedResponse?.let { collectResponsesReasoning(it).joinToString("\n\n") }
            ?.takeIf(String::isNotBlank)
        ?: importProgressSummary(completedResponse?.let(::responsesOutputText) ?: outputText)
    var activity: AiImportActivity? = null
        private set
    val activities: List<AiImportActivity> get() = orderedImportActivities(progressReports, activity)
    private var progressReports = emptyList<String>()
    private var sawEvent = false
    private var completed = false
    private val progressTracker = AiImportProgressTracker()

    private fun itemKey(event: JsonObject, item: JsonObject? = null): String {
        val index = event["output_index"]?.jsonPrimitive?.intOrNull
        val id = item?.get("id")?.jsonPrimitive?.contentOrNull
            ?: event["item_id"]?.jsonPrimitive?.contentOrNull
        if (id != null && index != null) {
            val old = itemKeysByIndex.put(index, id) ?: index.toString()
            if (old != id) functionCalls.remove(old)?.let { functionCalls[id] = it }
        }
        return id ?: index?.let { itemKeysByIndex[it] ?: it.toString() } ?: "0"
    }
    private var sawCompleted = false

    fun consume(payload: String) {
        activity = null
        progressReports = emptyList()
        responseBudget.record(payload)
        val event = runCatching { Json.parseToJsonElement(payload).jsonObject }.getOrNull() ?: return
        sawEvent = true
        when (event["type"]?.jsonPrimitive?.contentOrNull.orEmpty()) {
            "response.created", "response.in_progress", "response.queued" -> {
                activity = AiImportActivity("模型正在处理请求", AiImportActivitySource.STATUS)
            }
            "response.incomplete" -> {
                if (requireCompleted) {
                    ChatGptUsageStatus.failed()
                    throw AiServiceResponseException("ChatGPT 回复未完成，请重试。", "")
                }
                throw AiServiceResponseException("AI 回复未完成，未采用未完成的课程或工具数据，请重试。", payload)
            }
            "response.completed" -> {
                completed = true
                completedResponse = event["response"]?.jsonObject
                sawCompleted = completedResponse?.get("status")?.jsonPrimitive?.contentOrNull == "completed"
                completedResponse?.let { requireCompletedResponsesStatus(it, if (requireCompleted) "" else payload) }
                val summary = completedResponse?.let { collectResponsesSummaries(it).lastOrNull() }.orEmpty()
                progressReports = completedResponse?.let { response ->
                    collectResponsesSummaries(response).flatMap { summaryTracker.newlyCompleted(it, completed = true) } +
                        responsesAssistantTexts(response).flatMap { progressTracker.newlyCompleted(it, completed = true) }
                }.orEmpty()
                val progress = progressReports.lastOrNull().orEmpty()
                activity = when {
                    summary.isNotBlank() -> AiImportActivity(importActivityText(summary), AiImportActivitySource.PROVIDER_SUMMARY)
                    progress.isNotBlank() -> AiImportActivity(progress, AiImportActivitySource.MODEL_PROGRESS)
                    else -> AiImportActivity("模型结果已接收，正在校验", AiImportActivitySource.STATUS)
                }
            }
            "response.output_item.added", "response.output_item.done" -> {
                val item = event["item"]?.jsonObject ?: return
                val key = itemKey(event, item)
                outputItems[key] = item
                if (event["type"]?.jsonPrimitive?.contentOrNull == "response.output_item.done") {
                    finishedOutputKeys += key
                }
                if (item["type"]?.jsonPrimitive?.contentOrNull == "function_call") {
                    functionCalls.getOrPut(key, ::ResponsesFunctionCallAccumulator).seed(item)
                    activity = AiImportActivity("正在接收工具调用", AiImportActivitySource.STATUS)
                }
                if (item["type"]?.jsonPrimitive?.contentOrNull == "reasoning") {
                    val summaries = collectResponsesSummaries(buildJsonObject { put("output", JsonArray(listOf(item))) })
                    if (event["type"]?.jsonPrimitive?.contentOrNull == "response.output_item.done") {
                        progressReports = summaries.flatMap { summaryTracker.newlyCompleted(it, completed = true) }
                    }
                    val summary = summaries.lastOrNull()
                    activity = summary?.let { AiImportActivity(importActivityText(it), AiImportActivitySource.PROVIDER_SUMMARY) }
                        ?: AiImportActivity("模型正在处理请求", AiImportActivitySource.STATUS)
                }
                if (item["type"]?.jsonPrimitive?.contentOrNull == "message") {
                    progressReports = progressTracker.newlyCompleted(responsesOutputText(buildJsonObject {
                        put("output", JsonArray(listOf(item)))
                    }), completed = event["type"]?.jsonPrimitive?.contentOrNull == "response.output_item.done")
                    progressReports.lastOrNull()?.let { report ->
                        activity = AiImportActivity(report, AiImportActivitySource.MODEL_PROGRESS)
                    }
                }
            }
            "response.function_call_arguments.delta" -> {
                val key = itemKey(event)
                functionCalls.getOrPut(key, ::ResponsesFunctionCallAccumulator)
                    .append(event["delta"]?.jsonPrimitive?.contentOrNull.orEmpty())
                activity = AiImportActivity("正在接收工具调用（${functionCalls.values.sumOf { it.argumentLength }} 字符）", AiImportActivitySource.STATUS)
            }
            "response.function_call_arguments.done" -> {
                val key = itemKey(event)
                functionCalls.getOrPut(key, ::ResponsesFunctionCallAccumulator)
                    .finish(event["arguments"]?.jsonPrimitive?.contentOrNull.orEmpty())
            }
            "response.output_text.delta" -> {
                val delta = event["delta"]?.jsonPrimitive?.contentOrNull.orEmpty()
                outputText.append(delta)
                val progressText = progressTextByItem.getOrPut(itemKey(event)) { StringBuilder() }.append(delta)
                activity = AiImportActivity("正在接收模型输出（${outputText.length} 字符）", AiImportActivitySource.STATUS)
                progressReports = progressTracker.newlyCompleted(progressText)
                progressReports.lastOrNull()?.let { report ->
                    activity = AiImportActivity(report, AiImportActivitySource.MODEL_PROGRESS)
                }
            }
            "response.output_text.done" -> {
                progressReports = progressTracker.newlyCompleted(event["text"]?.jsonPrimitive?.contentOrNull
                    ?: progressTextByItem[itemKey(event)]?.toString().orEmpty(), completed = true)
                progressReports.lastOrNull()?.let { activity = AiImportActivity(it, AiImportActivitySource.MODEL_PROGRESS) }
            }
            "response.reasoning_summary_part.added" ->
                if (reasoning.isNotEmpty()) reasoning.append("\n\n")
            "response.reasoning_summary_text.delta" -> {
                val delta = event["delta"]?.jsonPrimitive?.contentOrNull.orEmpty()
                reasoning.append(delta)
                val partKey = itemKey(event) + ":" + (event["summary_index"]?.jsonPrimitive?.contentOrNull ?: "0")
                val part = summaryTextByPart.getOrPut(partKey) { StringBuilder() }.append(delta)
                progressReports = summaryTracker.newlyCompleted(part)
                activity = AiImportActivity(importActivityText(reasoning), AiImportActivitySource.PROVIDER_SUMMARY)
            }
            "response.reasoning_summary_text.done" -> {
                val summary = event["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
                progressReports = summaryTracker.newlyCompleted(summary, completed = true)
                if (summary.isNotBlank()) activity = AiImportActivity(importActivityText(summary), AiImportActivitySource.PROVIDER_SUMMARY)
            }
            "response.reasoning_text.delta" -> {
                // Preserve provider output for protocol continuity, without treating raw reasoning as a public summary.
                event["delta"]?.jsonPrimitive?.contentOrNull?.let(reasoningText::append)
                activity = AiImportActivity("模型正在处理请求", AiImportActivitySource.STATUS)
            }
            "response.failed", "error" -> {
                if (requireCompleted) throw AiServiceResponseException(chatGptInferenceError(0, payload), "",
                    contextWindowExceeded = isAiContextWindowError(payload))
                val detail = (event["error"] as? JsonObject
                    ?: (event["response"] as? JsonObject)?.get("error") as? JsonObject)?.get("message")
                    ?.jsonPrimitive?.contentOrNull.orEmpty()
                throw AiServiceResponseException(detail.ifBlank { "AI Responses 流式请求失败。" }, payload)
            }
        }
    }

    fun toResponseJson(): String {
        if (requireCompleted && !sawCompleted) {
            ChatGptUsageStatus.failed()
            throw AiServiceResponseException("ChatGPT 连接已中断，未收到完成事件；本次结果不会执行或保存。", "")
        }
        if (requireCompleted) ChatGptUsageStatus.completed()
        if (!completed) throw AiServiceResponseException("AI Responses 流式响应未收到完成事件，未采用未完成的课程或工具数据，请重试。", "")
        completedResponse?.let { response ->
            // Some streaming endpoints omit finished items from the final envelope. Only a
            // completed response AND output_item.done may restore such an item; an added item
            // or argument delta alone must never become an executable call.
            val items = response.optionalArray("output").mapNotNull { it as? JsonObject }.toMutableList()
            outputItems.entries.filter { it.key in finishedOutputKeys }
                .sortedBy { entry -> itemKeysByIndex.entries.firstOrNull { it.value == entry.key }?.key ?: Int.MAX_VALUE }
                .forEach { (key, item) ->
                    val finished = functionCalls[key]?.let { JsonObject(item + it.toJson()) } ?: item
                    val id = finished["id"]?.jsonPrimitive?.contentOrNull
                    val callId = finished["call_id"]?.jsonPrimitive?.contentOrNull
                    val existing = items.indexOfFirst { candidate ->
                        candidate["type"] == finished["type"] &&
                            (id != null && candidate["id"]?.jsonPrimitive?.contentOrNull == id ||
                                callId != null && candidate["call_id"]?.jsonPrimitive?.contentOrNull == callId)
                    }
                    if (existing >= 0) {
                        // The final nonempty values remain authoritative. Retain a namespace or
                        // completed arguments if the terminal envelope omitted those fields.
                        val finalFields = items[existing].filter { (field, value) ->
                            value != JsonNull && !(field == "arguments" && (value as? JsonPrimitive)?.contentOrNull == "")
                        }
                        items[existing] = JsonObject(finished + finalFields)
                    } else {
                        val index = itemKeysByIndex.entries.firstOrNull { it.value == key }?.key ?: items.size
                        items.add(index.coerceIn(0, items.size), finished)
                    }
                }
            return JsonObject(response + ("output" to JsonArray(items))).toString()
        }
        if (!sawEvent) throw AiServiceResponseException("AI Responses 流式响应里没有收到任何事件。", "")
        val functionKeys = functionCalls.keys
        val items = outputItems.filterKeys { it !in functionKeys }.values.toMutableList()
        items += functionCalls.values.map(ResponsesFunctionCallAccumulator::toJson)
        if ((reasoning.isNotEmpty() || reasoningText.isNotEmpty()) && items.none { it["type"]?.jsonPrimitive?.contentOrNull == "reasoning" }) {
            items += buildJsonObject {
                put("type", JsonPrimitive("reasoning"))
                put("summary", buildJsonArray {
                    if (reasoning.isNotEmpty()) add(buildJsonObject {
                        put("type", JsonPrimitive("summary_text"))
                        put("text", JsonPrimitive(reasoning.toString()))
                    })
                })
                if (reasoningText.isNotEmpty()) put("content", buildJsonArray {
                    add(buildJsonObject {
                        put("type", JsonPrimitive("reasoning_text"))
                        put("text", JsonPrimitive(reasoningText.toString()))
                    })
                })
            }
        }
        if (outputText.isNotEmpty() && items.none { it["type"]?.jsonPrimitive?.contentOrNull == "message" }) {
            items += buildJsonObject {
                put("type", JsonPrimitive("message"))
                put("role", JsonPrimitive("assistant"))
                put("content", buildJsonArray {
                    add(buildJsonObject {
                        put("type", JsonPrimitive("output_text"))
                        put("text", JsonPrimitive(outputText.toString()))
                    })
                })
            }
        }
        return buildJsonObject {
            put("status", JsonPrimitive("completed"))
            put("output", JsonArray(items))
            if (outputText.isNotEmpty()) put("output_text", JsonPrimitive(outputText.toString()))
        }.toString()
    }
}

private class ResponsesFunctionCallAccumulator {
    val argumentLength: Int get() = arguments.length
    fun importArguments(): String? = arguments.toString().takeIf { name == ScheduleImportToolName }
    private var id = ""
    private var callId = ""
    private var name = ""
    private var namespace: String? = null
    private val arguments = StringBuilder()

    fun seed(item: JsonObject) {
        item["id"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank)?.let { id = it }
        item["call_id"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank)?.let { callId = it }
        item["name"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank)?.let { name = it }
        item["namespace"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotBlank)?.let { namespace = it }
        item["arguments"]?.jsonPrimitive?.contentOrNull?.takeIf(String::isNotEmpty)?.let {
            arguments.clear()
            arguments.append(it)
        }
    }

    fun append(delta: String) {
        arguments.append(delta)
    }

    fun finish(value: String) {
        if (value.isNotEmpty()) {
            arguments.clear()
            arguments.append(value)
        }
    }

    fun toJson(): JsonObject = buildJsonObject {
        put("type", JsonPrimitive("function_call"))
        if (id.isNotBlank()) put("id", JsonPrimitive(id))
        put("call_id", JsonPrimitive(callId.ifBlank { id.ifBlank { "call_sleepdown" } }))
        put("name", JsonPrimitive(name))
        namespace?.let { put("namespace", JsonPrimitive(it)) }
        put("arguments", JsonPrimitive(arguments.toString()))
    }
}

internal fun parseChatCompletionTextResult(response: String, requireContent: Boolean = true): AiProviderTextResult {
    val root = Json.parseToJsonElement(response).jsonObject
    requireUsableChatCompletionStatus(root, response)
    val choice = root["choices"]?.jsonArray?.firstOrNull()
        ?.jsonObject
        ?: throw AiServiceResponseException("AI 响应里没有找到 choices[0]。", response)
    val message = choice["message"]?.jsonObject
        ?: throw AiServiceResponseException("AI 响应里没有找到 choices[0].message。", response)
    val content = message["content"]?.jsonPrimitive?.contentOrNull.orEmpty()
    val finishReason = choice["finish_reason"]?.jsonPrimitive?.contentOrNull.orEmpty()
    val reasoning = buildList {
        listOf("reasoning_content", "reasoning", "thoughts", "chain_of_thought").forEach { key ->
            message[key]?.let { addAll(collectTextLeaves(it)) }
        }
        addAll(collectInlineReasoningBlocks(content))
    }.map { it.trim() }.filter { it.isNotBlank() }.distinct().joinToString("\n\n")
        .ifBlank { importProgressSummary(content) }
    val finalContent = content.stripInlineReasoningBlocks().stripImportProgress()
    if (requireContent && finalContent.isBlank()) {
        val detail = if (finishReason == "length") {
            "思考过程耗尽了输出额度，最终正文被截断。"
        } else {
            "模型没有返回最终正文。"
        }
        throw AiServiceResponseException("AI 只返回了思考过程，$detail 当前已保留 DeepSeek thinking；请重试，或提高输出额度后再试。", response)
    }
    return AiProviderTextResult(content = finalContent, reasoning = reasoning, finishReason = finishReason)
}

internal fun requireUsableChatCompletionStatus(root: JsonObject, response: String) {
    val choice = root.optionalArray("choices").firstOrNull() as? JsonObject ?: return
    val finish = (choice["finish_reason"] as? JsonPrimitive)?.contentOrNull.orEmpty()
    val message = choice["message"] as? JsonObject
    val hasTools = message?.optionalArray("tool_calls")?.isNotEmpty() == true || message?.get("function_call") is JsonObject
    if ((finish.isNotBlank() && finish !in setOf("stop", "tool_calls", "function_call", "length")) ||
        (finish == "length" && hasTools)) {
        throw AiServiceResponseException("AI 回复未完整生成，未采用未完成的课程或工具数据，请重试。", response)
    }
}

internal fun parseResponsesTextResult(response: String, requireContent: Boolean = true): AiProviderTextResult {
    val root = Json.parseToJsonElement(response).jsonObject
    requireCompletedResponsesStatus(root, response)
    val rootText = root["output_text"]?.jsonPrimitive?.contentOrNull.orEmpty()
    val contentParts = mutableListOf<String>()
    val reasoningParts = collectResponsesReasoning(root).toMutableList()
    val output = root.optionalArray("output")
    output.forEach { item ->
        val itemObject = item.jsonObject
        if (itemObject["type"]?.jsonPrimitive?.contentOrNull == "reasoning") return@forEach
        itemObject.optionalArray("content").forEach { responseContent ->
            val contentObject = responseContent.jsonObject
            contentObject["text"]?.jsonPrimitive?.contentOrNull
                ?.takeIf(String::isNotBlank)
                ?.let(contentParts::add)
        }
    }
    val responseText = rootText.ifBlank { contentParts.joinToString("\n") }.trim()
    val finalContent = responseText.stripImportProgress()
    if (requireContent && finalContent.isBlank()) {
        throw AiServiceResponseException("AI 没有返回课程表内容。", response)
    }
    return AiProviderTextResult(
        content = finalContent,
        reasoning = reasoningParts.distinct().joinToString("\n\n")
            .ifBlank { importProgressSummary(responseText) },
        finishReason = root["status"]?.jsonPrimitive?.contentOrNull.orEmpty()
    )
}

internal fun requireCompletedResponsesStatus(root: JsonObject, response: String) {
    val status = (root["status"] as? JsonPrimitive)?.contentOrNull
    if (!status.isNullOrBlank() && status != "completed") {
        throw AiServiceResponseException("AI 回复未完成，未采用未完成的课程或工具数据，请重试。", response)
    }
}

internal fun collectResponsesReasoning(root: JsonObject): List<String> = buildList {
    root.optionalArray("output").forEach { item ->
        val itemObject = item.jsonObject
        if (itemObject["type"]?.jsonPrimitive?.contentOrNull != "reasoning") return@forEach
        itemObject.optionalArray("summary").forEach { summary ->
            summary.jsonObject["text"]?.jsonPrimitive?.contentOrNull
                ?.takeIf(String::isNotBlank)
                ?.let(::add)
        }
        itemObject.optionalArray("content").forEach { content ->
            content.jsonObject["text"]?.jsonPrimitive?.contentOrNull
                ?.takeIf(String::isNotBlank)
                ?.let(::add)
        }
    }
}.map(String::trim).filter(String::isNotBlank).distinct()

private fun collectResponsesSummaries(root: JsonObject): List<String> = root.optionalArray("output")
    .mapNotNull { it as? JsonObject }
    .filter { it["type"]?.jsonPrimitive?.contentOrNull == "reasoning" }
    .flatMap { it.optionalArray("summary") }
    .mapNotNull { (it as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull }
    .filter(String::isNotBlank)

internal fun redactReasoningFields(output: String): String {
    return runCatching {
        redactReasoningFields(Json.parseToJsonElement(output)).toString()
    }.getOrElse { output }
}

private fun redactReasoningFields(element: JsonElement): JsonElement {
    return when (element) {
        is JsonObject -> JsonObject(element.mapValues { (key, value) ->
            if (isReasoningKey(key)) JsonPrimitive("【思考过程已拆分到单独区域】") else redactReasoningFields(value)
        })
        is JsonArray -> JsonArray(element.map { redactReasoningFields(it) })
        else -> element
    }
}

internal fun collectReasoningText(output: String): List<String> {
    val texts = mutableListOf<String>()
    texts += collectInlineReasoningBlocks(output)
    runCatching { Json.parseToJsonElement(output) }
        .onSuccess { texts += collectReasoningFields(it) }
    return texts.map { it.trim() }.filter { it.isNotBlank() }.distinct()
}

private fun collectReasoningFields(element: JsonElement): List<String> {
    return when (element) {
        is JsonObject -> element.flatMap { (key, value) ->
            if (isReasoningKey(key)) collectTextLeaves(value) else collectReasoningFields(value)
        }
        is JsonArray -> element.flatMap { collectReasoningFields(it) }
        else -> emptyList()
    }
}

private fun collectTextLeaves(element: JsonElement): List<String> {
    return when (element) {
        is JsonPrimitive -> listOfNotNull(element.contentOrNull)
        is JsonObject -> element.values.flatMap { collectTextLeaves(it) }
        is JsonArray -> element.flatMap { collectTextLeaves(it) }
    }
}

private fun isReasoningKey(key: String): Boolean {
    val normalized = key.lowercase()
    return normalized == "reasoning_content" ||
        normalized == "reasoning" ||
        normalized == "thoughts" ||
        normalized == "chain_of_thought" ||
        normalized.contains("reasoning_content")
}

private val ThinkBlockRegexes = listOf(
    Regex("<think[^>]*>.*?</think>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)),
    Regex("<thinking[^>]*>.*?</thinking>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
)

internal fun String.stripInlineReasoningBlocks(): String {
    return ThinkBlockRegexes.fold(this) { current, regex -> regex.replace(current, "") }
}

private fun collectInlineReasoningBlocks(text: String): List<String> {
    return ThinkBlockRegexes.flatMap { regex ->
        regex.findAll(text).map { match ->
            match.value
                .replace(Regex("</?thinking?[^>]*>", RegexOption.IGNORE_CASE), "")
                .trim()
        }.toList()
    }.filter { it.isNotBlank() }
}

