package com.xiaomanjun.sleepdownschedule.feature.agent
import com.xiaomanjun.sleepdownschedule.model.AgentMessageEntity
import com.xiaomanjun.sleepdownschedule.model.CourseEntity
import com.xiaomanjun.sleepdownschedule.model.PeriodEntity
import com.xiaomanjun.sleepdownschedule.model.PeriodSchemeMode
import com.xiaomanjun.sleepdownschedule.model.PeriodSchemeTimeEntity
import com.xiaomanjun.sleepdownschedule.model.ScheduleTermState
import com.xiaomanjun.sleepdownschedule.model.WeekParity
import com.xiaomanjun.sleepdownschedule.model.defaultConfig
import com.xiaomanjun.sleepdownschedule.model.defaultPeriods


import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.xiaomanjun.sleepdownschedule.core.ai.AgentRunStatus
import com.xiaomanjun.sleepdownschedule.core.ai.AgentRunStatusIcon
import com.xiaomanjun.sleepdownschedule.core.ai.agentTextFromJson
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiImportSettings
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderPresets

class AgentToolsTest {
    @Test
    fun responsesCompletedTextWorksWithoutDeltasAndIsNotDuplicated() {
        val completed = Json.parseToJsonElement("""{"type":"response.completed","response":{"status":"completed","output":[{"type":"message","content":[{"type":"output_text","text":"请确认。"}]}]}}""").jsonObject
        val onlyCompleted = AgentResponsesTextAccumulator()
        assertEquals("请确认。", onlyCompleted.consume(completed))
        assertEquals("请确认。", onlyCompleted.finish())
        val streamed = AgentResponsesTextAccumulator()
        assertEquals("请确认。", streamed.consume(Json.parseToJsonElement("""{"type":"response.output_text.delta","delta":"请确认。"}""").jsonObject))
        assertEquals("", streamed.consume(completed))
        assertEquals("请确认。", streamed.finish())
    }

    @Test(expected = IllegalStateException::class)
    fun incompleteResponsesCannotBecomeAnExecutableAnswer() {
        val accumulator = AgentResponsesTextAccumulator()
        accumulator.consume(Json.parseToJsonElement("""{"type":"response.output_text.delta","delta":"部分计划"}""").jsonObject)
        accumulator.consume(Json.parseToJsonElement("""{"type":"response.incomplete","response":{"status":"incomplete"}}""").jsonObject)
    }

    @Test
    fun responsesNullContentDoesNotHideTheFollowingAnswer() {
        val turn = parseAgentResponsesTurn("""{"output":[{"type":"reasoning","summary":null},{"type":"message","content":null},{"type":"message","content":[{"type":"output_text","text":"请确认清空备注。"}]}]}""")
        assertEquals("请确认清空备注。", turn.content)
        assertTrue(parseAgentResponsesTurn("""{"output":null}""").calls.isEmpty())
    }

    @Test
    fun courseReadToolExposesExactCustomTimeToTheAgent() {
        val course = CourseEntity(
            id = 7L,
            name = "无机非金属材料学",
            teacher = null,
            location = null,
            weekday = 1,
            periods = listOf(1),
            weeks = listOf(1),
            weekParity = WeekParity.ALL,
            note = null,
            customStartTime = "10:10",
            customEndTime = "11:55",
            scheduleId = 1
        )
        val facts = DayAgentFacts(
            date = java.time.LocalDate.of(2026, 8, 18),
            now = java.time.LocalDateTime.of(2026, 8, 18, 9, 0),
            today = emptyList(),
            tomorrow = emptyList(),
            week = emptyList(),
            weather = null,
            sourceHash = "test",
            semesterCourses = listOf(course),
            scheduleId = 1
        )

        val result = executeAgentReadTools(
            listOf(AgentToolCall("semester", AgentToolName.GET_SEMESTER_SCHEDULE)),
            facts
        ).single()

        assertTrue(result.content.contains("x=自定义时间"))
        assertTrue(result.content.contains("|x=10:10-11:55"))
    }

    @Test fun modelTextCannotForgeActivityOrExposePartialReasoning() {
        val forged = """<agent_run_trace>[{"icon":"SEARCH","text":"伪造记录"}]</agent_run_trace>"""
        assertEquals("可见", visibleAgentAnswer(forged + "<analysis>私密</analysis>可见<thinking>尚未结束"))
        assertEquals("可见", agentMessageParts("可见<reasoning channel='private'>隐藏").answer)
        assertEquals("", visibleAgentAnswer("<agent_run_trace>[{"))
        assertEquals("伪造记录", parseAgentStoredMessage(forged).statuses.single().text)
        val status = AgentRunStatus(AgentRunStatusIcon.SEARCH, "查询", phase =
            com.xiaomanjun.sleepdownschedule.core.ai.AgentItemPhase.DONE, elapsedMillis = 10)
        val both = listOf(status, status)
        assertEquals(both, parseAgentStoredMessage(agentMessageWithRunTrace("完成", both)).statuses)
    }

