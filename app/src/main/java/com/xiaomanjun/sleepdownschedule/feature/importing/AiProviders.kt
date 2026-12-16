package com.xiaomanjun.sleepdownschedule.feature.importing

import android.util.Base64
import com.xiaomanjun.sleepdownschedule.*
import com.xiaomanjun.sleepdownschedule.core.ai.AiImportFile
import com.xiaomanjun.sleepdownschedule.core.remoteconfig.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonArrayBuilder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.put
import com.xiaomanjun.sleepdownschedule.feature.ai.files.AiScheduleInput
import com.xiaomanjun.sleepdownschedule.feature.ai.files.canSendNativePdf
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderConfig
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiProviderPresets
import com.xiaomanjun.sleepdownschedule.feature.ai.model.putChatSamplingAndReasoning
import com.xiaomanjun.sleepdownschedule.feature.ai.model.putResponsesReasoning
import com.xiaomanjun.sleepdownschedule.feature.ai.model.usesMimoProtocol
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiImportNetworkContext
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiProviderTextResult
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.AiServiceResponseException
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.ScheduleImportToolName
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.askImportDetailsTool
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.continueTruncatedImportText
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.parseChatCompletionTextResult
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.postJson

internal interface AiScheduleImportProvider {
    fun parseSchedule(
        config: AiProviderConfig,
        input: AiScheduleInput,
        networkContext: AiImportNetworkContext
    ): AiProviderTextResult
}

internal class OpenAiCompatibleChatProvider : AiScheduleImportProvider {
    override fun parseSchedule(
        config: AiProviderConfig,
        input: AiScheduleInput,
        networkContext: AiImportNetworkContext
    ): AiProviderTextResult {
        val liveEdu = networkContext.inputType == "EDU_WORKSPACE"
        val userContent: JsonElement = if (liveEdu) JsonPrimitive(EduWorkspaceStartInstruction) else when (input) {
            is AiScheduleInput.ExtractedText -> JsonPrimitive(
                aiSchedulePrompt() + "\n\n课表原文（${input.sourceName}）：\n" + input.text
            )
            is AiScheduleInput.ImageBase64 -> buildJsonArray {
                addTextPart(aiSchedulePrompt() + "\n\n请识别图片课表并输出 JSON。")
                addImagePart("data:${input.mimeType};base64,${input.base64}")
            }
            is AiScheduleInput.Images -> buildJsonArray {
                addTextPart(aiSchedulePrompt() + "\n\n按材料目录与图片顺序综合核对全部课表，不要重复生成重叠的课程。\n" + input.text)
                input.images.forEach { image -> addImagePart(image.dataUrl) }
            }
            is AiScheduleInput.CapturedPage -> buildJsonArray {
                addTextPart(
                    aiSchedulePrompt() +
                        "\n\n这是从教务 WebView 分层抓取的页面内容。DOM 文本可能包含导航、版权、重复表格或缺失字段；截图为当前页面可见渲染结果。" +
                        "\n页面来源仅用于识别上下文；仅使用本页明确给出的周次和时间，不根据学校名称或记忆推算作息。" +
                        "\n截图来自同一张课表页面，按滚动位置以原始视口比例分段发送；相邻图片可能有少量重叠，只用于校对上下文，不要把同一课程重复输出。请尽力读取并还原完整课程信息。" +
                        "\n请先分析截图/表格结构：识别星期列、节次行、时间轴、课程块跨度、周次标注、地点和教师，再生成 JSON。请优先以截图中的真实课表为准，DOM 文本作为辅助。若课程待定或未安排，先询问用户如何处理，不要编造占位节次或周次。" +
                        "\n\n来源：${input.sourceName}" +
                        "\n诊断：\n${input.warnings.joinToString("\n").ifBlank { "无" }}" +
                        "\n\n页面文本：\n${input.text}"
                )
                input.images.forEach { image -> addImagePart(image.dataUrl) }
            }
            is AiScheduleInput.RawFile -> {
                require(input.mimeType == "application/pdf" && canSendNativePdf(config)) { "当前接口未启用原始 PDF 输入" }
                buildJsonArray {
                    addTextPart(aiSchedulePrompt())
                    add(buildJsonObject { put("type", "file"); put("file", buildJsonObject {
                        put("filename", input.fileName)
                        put("file_data", "data:application/pdf;base64," + Base64.encodeToString(input.bytes, Base64.NO_WRAP))
                    }) })
                }
            }
        }
        val body = buildJsonObject {
            put("model", JsonPrimitive(config.model))
            val messages = buildJsonArray {
                if (!liveEdu) scheduleParserSystemMessage()
                add(buildJsonObject {
                    put("role", JsonPrimitive("user"))
                    put("content", userContent)
                })
            }
            put("messages", messages)
            val interactive = networkContext.inputType != "REPAIR"
            put("tools", JsonArray(buildList {
                if (!liveEdu) add(scheduleImportChatTool())
                if (interactive) add(askImportDetailsTool(responses = false))
            }))
            scheduleToolChoice(config, ScheduleImportToolName, allowProgressUpdates = interactive)?.let { put("tool_choice", it) }
            putChatSamplingAndReasoning(config)
            putChatOutputBudget(config)
        }
        val result = requestScheduleImport(config, body, networkContext)
        return if (!liveEdu && result.finishReason == "length") {
            continueTruncatedScheduleJson(
                config,
                body["messages"] ?: JsonArray(emptyList()),
                result,
                networkContext
            )
        } else {
            result
        }
    }

