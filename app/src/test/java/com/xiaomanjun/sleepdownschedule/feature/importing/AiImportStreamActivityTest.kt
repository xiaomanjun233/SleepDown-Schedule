package com.xiaomanjun.sleepdownschedule.feature.importing

import java.io.BufferedReader
import java.io.StringReader
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiEndpointStyle
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportActivity
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportActivityMaxChars
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportActivityPublisher
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportActivitySource
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportHttpPhase
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportInteraction
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportProgressTracker
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportReport
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportReportKind
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiProviderTextResult
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiServiceResponseException
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiStreamResponseBudget
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiStreamResponseLimitChars
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.ChatCompletionSseAccumulator
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.ResponsesSseAccumulator
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.aiRequestEndpointStyle
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.completedImportAssistantReports
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.completedImportProgressSummaries
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.continueTruncatedImportText
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.finishAiImportStream
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.forEachAiSsePayload
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.importProgressSummary
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.latestImportProgressSummary
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.parseChatCompletionTextResult
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.parseResponsesTextResult
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.requireUsableChatCompletionStatus

/** Synthetic provider fixtures only: no credentials, uploaded files or paid model calls. */
class AiImportStreamActivityTest {
    @Test fun publicProviderSummaryParagraphsRemainInTranscriptForBothProtocols() {
        val chat = ChatCompletionSseAccumulator()
        val first = "**已识别课程**"
        val second = "**正在校验周次**"
        chat.consume(buildJsonObject { put("choices", buildJsonArray { add(buildJsonObject {
            put("delta", buildJsonObject { put("reasoning_content", "$first\n\n$second") })
        }) }) }.toString())
        fun modelTexts(activities: List<AiImportActivity>) = activities.filter { it.source == AiImportActivitySource.MODEL_PROGRESS }.map { it.text }
        assertEquals(listOf(first), modelTexts(chat.activities))
        chat.consume("""{"choices":[{"delta":{},"finish_reason":"tool_calls"}]}""")
        assertEquals(listOf(second), modelTexts(chat.activities))
        val responses = ResponsesSseAccumulator()
        responses.consume(buildJsonObject { put("type", "response.reasoning_summary_text.done"); put("text", first) }.toString())
        assertEquals(listOf(first), modelTexts(responses.activities))
        responses.consume(buildJsonObject { put("type", "response.completed"); put("response", buildJsonObject {
            put("status", "completed"); put("output", buildJsonArray { add(buildJsonObject {
                put("type", "reasoning"); put("summary", buildJsonArray { add(buildJsonObject { put("type", "summary_text"); put("text", first) }) })
            }) })
        }) }.toString())
        assertTrue(modelTexts(responses.activities).isEmpty())
    }

    @Test fun ordinaryMarkdownNarrationStreamsByParagraphAndCompletesBeforeToolsWithoutReplay() {
        val stream = ChatCompletionSseAccumulator()
        val first = "**已读取页面**\n- 核对课程\n- 核对周次"
        val second = "**已定位课程**，开始编辑。"
        val reports = mutableListOf<String>()
        fun consume(content: String = "", finish: String? = null) {
            stream.consume(buildJsonObject { put("choices", buildJsonArray { add(buildJsonObject {
                put("delta", buildJsonObject { put("content", content) })
                finish?.let { put("finish_reason", it) }
            }) }) }.toString())
            reports += stream.activities.filter { it.source == AiImportActivitySource.MODEL_PROGRESS }.map { it.text }
        }
        consume(first)
        assertTrue(reports.isEmpty())
        consume("\n\n$second")
        assertEquals(listOf(first), reports)
        consume(finish = "tool_calls")
        assertEquals(listOf(first, second), reports)
        consume(finish = "tool_calls")
        assertEquals(listOf(first, second), reports)
        assertEquals(reports, progressFromJson(progressToJson(AiEduImportProgress(activityReports =
            reports.map { AiImportReport(it, AiImportReportKind.MODEL) })) ).activityReports.map { it.text })
    }