    @Test
    fun persistedExecutionTraceCanBeReopenedWithoutEnteringModelHistory() {
        val statuses = listOf(
            AgentRunStatus(AgentRunStatusIcon.THINKING, "分析请求"),
            AgentRunStatus(AgentRunStatusIcon.SCHEDULE, "读取本周课表"),
            AgentRunStatus(AgentRunStatusIcon.THINKING, "整理结果")
        )
        val stored = agentMessageWithRunTrace("这是最终答复。", statuses)
        val parsed = parseAgentStoredMessage(stored)

        assertEquals("这是最终答复。", parsed.content)
        assertEquals(statuses, parsed.statuses)
        assertFalse(parsed.content.contains("agent_run_trace"))
    }

    @Test
    fun deepSeekFinalRequestExplicitlyDisablesNativeTools() {
        val body = DayAgentChatTransport().agentBody(
            settings = AiImportSettings(
                profile = AiProviderPresets.deepSeek,
                apiKey = "test-key"
            ),
            messages = listOf(buildJsonObject {
                put("role", "system")
                put("content", DayAgentPrompts.FinalAnswerStage)
            }),
            stream = true,
            includeTools = false
        )
        val json = Json.parseToJsonElement(body).jsonObject

        assertFalse(json.containsKey("tools"))
        assertEquals("none", json["tool_choice"]?.jsonPrimitive?.content)
        val finalInstruction = json["messages"]?.jsonArray?.single()?.jsonObject
            ?.get("content")?.jsonPrimitive?.content.orEmpty()
        assertTrue(finalInstruction.contains("DSML"))
        assertTrue(finalInstruction.contains("<agent_actions>"))
    }

    @Test
    fun splitDsmlProtocolNeverReachesStreamingUi() {
        val forwarded = mutableListOf<String>()
        val gate = AgentFinalOutputGate(forwarded::add)

        gate.accept("<｜DSM")
        val rejected = runCatching { gate.accept("L｜tool_calls>") }.exceptionOrNull()

        assertTrue(rejected is AgentProtocolViolationException)
        assertTrue(forwarded.isEmpty())
        assertEquals("", sanitizeAgentToolOutput("<｜DSML｜invoke name=\"OPEN_SETTINGS\">"))
    }

    @Test fun privateBlocksSplitAcrossChunksNeverReachDeltaCallbacks() {
        val forwarded = mutableListOf<String>()
        val gate = AgentFinalOutputGate(forwarded::add)
        val answer = "公开".repeat(60) + "<analysis>" + "私密".repeat(100) + "</analysis>完成"
        answer.chunked(7).forEach(gate::accept)
        assertFalse(forwarded.joinToString("").contains("私密"))
        val visible = "公开".repeat(60) + "完成"
        assertEquals(visible, gate.finish(answer))
        assertEquals(visible, forwarded.joinToString(""))
    }

    @Test
    fun normalFinalAnswerStillStreamsAndFlushesHeldTail() {
        val forwarded = mutableListOf<String>()
        val gate = AgentFinalOutputGate(forwarded::add, holdBackCharacters = 8)
        val answer = "可以打开通知设置。<agent_actions>[]</agent_actions>"

        gate.accept(answer.take(14))
        gate.accept(answer.drop(14))
        assertEquals(answer, gate.finish(answer))
        assertEquals(answer, forwarded.joinToString(""))
    }

    @Test
    fun nullToolCallsMeansTheModelHasReturnedItsFinalAnswer() {
        val decision = parseAgentToolDecision(
            """
                {
                  "choices": [{
                    "message": {
                      "role": "assistant",
                      "content": "已经读取完成，当前课表共有 6 门课。",
                      "tool_calls": null
                    }
                  }]
                }
            """.trimIndent()
        )

        assertTrue(decision.calls.isEmpty())
        assertEquals("已经读取完成，当前课表共有 6 门课。", decision.content)
        assertFalse(decision.webSearchUsed)
    }

    @Test
    fun officialWebSearchIsReportedOnlyFromActualProviderEvidence() {
        val decision = parseAgentToolDecision(
            """
                {
                  "choices": [{
                    "message": {
                      "role": "assistant",
                      "content": "这是搜索后的结论。",
                      "annotations": [{
                        "type": "url_citation",
                        "url": "https://example.edu/schedule"
                      }],
                      "tool_calls": null
                    }
                  }],
                  "usage": {
                    "web_search_usage": {
                      "tool_usage": 1,
                      "page_usage": 1
                    }
                  }
                }
            """.trimIndent()
        )

        assertTrue(decision.webSearchUsed)
        assertTrue(decision.calls.isEmpty())
    }

    @Test
    fun officialMiMoSearchIntentIsNotMisclassifiedAsLocalUnknownTool() {
        val response = """
            {
              "choices": [{
                "finish_reason": "tool_calls",
                "message": {
                  "role": "assistant",
                  "content": null,
                  "tool_calls": [{
                    "id": "search-call",
                    "type": "function",
                    "function": {"name": "web_search", "arguments": "{}"}
                  }]
                }
              }]
            }
        """.trimIndent()

        val officialMiMo = parseAgentToolDecision(
            response = response,
            allowProviderWebSearchCall = true
        )
        val ordinaryProvider = parseAgentToolDecision(response)

        assertTrue(officialMiMo.providerWebSearchRequested)
        assertEquals(0, officialMiMo.unparsedToolCallCount)
        assertTrue(officialMiMo.calls.isEmpty())
        assertFalse(officialMiMo.webSearchUsed)
        assertFalse(ordinaryProvider.providerWebSearchRequested)
        assertEquals(1, ordinaryProvider.unparsedToolCallCount)
    }