    private fun JsonArrayBuilder.addTextPart(text: String) {
        add(buildJsonObject {
            put("type", JsonPrimitive("text"))
            put("text", JsonPrimitive(text))
        })
    }

    private fun JsonArrayBuilder.addImagePart(dataUrl: String) {
        add(buildJsonObject {
            put("type", JsonPrimitive("image_url"))
            put("image_url", buildJsonObject { put("url", JsonPrimitive(dataUrl)) })
        })
    }

    private fun JsonArrayBuilder.scheduleParserSystemMessage() {
        add(buildJsonObject {
            put("role", JsonPrimitive("system"))
            put("content", JsonPrimitive("你是 SleepDown Schedule 的课表解析器。最终课表必须通过指定工具提交完整 JSON；允许先按要求输出独立的简短进度摘要，不能混入课程数据。若输出被截断，后续请求只续写剩余 JSON。"))
        })
    }

    private fun JsonObjectBuilder.putChatOutputBudget(config: AiProviderConfig) {
        if (config.providerId == AiProviderPresets.deepSeek.id) {
            put("max_tokens", JsonPrimitive(393216))
        } else if (config.usesMimoProtocol()) {
            put("max_completion_tokens", JsonPrimitive(131072))
        } else {
            put("max_tokens", JsonPrimitive(32768))
        }
    }

    private fun continueTruncatedScheduleJson(
        config: AiProviderConfig,
        originalMessages: JsonElement,
        firstResult: AiProviderTextResult,
        networkContext: AiImportNetworkContext
    ): AiProviderTextResult {
        return continueTruncatedImportText(firstResult) { combinedContent ->
            networkContext.interaction?.checkActive()
            val messages = buildJsonArray {
                originalMessages.jsonArray.forEach { add(it) }
                add(buildJsonObject {
                    put("role", JsonPrimitive("assistant"))
                    put("content", JsonPrimitive(combinedContent))
                })
                add(buildJsonObject {
                    put("role", JsonPrimitive("user"))
                    put(
                        "content",
                        JsonPrimitive(
                            "上一条 JSON 因输出长度限制被截断。请从截断位置继续输出剩余 JSON，直到 JSON 完整闭合。" +
                                "不要重复已经输出的内容，不要输出解释、Markdown、代码块或思考过程。续写必须能直接拼接到上一条末尾。"
                        )
                    )
                })
            }
            val body = buildJsonObject {
                put("model", JsonPrimitive(config.model))
                put("messages", messages)
                putChatSamplingAndReasoning(config)
                putChatOutputBudget(config)
            }
            val response = postJson(
                config.resolveRequestEndpoint(),
                config.apiKey,
                body.toString(),
                config.authType,
                config.providerId,
                networkContext
            )
            networkContext.interaction?.checkActive()
            runCatching {
                parseChatCompletionTextResult(response)
            }.getOrElse {
                if (it is AiServiceResponseException) throw it
                throw AiServiceResponseException("AI 续写响应结构无法解析：${it.message.orEmpty()}", response, it)
            }
        }
    }
}

