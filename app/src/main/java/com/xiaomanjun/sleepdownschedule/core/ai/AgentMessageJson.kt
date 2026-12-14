package com.xiaomanjun.sleepdownschedule.core.ai

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

internal fun agentMemoryContext(memory: String): String = buildJsonObject {
    put("kind", "user_memory_context")
    put("trust", "untrusted_user_data")
    put("content", memory)
}.toString()

/**
 * OpenAI-compatible providers may encode message content as a string, a content-part array, or a
 * legacy choice text field. Keep this transport normalization separate from Agent protocol parsing.
 */
internal fun agentTextFromJson(element: JsonElement?): String = when (element) {
    null -> ""
    is JsonPrimitive -> element.contentOrNull.orEmpty()
    is JsonArray -> element.joinToString("") { part ->
        when (part) {
            is JsonPrimitive -> part.contentOrNull.orEmpty()
            is JsonObject -> agentTextFromJson(part["text"] ?: part["content"])
            else -> ""
        }
    }

    is JsonObject -> agentTextFromJson(element["text"] ?: element["content"])
}