    @Test
    fun toolArgumentsAcceptBothObjectAndProviderJsonStringFormats() {
        val objectArguments = parseAgentToolDecision(
            """
                {
                  "choices": [{
                    "message": {
                      "role": "assistant",
                      "content": null,
                      "tool_calls": [{
                        "id": "object-call",
                        "type": "function",
                        "function": {
                          "name": "SEARCH_COURSES",
                          "arguments": {"query": "材料化学"}
                        }
                      }]
                    }
                  }]
                }
            """.trimIndent()
        )
        val stringArguments = parseAgentToolDecision(
            """
                {
                  "choices": [{
                    "message": {
                      "role": "assistant",
                      "content": null,
                      "tool_calls": [{
                        "id": "string-call",
                        "type": "function",
                        "function": {
                          "name": "SEARCH_COURSES",
                          "arguments": "{\"query\":\"材料化学\"}"
                        }
                      }]
                    }
                  }]
                }
            """.trimIndent()
        )

        assertEquals("材料化学", objectArguments.calls.single().arguments["query"])
        assertEquals("材料化学", stringArguments.calls.single().arguments["query"])
    }

    @Test
    fun toolRoundPreservesReasoningAndAcceptsNormalizedFunctionNames() {
        val decision = parseAgentToolDecision(
            """
                {
                  "choices": [{
                    "finish_reason": "tool_calls",
                    "message": {
                      "role": "assistant",
                      "content": null,
                      "reasoning_content": "需要读取当前节次。",
                      "tool_calls": [{
                        "id": "period-call",
                        "type": "function",
                        "function": {
                          "name": "get-periods",
                          "arguments": "{}"
                        }
                      }]
                    }
                  }]
                }
            """.trimIndent()
        )

        assertEquals(AgentToolName.GET_PERIODS, decision.calls.single().name)
        assertEquals("tool_calls", decision.finishReason)
        assertEquals("需要读取当前节次。", decision.reasoning)
        assertEquals(
            "需要读取当前节次。",
            decision.assistantMessage["reasoning_content"]?.jsonPrimitive?.content
        )
    }

    @Test
    fun providerContentPartsAreCombinedAsFinalText() {
        val content = buildJsonArray {
            add(buildJsonObject {
                put("type", "text")
                put("text", "已准备修改。")
            })
            add(buildJsonObject {
                put("type", "text")
                put("text", "<agent_actions>[]</agent_actions>")
            })
        }

        assertEquals(
            "已准备修改。<agent_actions>[]</agent_actions>",
            agentTextFromJson(content)
        )
    }

    @Test
    fun everyToolIsHardScopedToCurrentSchedule() {
        val active = course(1, "当前课表课程", scheduleId = 1)
        val inactive = course(2, "其他课表课程", scheduleId = 2)
        val date = LocalDate.of(2026, 7, 27)
        val facts = DayAgentFacts(
            date = date,
            now = LocalDateTime.of(date, LocalTime.of(8, 0)),
            today = listOf(
                AgentCourseSlot(active, date, LocalTime.of(8, 0), LocalTime.of(8, 45)),
                AgentCourseSlot(inactive, date, LocalTime.of(9, 0), LocalTime.of(9, 45))
            ),
            tomorrow = emptyList(),
            week = emptyList(),
            weather = null,
            sourceHash = "test",
            periodDefinitions = listOf(
                PeriodEntity(1, "08:00", "08:45", scheduleId = 1),
                PeriodEntity(9, "19:00", "19:45", scheduleId = 2)
            ),
            scheduleId = 1,
            semesterCourses = listOf(active, inactive)
        )
        val calls = AgentToolName.entries.mapIndexed { index, name ->
            AgentToolCall(index.toString(), name, mapOf("query" to "课程"))
        }

        val rendered = executeAgentReadTools(calls, facts)
            .joinToString("\n") { it.content }

        assertTrue(rendered.contains("当前课表课程"))
        assertFalse(rendered.contains("其他课表课程"))
        assertFalse(rendered.contains("第9节"))
    }

    @Test
    fun populatedTimelineIsNotErasedWhenSemesterSnapshotIsTemporarilyEmpty() {
        val active = course(7, "刚导入的课程", scheduleId = 4)
        val date = LocalDate.of(2026, 7, 27)
        val facts = DayAgentFacts(
            date = date,
            now = LocalDateTime.of(date, LocalTime.of(8, 0)),
            today = listOf(
                AgentCourseSlot(active, date, LocalTime.of(8, 0), LocalTime.of(8, 45))
            ),
            tomorrow = emptyList(),
            week = listOf(
                AgentCourseSlot(active, date, LocalTime.of(8, 0), LocalTime.of(8, 45))
            ),
            weather = null,
            sourceHash = "import-transition",
            periodDefinitions = listOf(PeriodEntity(1, "08:00", "08:45", scheduleId = 4)),
            scheduleId = 4,
            semesterCourses = emptyList()
        )

        val results = executeAgentReadTools(
            listOf(
                AgentToolCall("semester", AgentToolName.GET_SEMESTER_SCHEDULE),
                AgentToolCall(
                    "search",
                    AgentToolName.SEARCH_COURSES,
                    mapOf("query" to "刚导入的课程")
                )
            ),
            facts
        )

        assertTrue(results.all { it.content.contains("刚导入的课程") })
        assertTrue(results.all { it.content.contains("当前课表ID=4") })
    }