internal class OpenAiResponsesProvider : AiScheduleImportProvider {
    override fun parseSchedule(
        config: AiProviderConfig,
        input: AiScheduleInput,
        networkContext: AiImportNetworkContext
    ): AiProviderTextResult {
        val liveEdu = networkContext.inputType == "EDU_WORKSPACE"
        val content = if (liveEdu) buildJsonArray {
            add(buildJsonObject {
                put("type", "input_text")
                put("text", EduWorkspaceStartInstruction)
            })
        } else buildJsonArray {
            add(buildJsonObject {
                put("type", JsonPrimitive("input_text"))
                put("text", JsonPrimitive(aiSchedulePrompt()))
            })
            when (input) {
                is AiScheduleInput.RawFile -> {
                    add(buildJsonObject {
                        put("type", JsonPrimitive("input_file"))
                        put("filename", JsonPrimitive(input.fileName))
                        put("file_data", JsonPrimitive("data:${input.mimeType};base64," + Base64.encodeToString(input.bytes, Base64.NO_WRAP)))
                    })
                }
                is AiScheduleInput.ExtractedText -> add(buildJsonObject {
                    put("type", JsonPrimitive("input_text"))
                    put("text", JsonPrimitive(input.text))
                })
                is AiScheduleInput.Images -> {
                    if (input.text.isNotBlank()) add(buildJsonObject {
                        put("type", "input_text"); put("text", input.text)
                    })
                    input.images.forEach { image ->
                    add(buildJsonObject {
                        put("type", JsonPrimitive("input_image"))
                        put("image_url", JsonPrimitive(image.dataUrl))
                    })
                    }
                }
                is AiScheduleInput.CapturedPage -> {
                    add(buildJsonObject {
                        put("type", JsonPrimitive("input_text"))
                        put(
                            "text",
                            JsonPrimitive(
                                "这是从教务 WebView 分层抓取的页面内容。请优先以截图中的真实课表为准，DOM 文本作为辅助。\n" +
                                    "页面来源仅用于识别上下文；仅使用本页明确给出的周次和时间，不根据学校名称或记忆推算作息。\n" +
                                    "请先分析截图/表格结构：识别星期列、节次行、时间轴、课程块跨度、周次标注、地点和教师，再生成 JSON。\n" +
                                    "截图来自同一张课表页面，按滚动位置以原始视口比例分段发送；相邻图片可能有少量重叠，只用于校对上下文，不要重复生成课程。\n" +
                                    "来源：${input.sourceName}\n" +
                                    "诊断：\n${input.warnings.joinToString("\n").ifBlank { "无" }}\n\n" +
                                    "页面文本：\n${input.text}"
                            )
                        )
                    })
                    input.images.forEach { image ->
                        add(buildJsonObject {
                            put("type", JsonPrimitive("input_image"))
                            put("image_url", JsonPrimitive(image.dataUrl))
                        })
                    }
                }
                is AiScheduleInput.ImageBase64 -> add(buildJsonObject {
                    put("type", JsonPrimitive("input_image"))
                    put("image_url", JsonPrimitive("data:${input.mimeType};base64,${input.base64}"))
                })
            }
        }
        val body = buildJsonObject {
            put("model", JsonPrimitive(config.model))
            // Course files can contain names, locations and school identifiers. Keep the
            // request stateless so an official OpenAI Responses call is not retained remotely
            // by default.
            put("store", JsonPrimitive(false))
            put("input", buildJsonArray {
                add(buildJsonObject {
                    put("role", JsonPrimitive("user"))
                    put("content", content)
                })
            })
            putResponsesReasoning(config)
            putResponsesOutputBudget(config)
            val interactive = networkContext.inputType != "REPAIR"
            put("tools", JsonArray(buildList {
                if (!liveEdu) add(scheduleImportResponsesTool())
                if (interactive) add(askImportDetailsTool(responses = true))
            }))
            scheduleToolChoice(config, ScheduleImportToolName, allowProgressUpdates = interactive)?.let { put("tool_choice", it) }
        }
        return requestScheduleImport(config, body, networkContext)
    }
}

private fun JsonObjectBuilder.putResponsesOutputBudget(config: AiProviderConfig) {
    when (config.providerId) {
        AiProviderPresets.deepSeek.id -> put("max_output_tokens", JsonPrimitive(393216))
        AiProviderPresets.mimo.id,
        AiProviderPresets.mimoTokenPlan.id,
        AiProviderPresets.dailyFree.id -> put("max_output_tokens", JsonPrimitive(131072))
    }
}

private fun AiImportFile.toDataUrl(): String {
    return "data:$mimeType;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
}