    @Test fun responsesFinalParagraphIsVisibleBeforeCompletionAndProtocolStaysExcluded() {
        val stream = ResponsesSseAccumulator()
        fun reports() = stream.activities.filter { it.source == AiImportActivitySource.MODEL_PROGRESS }.map { it.text }
        val text = "**已核对作息**，接下来校验。"
        stream.consume(buildJsonObject { put("type", "response.output_text.delta"); put("delta", text) }.toString())
        assertTrue(reports().isEmpty())
        stream.consume(buildJsonObject { put("type", "response.output_text.done"); put("text", text) }.toString())
        assertEquals(listOf(text), reports())
        stream.consume(buildJsonObject { put("type", "response.completed"); put("response", buildJsonObject {
            put("status", "completed"); put("output_text", text)
        }) }.toString())
        assertTrue(reports().isEmpty())
        assertTrue(completedImportAssistantReports("<think>私有内容\n\n尚未结束").isEmpty())
        assertTrue(completedImportAssistantReports("{\"courses\":[]}").isEmpty())
        assertTrue(completedImportAssistantReports("[1,2,3]").isEmpty())
    }

    @Test fun separateResponsesMessagesKeepTheirBoundariesAndCompletedSnapshotDoesNotJoinThemAgain() {
        val stream = ResponsesSseAccumulator()
        val collected = mutableListOf<String>()
        val texts = listOf("**已读完图片**", "**正在调整课程**")
        val items = texts.mapIndexed { index, text -> buildJsonObject {
            put("id", "message-$index"); put("type", "message")
            put("content", buildJsonArray { add(buildJsonObject { put("type", "output_text"); put("text", text) }) })
        } }
        items.forEachIndexed { index, item ->
            stream.consume(buildJsonObject { put("type", "response.output_item.done"); put("output_index", index); put("item", item) }.toString())
            collected += stream.activities.filter { it.source == AiImportActivitySource.MODEL_PROGRESS }.map { it.text }
        }
        stream.consume(buildJsonObject { put("type", "response.completed"); put("response", buildJsonObject {
            put("status", "completed"); put("output", JsonArray(items))
        }) }.toString())
        collected += stream.activities.filter { it.source == AiImportActivitySource.MODEL_PROGRESS }.map { it.text }
        assertEquals(texts, collected)
    }

    @Test fun absentPreviewSkipsMaterializationButCancellationStillWins() {
        val interaction = AiImportInteraction("")
        interaction.publishStream(false) { error("no preview consumer") }
        interaction.markCancelled()
        assertThrows(CancellationException::class.java) {
            interaction.publishStream(false, force = true) { error("cancelled") }
        }
    }

    @Test fun finalForcedReceiptsPrecedeTerminalLocalPhaseForBothProtocols() {
        val chat = ChatCompletionSseAccumulator().apply {
            consume("""{"choices":[{"delta":{"content":"final"},"finish_reason":"stop"}]}""")
        }
        val responses = ResponsesSseAccumulator().apply {
            consume("""{"type":"response.completed","response":{"status":"completed","output_text":"final"}}""")
        }
        for (response in listOf(chat.toCompletionJson(), responses.toResponseJson())) {
            val interaction = AiImportInteraction("")
            val events = mutableListOf<String>()
            interaction.onStream = { _, _ -> events += "receipt" }
            interaction.onTransportPhase = { events += it.name }
            val returned = finishAiImportStream(response, publishFinal = {
                events += "reasoning"
                interaction.publishStream(false, force = true) { "final" }
            }, onEnd = { interaction.onTransportPhase?.invoke(AiImportHttpPhase.STREAM_END) })
            assertEquals(response, returned)
            assertEquals(listOf("reasoning", "receipt", "STREAM_END"), events)
            interaction.markCancelled()
        }
    }

    @Test fun cancelledFinalReceiptCannotPublishTerminalSuccess() {
        val interaction = AiImportInteraction("")
        val events = mutableListOf<String>()
        interaction.onStream = { _, _ -> events += "receipt" }
        interaction.markCancelled()
        assertTrue(runCatching {
            finishAiImportStream("final", publishFinal = {
                interaction.publishStream(false, force = true) { "final" }
            }, onEnd = { events += "STREAM_END" })
        }.exceptionOrNull() is CancellationException)
        assertTrue(events.isEmpty())
    }

    @Test fun everyPrivateWrapperCaseAndAttributeFormExcludesProgressBlocks() {
        for ((open, close) in listOf(
            "analysis" to "analysis", "reasoning" to "reasoning", "thinking" to "thinking",
            "AnAlYsIs mode=\"private\"" to "aNaLySiS",
            "REASONING class=\"internal\"" to "reasoning",
            "ThInKiNg data-mode=\"internal\"" to "THINKING"
        )) {
            val hidden = "<$open>\n<import_progress>不公开</import_progress>\n"
            assertEquals(open, emptyList<String>(), completedImportProgressSummaries(hidden))
            assertEquals(open, "", importProgressSummary(hidden))
            assertEquals(open, listOf("公开摘要"), completedImportProgressSummaries(
                hidden + "</$close>\n<import_progress>公开摘要</import_progress>"))
            assertEquals(open, "公开摘要", importProgressSummary(
                hidden + "</$close>\n<import_progress>公开摘要</import_progress>"))
        }
    }