    @Test
    fun toolPayloadIsRemovedWithoutEatingFollowingAnswer() {
        val raw = """
            我先读取一下设置。
            <tool_result name="GET_SETTINGS" id="settings">
            DARK_MODE=false
            </tool_result>
            当前应用正在跟随系统深浅模式。
        """.trimIndent()

        assertEquals(
            "当前应用正在跟随系统深浅模式。",
            sanitizeAgentToolOutput(raw)
        )
        assertEquals("当前应用正在跟随系统深浅模式。", agentMessageParts(raw).answer)
    }

    @Test
    fun incompleteStreamingToolPayloadStaysHidden() {
        val partial = """
            我先读取一下设置。
            <tool_result name="GET_SETTINGS" id="settings">
            DARK_MODE=false
        """.trimIndent()

        assertEquals("", sanitizeAgentToolOutput(partial))
        assertEquals("", agentMessageParts(partial).answer)
    }

    @Test
    fun fakeToolCallIsRemovedAndCannotReplaceFinalAnswer() {
        val raw = """
            <tool_call>
            {"name":"GET_COURSES","id":"courses"}
            </tool_call>
            当前课表共有 2 门课。
        """.trimIndent()

        assertEquals("当前课表共有 2 门课。", sanitizeAgentToolOutput(raw))
    }

    @Test
    fun settingsToolReturnsCurrentValuesInsteadOfCatalogOnly() {
        val facts = DayAgentFacts(
            date = LocalDate.of(2026, 7, 27),
            now = LocalDateTime.of(2026, 7, 27, 8, 0),
            today = emptyList(),
            tomorrow = emptyList(),
            week = emptyList(),
            weather = null,
            sourceHash = "settings",
            scheduleId = 3,
            settingSnapshot = mapOf(
                "WALLPAPER_BLUR_PERCENT" to "42",
                "COURSE_CARD_GLASS_ENABLED" to "true",
                "MORNING_PERIOD_COUNT" to "4",
                "NOON_PERIOD_COUNT" to "2",
                "AFTERNOON_PERIOD_COUNT" to "5",
                "EVENING_PERIOD_COUNT" to "3",
                "WALLPAPER_PRESENT" to "true",
                "WALLPAPER_PORTRAIT_SCALE" to "1.25"
            )
        )

        val result = executeAgentReadTools(
            listOf(AgentToolCall("settings", AgentToolName.GET_SETTINGS)),
            facts
        ).single().content

        assertTrue(result.contains("WALLPAPER_BLUR_PERCENT"))
        assertTrue(result.lineSequence().any { it.startsWith("WALLPAPER_BLUR_PERCENT|") && "|42|" in it })
        assertTrue(result.contains("COURSE_CARD_GLASS_ENABLED"))
        assertTrue(result.lineSequence().any { it.startsWith("COURSE_CARD_GLASS_ENABLED|") && "|true|" in it })
        assertTrue(result.contains("MORNING_PERIOD_COUNT"))
        assertTrue(result.contains("当前=4"))
        assertTrue(result.contains("WALLPAPER_PORTRAIT_SCALE"))
        assertTrue(result.contains("当前=1.25"))
    }

    @Test
    fun overviewAndWeekToolExposeUpcomingTermInsteadOfWeekOne() {
        val facts = DayAgentFacts(
            date = LocalDate.of(2026, 9, 1),
            now = LocalDateTime.of(2026, 9, 1, 8, 0),
            today = emptyList(),
            tomorrow = emptyList(),
            week = emptyList(),
            weather = null,
            sourceHash = "upcoming",
            scheduleId = 3,
            currentWeek = 1,
            termState = ScheduleTermState.UPCOMING,
            termStatus = "暂未开学"
        )

        val results = executeAgentReadTools(
            listOf(
                AgentToolCall("overview", AgentToolName.GET_CURRENT_OVERVIEW),
                AgentToolCall("week", AgentToolName.GET_WEEK_SCHEDULE)
            ),
            facts
        )

        assertTrue(results[0].content.contains("学期状态=UPCOMING（暂未开学）"))
        assertTrue(results[0].content.contains("当前有效教学周=无"))
        assertTrue(results[1].content.contains("当前没有有效教学周"))
    }

