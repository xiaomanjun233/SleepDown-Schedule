package com.xiaomanjun.sleepdownschedule.feature.agent

data class AgentPersistedMessageContent(
    val text: String,
    val attachmentFileName: String? = null,
    val attachmentFileNames: List<String> = listOfNotNull(attachmentFileName)
)

private val AgentImageMarkerRegex =
    Regex("""^\[\[agent_image:([A-Za-z0-9._-]+)]]\r?\n?""")

fun agentMessageContent(text: String, attachmentFileName: String?): String {
    return agentMessageContent(text, listOfNotNull(attachmentFileName?.takeIf { it.isNotBlank() }))
}

fun agentMessageContent(text: String, attachmentFileNames: List<String>): String =
    attachmentFileNames.joinToString("") { name ->
        require(name.matches(Regex("[A-Za-z0-9._-]+"))) { "附件文件名无效" }
        "[[agent_image:$name]]\n"
    } + text

fun parseAgentMessageContent(content: String): AgentPersistedMessageContent {
    val names = mutableListOf<String>()
    var text = content
    while (true) {
        val match = AgentImageMarkerRegex.find(text) ?: break
        names += match.groupValues[1]
        text = text.removeRange(match.range)
    }
    return AgentPersistedMessageContent(text, names.firstOrNull(), names)
}