    @Test fun chatBurstPreservesEveryReportAndRepeatedFullMessageDoesNotReplayThem() {
        val stream = ChatCompletionSseAccumulator()
        val interaction = AiImportInteraction("")
        val reports = mutableListOf<String>()
        interaction.onProgressReport = reports::add
        val content = "<import_progress>已识别课程</import_progress>\n<import_progress>正在核对周次</import_progress>"
        fun consume(chunk: String) {
            stream.consume(chunk)
            stream.activities.forEach(interaction::publishActivity)
        }
        consume(buildJsonObject { put("choices", buildJsonArray { add(buildJsonObject {
            put("delta", buildJsonObject { put("content", content) })
        }) }) }.toString())
        assertEquals(listOf("已识别课程", "正在核对周次"), reports)
        assertEquals("正在核对周次", stream.activity!!.text)
        val full = buildJsonObject { put("choices", buildJsonArray { add(buildJsonObject {
            put("message", buildJsonObject { put("content", content) })
            put("finish_reason", "stop")
        }) }) }.toString()
        consume(full)
        consume(full)
        assertEquals(listOf("已识别课程", "正在核对周次"), reports)
        interaction.markCancelled()
    }

    @Test fun responsesBurstAndCompletedOnlyNewBlocksAreReportedInOrderExactlyOnce() {
        val stream = ResponsesSseAccumulator()
        val interaction = AiImportInteraction("")
        val reports = mutableListOf<String>()
        interaction.onProgressReport = reports::add
        val first = "<import_progress>已读取第一页</import_progress>\n<import_progress>已读取第二页</import_progress>"
        fun consume(event: String) {
            stream.consume(event)
            stream.activities.forEach(interaction::publishActivity)
        }
        consume(buildJsonObject { put("type", "response.output_text.delta"); put("delta", first) }.toString())
        assertEquals(listOf("已读取第一页", "已读取第二页"), reports)
        val completed = buildJsonObject {
            put("type", "response.completed")
            put("response", buildJsonObject {
                put("status", "completed")
                put("output_text", first + "\n<import_progress>已核对周次</import_progress>")
            })
        }.toString()
        consume(completed)
        consume(completed)
        assertEquals(listOf("已读取第一页", "已读取第二页", "已核对周次"), reports)
        interaction.markCancelled()
    }

    @Test fun progressTrackerRetainsSeparateOccurrencesAndIgnoresPartialOrPrivateBlocks() {
        val tracker = AiImportProgressTracker()
        val first = "<import_progress>正在核对</import_progress>\n<import_progress>已确认</import_progress>\n<import_progress>正在核对</import_progress>"
        assertEquals(listOf("正在核对", "已确认", "正在核对"), tracker.newlyCompleted(first))
        assertEquals(emptyList<String>(), tracker.newlyCompleted(first))
        assertEquals(emptyList<String>(), tracker.newlyCompleted(first + "\n<import_progress>尚未完成"))
        assertEquals(emptyList<String>(), completedImportProgressSummaries("<think>\n<import_progress>不公开</import_progress>\n</think>"))
        assertEquals(listOf("公开摘要"), completedImportProgressSummaries(
            "<analysis>\n<import_progress>不公开</import_progress>\n</analysis>\n<import_progress>公开摘要</import_progress>"))
    }

    @Test fun continuationBudgetRejectsStillTruncatedEvenWhenJsonCloses() {
        var requests = 0
        val error = runCatching {
            continueTruncatedImportText(AiProviderTextResult("{\"courses\":", finishReason = "length")) {
                requests++
                AiProviderTextResult(if (requests == 1) "[]" else "}", finishReason = "length")
            }
        }.exceptionOrNull()
        assertEquals(2, requests)
        assertTrue(error is AiServiceResponseException)
        assertEquals("", (error as AiServiceResponseException).rawBody)
    }