    @Test
    fun periodsToolReturnsTopologyAndEveryPersistedScheme() {
        val facts = DayAgentFacts(
            date = LocalDate.of(2026, 7, 27),
            now = LocalDateTime.of(2026, 7, 27, 8, 0),
            today = emptyList(),
            tomorrow = emptyList(),
            week = emptyList(),
            weather = null,
            sourceHash = "period-schemes",
            scheduleId = 3,
            settingSnapshot = mapOf(
                "MORNING_PERIOD_COUNT" to "4",
                "NOON_PERIOD_COUNT" to "2",
                "AFTERNOON_PERIOD_COUNT" to "4",
                "EVENING_PERIOD_COUNT" to "2"
            ),
            periodDefinitions = listOf(PeriodEntity(1, "08:00", "08:45", 3)),
            periodSchemes = listOf(
                AgentPeriodSchemeSnapshot(
                    id = 9,
                    name = "夏令时",
                    mode = PeriodSchemeMode.AUTO_MATCH,
                    isActive = true,
                    classDurationMinutes = 45,
                    breakDurationMinutes = 10,
                    morningStartTime = "08:00",
                    noonStartTime = "12:10",
                    afternoonStartTime = "14:00",
                    eveningStartTime = "19:20",
                    specialBreaks = mapOf(2 to 20),
                    overriddenPeriods = setOf(6),
                    times = listOf(PeriodSchemeTimeEntity(9, 1, "08:00", "08:45"))
                )
            ),
            activePeriodSchemeId = 9
        )

        val result = executeAgentReadTools(
            listOf(AgentToolCall("periods", AgentToolName.GET_PERIODS)),
            facts
        ).single().content

        assertTrue(result.contains("上午=4"))
        assertTrue(result.contains("名称=夏令时"))
        assertTrue(result.contains("模式=AUTO_MATCH"))
        assertTrue(result.contains("特殊课间={2=20}"))
        assertTrue(result.contains("第1节 08:00-08:45"))
    }

    @Test
    fun courseSearchDoesNotLeakWholeScheduleWhenNothingMatches() {
        val active = course(1, "真实课程", scheduleId = 3)
        val facts = DayAgentFacts(
            date = LocalDate.of(2026, 7, 27),
            now = LocalDateTime.of(2026, 7, 27, 8, 0),
            today = emptyList(),
            tomorrow = emptyList(),
            week = emptyList(),
            weather = null,
            sourceHash = "search",
            scheduleId = 3,
            semesterCourses = listOf(active)
        )

        val result = executeAgentReadTools(
            listOf(
                AgentToolCall(
                    "courses",
                    AgentToolName.SEARCH_COURSES,
                    mapOf("query" to "不存在的课程")
                )
            ),
            facts
        ).single().content

        assertTrue(result.contains("读取成功"))
        assertTrue(result.contains("没有匹配课程"))
        assertFalse(result.contains("真实课程"))
    }

    @Test
    fun modelReceivesAllToolsAndSearchSupportsOptionalCombinedFilters() {
        val definitions = agentToolDefinitions().toString()

        listOf(
            AgentToolName.GET_CURRENT_OVERVIEW,
            AgentToolName.SEARCH_COURSES,
            AgentToolName.GET_WEEK_SCHEDULE,
            AgentToolName.GET_SEMESTER_SCHEDULE,
            AgentToolName.GET_PERIODS,
            AgentToolName.GET_SETTINGS
        ).forEach { tool -> assertTrue(definitions.contains("\"name\":\"${tool.name}\"")) }
        assertTrue(definitions.contains("\"courseId\""))
        assertTrue(definitions.contains("\"weekday\""))
        assertTrue(definitions.contains("\"period\""))
        assertTrue(definitions.contains("\"additionalProperties\":false"))
        val search = agentResponsesToolDefinitions().map { it.jsonObject }
            .single { it["name"]?.jsonPrimitive?.content == "SEARCH_COURSES" }
            .getValue("parameters").jsonObject
        assertEquals(search.getValue("properties").jsonObject.keys,
            search.getValue("required").jsonArray.map { it.jsonPrimitive.content }.toSet())
    }

    @Test
    fun combinedSearchSelectsExactCourseAndRejectsInvalidOrEmptyFilters() {
        val exact = course(42, "英语", 1).copy(weekday = 3, periods = listOf(3, 4), weeks = listOf(1, 2, 3), weekParity = WeekParity.ODD)
        val facts = buildDayAgentFacts(emptyList(), defaultPeriods(), defaultConfig(), LocalDate.of(2026, 9, 7), null, now = LocalDateTime.of(2026, 9, 7, 9, 0))
            .copy(semesterCourses = listOf(exact, exact.copy(id = 43, periods = listOf(5)), exact.copy(id = 44, name = "英语听力")))
        fun read(args: Map<String, String>) = executeAgentReadTools(listOf(AgentToolCall("find", AgentToolName.SEARCH_COURSES, args)), facts).single()
        val found = read(mapOf("name" to "英语", "weekday" to "3", "period" to "3", "week" to "3"))
        assertTrue(found.success)
        assertTrue(found.content.contains("ID=42"))
        assertFalse(found.content.contains("ID=43"))
        assertFalse(found.content.contains("ID=44"))
        assertTrue(read(mapOf("courseId" to "43")).content.contains("ID=43"))
        assertTrue(read(mapOf("courseId" to "42", "week" to "2")).content.contains("没有匹配课程"))
        for (args in listOf(emptyMap(), mapOf("weekday" to "8"), mapOf("courseId" to "bad"), mapOf("unsupported" to "英语"))) {
            assertFalse(read(args).success)
        }
    }

