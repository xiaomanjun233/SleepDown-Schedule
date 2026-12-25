package com.xiaomanjun.sleepdownschedule.feature.ai.provider

import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiEndpointStyle
import com.xiaomanjun.sleepdownschedule.feature.ai.model.AiImportSettings
import com.xiaomanjun.sleepdownschedule.feature.ai.model.hasCredentialConfiguration
import com.xiaomanjun.sleepdownschedule.feature.ai.model.normalizedForRequest
import com.xiaomanjun.sleepdownschedule.feature.ai.model.putChatSamplingAndReasoning
import com.xiaomanjun.sleepdownschedule.feature.ai.model.putResponsesReasoning
import com.xiaomanjun.sleepdownschedule.feature.ai.model.toProviderConfig
import com.xiaomanjun.sleepdownschedule.feature.ai.model.usesMimoProtocol
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.postJson
import com.xiaomanjun.sleepdownschedule.feature.ai.transport.redactAiUrl
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject

suspend fun testAiProviderConnection(settings: AiImportSettings): Result<String> {
    return withContext(Dispatchers.IO) {
        runCatching {
            require(settings.hasCredentialConfiguration()) { "请先配置 AI API Key" }
            require(settings.profile.baseUrl.isNotBlank()) { "请先配置接口地址" }
            require(settings.profile.defaultModel.isNotBlank()) { "请先配置模型名称" }
            val config = settings.toProviderConfig().normalizedForRequest()
            val response = if (config.endpointStyle == AiEndpointStyle.RESPONSES) {
                val body = buildJsonObject {
                    put("model", JsonPrimitive(config.model))
                    put("store", JsonPrimitive(false))
                    put("input", JsonPrimitive("请只回复 OK"))
                    putResponsesReasoning(config)
                    put("max_output_tokens", JsonPrimitive(32))
                }
                postJson(config.resolveRequestEndpoint(), config.apiKey, body.toString(), config.authType, config.providerId)
            } else {
                val body = buildJsonObject {
                    put("model", JsonPrimitive(config.model))
                    put("messages", buildJsonArray {
                        add(buildJsonObject {
                            put("role", JsonPrimitive("user"))
                            put("content", JsonPrimitive("请只回复 OK"))
                        })
                    })
                    putChatSamplingAndReasoning(config)
                    if (config.usesMimoProtocol()) {
                        put("max_completion_tokens", JsonPrimitive(32))
                    } else {
                        put("max_tokens", JsonPrimitive(32))
                    }
                }
                postJson(config.resolveRequestEndpoint(), config.apiKey, body.toString(), config.authType, config.providerId)
            }
            "连接测试成功\n" + response.compactForSettingsResult()
        }
    }
}

suspend fun diagnoseAiProviderNetwork(settings: AiImportSettings): Result<String> {
    return withContext(Dispatchers.IO) {
        runCatching {
            require(settings.profile.baseUrl.isNotBlank()) { "请先配置接口地址" }
            require(settings.profile.defaultModel.isNotBlank()) { "请先配置模型名称" }
            val config = settings.toProviderConfig().normalizedForRequest()
            val endpoint = config.resolveRequestEndpoint()
            val endpointUrl = URL(endpoint)
            val port = if (endpointUrl.port > 0) endpointUrl.port else endpointUrl.defaultPort.takeIf { it > 0 } ?: 443
            val result = StringBuilder()
            result.appendLine("接口：${redactAiUrl(endpoint)}")
            result.appendLine("模型：${config.model}")

            val addresses = runCatching { InetAddress.getAllByName(endpointUrl.host).toList() }
                .getOrElse {
                    result.appendLine("DNS：失败，${it.message.orEmpty()}")
                    return@runCatching result.toString().trim()
                }
            result.appendLine("DNS：${addresses.joinToString { it.hostAddress.orEmpty() }}")

            val tcpAddress = addresses.firstOrNull() ?: error("DNS 没有返回可用地址")
            runCatching {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(tcpAddress, port), 6_000)
                }
            }.onSuccess {
                result.appendLine("TCP $port：已连通 ${tcpAddress.hostAddress}")
            }.onFailure {
                result.appendLine("TCP $port：失败，${it.message.orEmpty()}")
                return@runCatching result.toString().trim()
            }

            runCatching {
                val rootUrl = URL("${endpointUrl.protocol}://${endpointUrl.host}${if (endpointUrl.port > 0) ":${endpointUrl.port}" else ""}")
                val connection = (rootUrl.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 6_000
                    readTimeout = 6_000
                    setRequestProperty("Accept", "application/json,text/plain,*/*")
                }
                try {
                    val status = connection.responseCode
                    result.appendLine("HTTPS：握手成功，根路径 HTTP $status")
                } finally {
                    connection.disconnect()
                }
            }.onFailure {
                result.appendLine("HTTPS：失败，${it.message.orEmpty()}")
            }

            if (!settings.hasCredentialConfiguration()) {
                result.appendLine("请求测试：跳过，未配置 API Key")
            } else {
                testAiProviderConnection(settings)
                    .onSuccess { result.appendLine("请求测试：成功") }
                    .onFailure { result.appendLine("请求测试：失败，${it.message.orEmpty()}") }
            }
            result.toString().trim()
        }
    }
}

private fun String.compactForSettingsResult(maxLength: Int = 360): String {
    val compact = replace(Regex("\\s+"), " ").trim()
    return if (compact.length <= maxLength) compact else compact.take(maxLength) + "..."
}