    @Test fun continuationStopsImmediatelyAfterExplicitSuccessAndPreservesTheWholeResult() {
        var requests = 0
        val result = continueTruncatedImportText(AiProviderTextResult("{\"courses\":", "first", "length")) { previous ->
            requests++
            assertEquals("{\"courses\":", previous)
            AiProviderTextResult("[]}", "continued", "stop")
        }
        assertEquals(1, requests)
        assertEquals("{\"courses\":[]}", result.content)
        assertEquals("stop", result.finishReason)
        assertTrue(result.reasoning.contains("continued"))
    }

    @Test fun nonstreamLengthToolCallIsRejectedBeforeAnyToolArgumentsAreParsed() {
        val response = """{"choices":[{"finish_reason":"length","message":{"tool_calls":[{"function":{"name":"IMPORT_SCHEDULE","arguments":"{\"courses\":[]}"}}]}}]}"""
        assertTrue(runCatching {
            requireUsableChatCompletionStatus(Json.parseToJsonElement(response).jsonObject, response)
        }.exceptionOrNull() is AiServiceResponseException)
        assertTrue(runCatching { parseChatCompletionTextResult(response, false) }.exceptionOrNull() is AiServiceResponseException)
    }

    @Test fun responseSizeLimitFailsInsteadOfTruncatingToolOrReasoningBuffers() {
        val oversized = "x".repeat(AiStreamResponseLimitChars + 1)
        for (consume in listOf<(String) -> Unit>(ChatCompletionSseAccumulator()::consume, ResponsesSseAccumulator()::consume)) {
            val failure = runCatching { consume(oversized) }.exceptionOrNull()
            assertTrue(failure is AiServiceResponseException)
            assertEquals("", (failure as AiServiceResponseException).rawBody)
            assertFalse(failure.message.orEmpty().contains(oversized.take(20)))
        }
        val budget = AiStreamResponseBudget()
        budget.record("x".repeat(AiStreamResponseLimitChars))
        assertTrue(runCatching { budget.record("x") }.exceptionOrNull() is AiServiceResponseException)
        assertTrue(runCatching {
            BufferedReader(StringReader("data: $oversized\n\n")).forEachAiSsePayload { fail("Oversized event must never reach parser") }
        }.exceptionOrNull() is AiServiceResponseException)
    }

    @Test fun burstCoalescesLatestActivityAndFlushesEvenWhenProviderPauses() {
        var now = 0L
        val scheduled = mutableListOf<Pair<Long, () -> Unit>>()
        val updates = mutableListOf<AiImportActivity>()
        val publisher = AiImportActivityPublisher(
            nanoTime = { now }, schedule = { delay, action -> scheduled += delay to action }, onUpdate = updates::add
        )
        publisher.publish(AiImportActivity("已连接", AiImportActivitySource.STATUS))
        now = 1_000_000L
        publisher.publish(AiImportActivity("第一段", AiImportActivitySource.PROVIDER_SUMMARY))
        publisher.publish(AiImportActivity("最新摘要", AiImportActivitySource.PROVIDER_SUMMARY))
        assertEquals(1, scheduled.size)
        assertEquals(99L, scheduled.single().first)
        assertEquals(1, updates.size)
        now = 100_000_000L
        scheduled.single().second.invoke()
        assertEquals(listOf("已连接", "最新摘要"), updates.map { it.text })
    }

    @Test fun activityIsSingleLineBoundedAndStrictlyThrottledAcrossSources() {
        var now = 0L
        val updates = mutableListOf<AiImportActivity>()
        val publisher = AiImportActivityPublisher(nanoTime = { now }, onUpdate = updates::add)
        publisher.publish(AiImportActivity("已连接\n等待输出", AiImportActivitySource.STATUS))
        assertEquals("已连接 等待输出", updates.single().text)
        now = 99_999_999L
        publisher.publish(AiImportActivity("模型摘要", AiImportActivitySource.PROVIDER_SUMMARY))
        assertEquals(1, updates.size)
        now = 100_000_000L
        publisher.publish(AiImportActivity("甲\n".repeat(10_000), AiImportActivitySource.PROVIDER_SUMMARY))
        assertEquals(2, updates.size)
        assertTrue(updates.last().text.length <= AiImportActivityMaxChars)
        assertFalse(updates.last().text.contains('\n'))
        now += 100_000_000L
        publisher.publish(AiImportActivity("甲\n".repeat(10_000), AiImportActivitySource.PROVIDER_SUMMARY))
        assertEquals(2, updates.size)
    }