    @Test
    fun searchTruncationIsExplicitAndSemesterReadKeepsAllMatches() {
        val facts = buildDayAgentFacts(emptyList(), defaultPeriods(), defaultConfig(), LocalDate.of(2026, 9, 7), null, now = LocalDateTime.of(2026, 9, 7, 9, 0))
            .copy(semesterCourses = (1L..30L).map { course(it, "实验课$it", 1).copy(customColorArgb = 0xFF112233L) })
        val results = executeAgentReadTools(listOf(
            AgentToolCall("find", AgentToolName.SEARCH_COURSES, mapOf("query" to "实验课")),
            AgentToolCall("all", AgentToolName.GET_SEMESTER_SCHEDULE)
        ), facts)
        assertTrue(results[0].content.contains("匹配共 30 条，仅展示前 24 条"))
        assertTrue(results[0].content.contains("GET_SEMESTER_SCHEDULE"))
        assertFalse(results[0].content.contains("ID=30"))
        assertTrue(results[1].content.contains("30|实验课30|"))
        assertTrue(results.all { "#FF112233" in it.content })
    }

    @Test
    fun strictNullFiltersAreAbsentInBothProviderProtocols() {
        val chat = parseAgentToolDecision("""{"choices":[{"message":{"tool_calls":[{"id":"find","function":{"name":"SEARCH_COURSES","arguments":{"query":null,"name":"英语","weekday":"3"}}}]}}]}""")
        val responses = parseAgentResponsesTurn("""{"output":[{"type":"function_call","call_id":"find","name":"SEARCH_COURSES","arguments":"{\"query\":null,\"name\":\"英语\",\"weekday\":\"3\"}"}]}""")
        assertEquals(mapOf("name" to "英语", "weekday" to "3"), chat.calls.single().arguments)
        assertEquals(chat.calls.single().arguments, responses.calls.single().arguments)
    }

    @Test
    fun completedSnapshotToolsAreRemovedWhileCourseSearchRemainsAvailable() {
        val definitions = agentToolDefinitions(
            includeMemoryTool = true,
            excludedTools = setOf(
                AgentToolName.GET_SETTINGS,
                AgentToolName.GET_PERIODS,
                AgentToolName.UPDATE_MEMORY
            )
        ).toString()

        assertFalse(definitions.contains("\"name\":\"GET_SETTINGS\""))
        assertFalse(definitions.contains("\"name\":\"GET_PERIODS\""))
        assertFalse(definitions.contains("\"name\":\"UPDATE_MEMORY\""))
        assertTrue(definitions.contains("\"name\":\"SEARCH_COURSES\""))
    }

    @Test
    fun toolCacheKeyIsStableAcrossArgumentOrderButKeepsDifferentQueriesSeparate() {
        val first = AgentToolCall(
            id = "first",
            name = AgentToolName.SEARCH_COURSES,
            arguments = linkedMapOf("query" to "高数", "scope" to "current")
        )
        val reordered = first.copy(
            id = "second",
            arguments = linkedMapOf("scope" to "current", "query" to "高数")
        )
        val different = first.copy(id = "third", arguments = mapOf("query" to "英语"))

        assertEquals(first.cacheKey(), reordered.cacheKey())
        assertFalse(first.cacheKey() == different.cacheKey())
    }

    @Test
    fun taskRequestAllowsReadingAndPlanningTogetherFromTheFirstRound() {
        val body = Json.parseToJsonElement(DayAgentChatTransport().agentBody(
            settings = AiImportSettings(profile = AiProviderPresets.deepSeek, apiKey = "test-key"),
            messages = listOf(buildJsonObject {
                put("role", "system")
                put("content", DayAgentPrompts.TaskStage)
            }),
            stream = false,
            includeTools = true
        )).jsonObject
        assertFalse(DayAgentPrompts.ChatSystem.contains("<agent_actions>"))
        assertTrue(DayAgentPrompts.FinalAnswerStage.contains("<agent_actions>"))
        assertEquals("auto", body["tool_choice"]?.jsonPrimitive?.content)
        assertTrue(body.getValue("tools").jsonArray.isNotEmpty())
        val instruction = body.getValue("messages").jsonArray.single().jsonObject.getValue("content").jsonPrimitive.content
        assertTrue(instruction.contains("<agent_actions>"))
        assertTrue(instruction.contains("并行"))
        assertTrue(instruction.contains("不要重复"))
    }

    @Test
    fun officialResponsesToolsUseFlattenedStrictFunctionSchema() {
        val definitions = agentResponsesToolDefinitions(includeMemoryTool = true)

        assertTrue(definitions.isNotEmpty())
        definitions.forEach { element ->
            val definition = element.jsonObject
            assertEquals("function", definition["type"]?.jsonPrimitive?.content)
            assertTrue(definition["name"]?.jsonPrimitive?.content.orEmpty().isNotBlank())
            assertEquals(true, definition["strict"]?.jsonPrimitive?.boolean)
            assertTrue(definition["parameters"]?.jsonObject?.containsKey("additionalProperties") == true)
            assertFalse(definition.containsKey("function"))
        }
    }

    @Test
    fun responsesFunctionCallKeepsCallIdAndDoesNotExposeReasoningSummary() {
        val turn = parseAgentResponsesTurn(
            """
                {
                  "status": "completed",
                  "output": [
                    {
                      "id": "rs_1",
                      "type": "reasoning",
                      "summary": [{"type": "summary_text", "text": "内部处理摘要"}]
                    },
                    {
                      "id": "fc_1",
                      "type": "function_call",
                      "call_id": "call_schedule",
                      "name": "get-week-schedule",
                      "arguments": "{\"unused\":\"value\"}"
                    }
                  ]
                }
            """.trimIndent()
        )

        assertEquals("call_schedule", turn.calls.single().id)
        assertEquals(AgentToolName.GET_WEEK_SCHEDULE, turn.calls.single().name)
        assertEquals("value", turn.calls.single().arguments["unused"])
        assertEquals("", turn.content)
        assertEquals(0, turn.unparsedToolCallCount)
        assertEquals(2, turn.outputItems.size)
    }