    @Test fun cancelledInteractionRejectsEveryLateActivity() {
        val interaction = AiImportInteraction("")
        val updates = mutableListOf<AiImportActivity>()
        interaction.onActivity = updates::add
        interaction.publishActivity("已连接")
        interaction.markCancelled()
        assertTrue(runCatching { interaction.publishActivity("迟到结果") }.exceptionOrNull() is CancellationException)
        assertEquals(1, updates.size)
    }

    @Test fun customGatewayRequestShapeSelectsRealStreamingWithoutChangingUrl() {
        assertEquals(AiEndpointStyle.CHAT_COMPLETIONS, aiRequestEndpointStyle("https://gateway.example/v1", """{"messages":[]}"""))
        assertEquals(AiEndpointStyle.RESPONSES, aiRequestEndpointStyle("https://gateway.example/ai", """{"input":[]}"""))
        assertEquals(AiEndpointStyle.KIMI_FILE_EXTRACT, aiRequestEndpointStyle("https://gateway.example/files", "{}"))
        assertEquals(AiEndpointStyle.CHAT_COMPLETIONS, aiRequestEndpointStyle("https://gateway.example/chat/completions", "{}"))
    }

    @Test fun framedSsePreservesMultilineJsonSkipsMetadataAndStopsAtDone() {
        val payloads = mutableListOf<String>()
        val body = "\uFEFF: keep alive\r\nevent: message\r\nid: 7\r\ndata: {\r\ndata: \"choices\": []\r\ndata: }\r\n\r\ndata: [DONE]\r\n\r\ndata: must not be read\n\n"
        BufferedReader(StringReader(body)).forEachAiSsePayload(onPayload = payloads::add)
        assertEquals(1, payloads.size)
        assertEquals(JsonArray(emptyList()), Json.parseToJsonElement(payloads.single()).jsonObject["choices"])
    }

    @Test fun compatibleSseWithoutBlankSeparatorsAndFinalNewlineIsRead() {
        val payloads = mutableListOf<String>()
        BufferedReader(StringReader("data: {\"a\":1}\ndata: {\"a\":2}")).forEachAiSsePayload(onPayload = payloads::add)
        assertEquals(listOf("{\"a\":1}", "{\"a\":2}"), payloads)
    }

    @Test fun cancellationIsCheckedEvenDuringKeepAliveFrames() {
        var checks = 0
        val error = runCatching {
            BufferedReader(StringReader(": ping\n: ping\ndata: {}\n\n"))
                .forEachAiSsePayload(checkActive = { if (++checks == 2) throw CancellationException("stopped") }) {
                    fail("Cancelled streams must not deliver model events")
                }
        }.exceptionOrNull()
        assertTrue(error is CancellationException)
    }

    @Test fun partialCallsDistinguishToolPreparationFromActualScheduleOutput() {
        val chat = ChatCompletionSseAccumulator()
        fun fragment(name: String) = """{"choices":[{"delta":{"tool_calls":[{"index":0,"function":{"name":"$name"}}]}}]}"""
        chat.consume(fragment("IMPORT_"))
        assertEquals("正在准备工具调用", chat.activity?.text)
        chat.consume(fragment("SCHEDULE"))
        assertEquals("正在生成结果", chat.activity?.text)
        val responses = ResponsesSseAccumulator()
        responses.consume("""{"type":"response.created"}""")
        assertEquals("正在思考", responses.activity?.text)
        responses.consume("""{"type":"response.output_item.added","output_index":0,"item":{"type":"function_call","name":"READ_DOCUMENT"}}""")
        assertEquals("正在准备工具调用", responses.activity?.text)
        responses.consume("""{"type":"response.output_item.added","output_index":1,"item":{"type":"function_call","name":"IMPORT_SCHEDULE"}}""")
        responses.consume("""{"type":"response.function_call_arguments.delta","output_index":1,"delta":"private payload"}""")
        assertEquals("正在生成结果", responses.activity?.text)
        assertEquals("private payload", responses.courseOutput)
    }