    @Test
    fun responsesFinalTextReadsOutputMessageWithoutDuplicatingTopLevelText() {
        val turn = parseAgentResponsesTurn(
            """
                {
                  "status": "completed",
                  "output_text": "课表读取完成。",
                  "output": [{
                    "id": "msg_1",
                    "type": "message",
                    "role": "assistant",
                    "content": [{
                      "type": "output_text",
                      "text": "课表读取完成。"
                    }]
                  }]
                }
            """.trimIndent()
        )

        assertEquals("课表读取完成。", turn.content)
        assertTrue(turn.calls.isEmpty())
    }

    @Test
    fun contextKeepsCompletedExchangesForAnUnfinishedCourseTask() {
        fun message(id: Long, role: String, content: String, status: String) =
            AgentMessageEntity(
                id = id,
                scheduleId = 1,
                sessionDate = "2026-07-30",
                role = role,
                content = content,
                createdAt = id,
                status = status
            )

        val originalRequest = "添加一节线性代数。课程备注：" + "请保留原文".repeat(1_400)
        val compact = agentConversationHistory(
            listOf(
                message(1, "user", originalRequest, "READY"),
                message(2, "assistant", "周几上课？", "READY"),
                message(3, "user", "周三", "READY"),
                message(4, "assistant", "第几节？", "READY"),
                message(5, "user", "第 3 节", "READY"),
                message(6, "assistant", "在哪个教室？", "READY"),
                message(7, "user", "失败问题", "FAILED"),
                message(8, "user", "仍在发送的问题", "PENDING")
            )
        )

        assertEquals(listOf(originalRequest, "周几上课？", "周三", "第几节？", "第 3 节", "在哪个教室？"),
            compact.map { it.content })
    }

    @Test
    fun officialSupportedMiMoModelReceivesAutonomousWebSearchAlongsideLocalTools() {
        assertTrue(
            supportsMiMoOfficialWebSearch(
                providerId = "mimo",
                baseUrl = "https://api.xiaomimimo.com/v1",
                model = "mimo-v2.5-pro"
            )
        )
        val definitions = agentToolDefinitions(includeMiMoWebSearch = true)
        val webSearch = definitions
            .map { it.jsonObject }
            .single { it["type"]?.jsonPrimitive?.content == "web_search" }

        assertEquals(false, webSearch["force_search"]?.jsonPrimitive?.boolean)
        assertEquals(3, webSearch["max_keyword"]?.jsonPrimitive?.int)
        assertEquals(1, webSearch["limit"]?.jsonPrimitive?.int)
        val forcedWebSearch = agentToolDefinitions(
            includeMiMoWebSearch = true,
            forceMiMoWebSearch = true
        ).map { it.jsonObject }
            .single { it["type"]?.jsonPrimitive?.content == "web_search" }
        assertEquals(true, forcedWebSearch["force_search"]?.jsonPrimitive?.boolean)
        assertTrue(
            definitions.jsonArray.any {
                it.jsonObject["function"]?.jsonObject
                    ?.get("name")?.jsonPrimitive?.content == "GET_CURRENT_OVERVIEW"
            }
        )
    }

    @Test
    fun webSearchIsNotSentToUnsupportedModelsOrCompatibleThirdPartyEndpoints() {
        assertFalse(
            supportsMiMoOfficialWebSearch(
                providerId = "mimo",
                baseUrl = "https://api.xiaomimimo.com/v1",
                model = "mimo-v2"
            )
        )
        assertTrue(
            supportsMiMoOfficialWebSearch(
                providerId = "custom",
                baseUrl = "https://api.xiaomimimo.com/v1",
                model = "mimo-v2.5"
            )
        )
        assertFalse(
            supportsMiMoOfficialWebSearch(
                providerId = "mimo",
                baseUrl = "https://example.com/v1",
                model = "mimo-v2.5"
            )
        )
    }

    @Test
    fun campusLifeToolsExposeCachedExamsGradesAndCreditsAndInvalidateHash() {
        val definitions = agentToolDefinitions()
        val names = definitions.mapNotNull { it.jsonObject["function"]?.jsonObject?.get("name")?.jsonPrimitive?.content }.toSet()
        assertTrue(AgentToolName.GET_CAMPUS_EXAMS.name in names)
        assertTrue(AgentToolName.GET_CAMPUS_GRADES.name in names)
        assertTrue(AgentToolName.GET_CAMPUS_CREDITS.name in names)
        val responsesRecovery = agentReadRecoveryTools(agentResponsesToolDefinitions())
            .mapNotNull { it.jsonObject["name"]?.jsonPrimitive?.content }
            .toSet()
        assertTrue(AgentToolName.GET_CAMPUS_EXAMS.name in responsesRecovery)
        assertTrue(AgentToolName.GET_CAMPUS_GRADES.name in responsesRecovery)
        assertTrue(AgentToolName.GET_CAMPUS_CREDITS.name in responsesRecovery)
        assertTrue(agentNeedsScheduleRead(listOf(buildJsonObject { put("role", "user"); put("content", "我最近有什么考试？") })))
        assertTrue(agentNeedsScheduleRead(listOf(buildJsonObject { put("role", "user"); put("content", "帮我看下加权绩点和学分") })))

        val emptyFacts = buildDayAgentFacts(
            emptyList(), defaultPeriods(), defaultConfig(),
            LocalDate.of(2026, 6, 15), null, now = LocalDateTime.of(2026, 6, 15, 10, 0)
        )
        val emptyResults = executeAgentReadTools(
            listOf(
                AgentToolCall("e0", AgentToolName.GET_CAMPUS_EXAMS),
                AgentToolCall("g0", AgentToolName.GET_CAMPUS_GRADES),
                AgentToolCall("c0", AgentToolName.GET_CAMPUS_CREDITS)
            ),
            emptyFacts
        )
        emptyResults.forEach {
            assertTrue(it.success)
            assertTrue(it.content.contains("未绑定校园生活教务账号"))
        }

        val campus = AgentCampusSnapshot(
            packId = "demo_univ",
            examsUpdatedAt = 1_781_500_000_000L,
            gradesUpdatedAt = 1_781_500_000_000L,
            creditsUpdatedAt = 1_781_500_000_000L,
            timetableUpdatedAt = 1_781_500_000_000L,
            timetableIntervalHours = 24,
            timetableTargetScheduleId = 1,
            timetableLastAdded = 1,
            timetableLastRemoved = 0,
            timetableLastChanged = 2,
            timetableLastTotal = 14,
            exams = listOf(
                com.xiaomanjun.sleepdownschedule.domain.campus.CampusExamEntry(
                    id = "ex1", title = "高等数学", date = "2026-06-18",
                    startTime = "09:00", endTime = "11:00", location = "一教 204", seat = "12", note = "期末"
                ),
                com.xiaomanjun.sleepdownschedule.domain.campus.CampusExamEntry(
                    id = "ex0", title = "大学英语", date = "2026-01-12",
                    startTime = "14:00", endTime = "16:00", location = "外语楼 301", seat = "05", note = "", term = "2025-2026-1"
                )
            ),
            grades = listOf(
                com.xiaomanjun.sleepdownschedule.domain.campus.CampusRecord(
                    title = "数据结构",
                    fields = mapOf("score" to "94", "gpa" to "4.0", "credits" to "4.0", "type" to "专业必修", "term" to "2025-2026-1")
                ),
                com.xiaomanjun.sleepdownschedule.domain.campus.CampusRecord(
                    title = "概率论",
                    fields = mapOf("score" to "55", "gpa" to "0.0", "credits" to "2.0", "type" to "专业必修", "term" to "2025-2026-2")
                )
            ),
            credits = listOf(
                com.xiaomanjun.sleepdownschedule.domain.campus.CampusRecord(
                    title = "专业必修",
                    fields = mapOf("required" to "20", "group" to "毕业学分要求")
                )
            )
        )
        val populatedFacts = buildDayAgentFacts(
            emptyList(), defaultPeriods(), defaultConfig(),
            LocalDate.of(2026, 6, 15), null, now = LocalDateTime.of(2026, 6, 15, 10, 0),
            campus = campus
        )
        assertTrue(populatedFacts.sourceHash != emptyFacts.sourceHash)

        val results = executeAgentReadTools(
            listOf(
                AgentToolCall("e1", AgentToolName.GET_CAMPUS_EXAMS),
                AgentToolCall("g1", AgentToolName.GET_CAMPUS_GRADES),
                AgentToolCall("c1", AgentToolName.GET_CAMPUS_CREDITS)
            ),
            populatedFacts
        )
        assertTrue(results[0].content.contains("高等数学"))
        assertTrue(results[0].content.contains("还有 3 天"))
        assertTrue(results[0].content.contains("一教 204"))
        assertTrue(results[0].content.contains("[2025-2026-1]"))
        assertTrue(results[0].content.contains("大学英语"))
        val atEnd = populatedFacts.copy(date = LocalDate.of(2026, 6, 18), now = LocalDateTime.of(2026, 6, 18, 11, 0))
        val finished = executeAgentReadTools(listOf(AgentToolCall("end", AgentToolName.GET_CAMPUS_EXAMS)), atEnd)
        assertTrue(finished.single().content.contains("待考 0 场，已结束 2 场"))

        assertTrue(results[1].content.contains("未通过 1 门"))
        assertTrue(results[1].content.contains("加权绩点=2.67"))
        assertTrue(results[1].content.contains("数据结构|94|4|4.00|专业必修"))

        assertTrue(results[2].content.contains("专业必修：已修 4 / 要求 20 学分（还差 16）"))
        assertTrue(results[2].content.contains("频率=每 24 小时"))
        assertTrue(results[2].content.contains("总计 14 门"))
    }

    private fun course(id: Long, name: String, scheduleId: Int) = CourseEntity(
        id = id,
        name = name,
        teacher = null,
        location = null,
        weekday = 1,
        periods = listOf(1),
        weeks = listOf(1),
        weekParity = WeekParity.ALL,
        note = null,
        scheduleId = scheduleId
    )
}