    @Test fun chatNativeChannelIsBoundedAndToolJsonNeverBecomesActivity() {
        val stream = ChatCompletionSseAccumulator()
        stream.consume("""{"choices":[{"delta":{"reasoning_content":"核对周次\n核对节次"}}]}""")
        assertEquals(AiImportActivitySource.PROVIDER_SUMMARY, stream.activity!!.source)
        assertEquals("核对周次 核对节次", stream.activity!!.text)
        stream.consume("""{"choices":[{"delta":{"tool_calls":[{"index":0,"id":"c1","function":{"name":"IMPORT_SCHEDULE","arguments":"{\"private_note\":\"DO_NOT_DISPLAY\"}"}}]}}]}""")
        assertEquals(AiImportActivitySource.STATUS, stream.activity!!.source)
        assertFalse(stream.activity!!.text.contains("DO_NOT_DISPLAY"))
        assertEquals("{\"private_note\":\"DO_NOT_DISPLAY\"}", stream.courseOutput)
    }

    @Test fun publicProgressOnlyPublishesCompletedLatestBlocks() {
        val stream = ChatCompletionSseAccumulator()
        stream.consume("""{"choices":[{"delta":{"content":"<import_progress>核对周次"}}]}""")
        assertEquals(AiImportActivitySource.STATUS, stream.activity!!.source)
        assertEquals("正在思考", stream.activity!!.text)
        val responses = ResponsesSseAccumulator()
        responses.consume("""{"type":"response.output_text.delta","delta":" <im"}""")
        assertEquals("正在思考", responses.activity?.text)
        responses.consume("""{"type":"response.output_text.delta","delta":"port_progress>已核对节次</import_progress>"}""")
        assertEquals("已核对节次", responses.activity?.text)
        stream.consume("""{"choices":[{"delta":{"content":"</import_progress>\n<import_progress>已核对节次</import_progress>"}}]}""")
        assertEquals(AiImportActivitySource.MODEL_PROGRESS, stream.activity!!.source)
        assertEquals("已核对节次", stream.activity!!.text)
        assertEquals("", latestImportProgressSummary("<think>\n<import_progress>秘密</import_progress>\n</think>"))
    }

    @Test fun arbitraryThoughtFieldsAndInlineThinkingAreNotTickerText() {
        val stream = ChatCompletionSseAccumulator()
        stream.consume("""{"choices":[{"delta":{"thoughts":"SECRET","chain_of_thought":"SECRET","content":"<think>SECRET</think>"}}]}""")
        assertEquals(AiImportActivitySource.STATUS, stream.activity!!.source)
        assertFalse(stream.activity!!.text.contains("SECRET"))
    }

    @Test fun responsesSummaryDeltasAndCompletedOnlySummaryUsePublicChannel() {
        val stream = ResponsesSseAccumulator()
        stream.consume("""{"type":"response.reasoning_summary_text.delta","delta":"检查周次\n检查节次"}""")
        assertEquals("检查周次 检查节次", stream.activity!!.text)
        assertEquals(AiImportActivitySource.PROVIDER_SUMMARY, stream.activity!!.source)
        stream.consume("""{"type":"response.completed","response":{"output":[{"type":"reasoning","summary":[{"type":"summary_text","text":"已核对所有页"}]}]}}""")
        assertEquals("已核对所有页", stream.activity!!.text)
    }

    @Test fun responsesRawReasoningAndEncryptedItemsStayOutOfTicker() {
        val stream = ResponsesSseAccumulator()
        stream.consume("""{"type":"response.reasoning_text.delta","delta":"SECRET"}""")
        assertEquals(AiImportActivitySource.STATUS, stream.activity!!.source)
        assertFalse(stream.activity!!.text.contains("SECRET"))
        stream.consume("""{"type":"response.completed","response":{"output":[{"type":"reasoning","encrypted_content":"OPAQUE","content":[{"type":"reasoning_text","text":"SECRET"}]}]}}""")
        assertEquals(AiImportActivitySource.STATUS, stream.activity!!.source)
        assertFalse(stream.activity!!.text.contains("SECRET"))
        assertTrue(stream.toResponseJson().contains("OPAQUE"))
    }

    @Test fun responseItemIndexAliasKeepsToolArgumentsAndOpaqueReasoningIntact() {
        val stream = ResponsesSseAccumulator()
        stream.consume("""{"type":"response.output_item.added","output_index":0,"item":{"id":"fc1","type":"function_call","name":"IMPORT_SCHEDULE","call_id":"call1","arguments":""}}""")
        stream.consume("""{"type":"response.function_call_arguments.delta","output_index":0,"delta":"{\"courses\":"}""")
        stream.consume("""{"type":"response.function_call_arguments.delta","item_id":"fc1","delta":"[]}"}""")
        stream.consume("""{"type":"response.output_item.done","output_index":1,"item":{"id":"r1","type":"reasoning","encrypted_content":"opaque"}}""")
        stream.consume("""{"type":"response.completed"}""")
        val output = Json.parseToJsonElement(stream.toResponseJson()).jsonObject["output"]!!.jsonArray
        val call = output.map { it.jsonObject }.single { it["type"] == JsonPrimitive("function_call") }
        assertEquals(JsonPrimitive("{\"courses\":[]}"), call["arguments"])
        assertEquals(JsonPrimitive("call1"), call["call_id"])
        assertTrue(output.any { it.jsonObject["encrypted_content"] == JsonPrimitive("opaque") })
    }

    @Test fun repeatedCompatibleToolNamesDoNotCorruptCallAndUsageSurvives() {
        val stream = ChatCompletionSseAccumulator()
        stream.consume("""{"choices":[{"delta":{"tool_calls":[{"index":0,"function":{"name":"IMPORT_SCHEDULE","arguments":"{"}}]}}]}""")
        stream.consume("""{"choices":[{"delta":{"tool_calls":[{"index":0,"function":{"name":"IMPORT_SCHEDULE","arguments":"}"}}]}}]}""")
        stream.consume("""{"choices":null,"usage":{"total_tokens":42}}""")
        stream.consume("""{"choices":[{"delta":{},"finish_reason":"tool_calls"}]}""")
        assertEquals("{}", stream.courseOutput)
        assertEquals(JsonPrimitive(42), Json.parseToJsonElement(stream.toCompletionJson()).jsonObject["usage"]!!.jsonObject["total_tokens"])
    }

    @Test fun streamFailuresDoNotBecomeFabricatedSuccessActivity() {
        val stream = ResponsesSseAccumulator()
        val error = runCatching {
            stream.consume("""{"type":"response.failed","response":{"error":{"message":"synthetic failure"}}}""")
        }.exceptionOrNull()
        assertTrue(error is AiServiceResponseException)
        assertEquals("synthetic failure", error!!.message)
        assertNull(stream.activity)
    }

    @Test fun closedChatToolJsonWithoutSuccessfulTerminalIsNeverAccepted() {
        val stream = ChatCompletionSseAccumulator()
        stream.consume("""{"choices":[{"delta":{"tool_calls":[{"index":0,"function":{"name":"IMPORT_SCHEDULE","arguments":"{\"courses\":[]}"}}]}}]}""")
        assertEquals("{\"courses\":[]}", stream.courseOutput)
        assertTrue(runCatching { stream.toCompletionJson() }.exceptionOrNull() is AiServiceResponseException)
        stream.consume("""{"choices":[{"delta":{},"finish_reason":"tool_calls"}]}""")
        assertTrue(stream.toCompletionJson().contains("tool_calls"))
    }

    @Test fun responsesToolDataBeforeCompletionAndIncompleteAreNeverAccepted() {
        val stream = ResponsesSseAccumulator()
        stream.consume("""{"type":"response.output_item.done","item":{"id":"fc1","type":"function_call","name":"PATCH_IMPORT_JSON","arguments":"{}"}}""")
        assertTrue(runCatching { stream.toResponseJson() }.exceptionOrNull() is AiServiceResponseException)
        assertTrue(runCatching {
            stream.consume("""{"type":"response.incomplete","response":{"status":"incomplete","output":[]}}""")
        }.exceptionOrNull() is AiServiceResponseException)
        assertTrue(runCatching {
            parseResponsesTextResult("""{"status":"incomplete","output_text":"{\"courses\":[]}"}""")
        }.exceptionOrNull() is AiServiceResponseException)
    }

    @Test fun explicitLengthCannotPromoteClosedToolArgumentsButRetainsTextContinuation() {
        val stream = ChatCompletionSseAccumulator()
        stream.consume("""{"choices":[{"delta":{"tool_calls":[{"index":0,"function":{"name":"IMPORT_SCHEDULE","arguments":"{\"courses\":[]}"}}]},"finish_reason":"length"}]}""")
        assertTrue(runCatching { stream.toCompletionJson() }.exceptionOrNull() is AiServiceResponseException)
        val text = ChatCompletionSseAccumulator()
        text.consume("""{"choices":[{"delta":{"content":"{\"courses\":["},"finish_reason":"length"}]}""")
        assertEquals("length", parseChatCompletionTextResult(text.toCompletionJson()).finishReason)
    }
}
