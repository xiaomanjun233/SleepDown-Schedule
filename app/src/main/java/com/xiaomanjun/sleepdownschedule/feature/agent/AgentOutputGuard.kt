package com.xiaomanjun.sleepdownschedule.feature.agent

private val CompleteAgentToolResult = Regex(
    "<\\s*tool_(?:result|call)\\b[^>]*>[\\s\\S]*?<\\s*/\\s*tool_(?:result|call)\\s*>",
    RegexOption.IGNORE_CASE
)

private val IncompleteAgentToolResult = Regex(
    "<\\s*tool_(?:result|call)\\b[^>]*(?:>|$)[\\s\\S]*$",
    RegexOption.IGNORE_CASE
)

private val LeakedAgentFunctionProtocol = Regex(
    "(?:<\\s*[|｜]\\s*DSML\\s*[|｜]\\s*(?:tool_calls?|invoke|parameter)\\b|" +
        "<\\s*(?:tool_calls|function_call|invoke|parameter)\\b|" +
        "[\"'](?:tool_calls|function_call)[\"']\\s*:)",
    setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
)

internal fun containsLeakedAgentFunctionProtocol(content: String): Boolean =
    LeakedAgentFunctionProtocol.containsMatchIn(content)

internal class AgentProtocolViolationException :
    IllegalStateException("模型输出了无效的内部工具协议")

/**
 * Streams normal answer text with a short look-behind window while keeping provider-internal
 * function syntax out of the UI. A protocol failure can therefore be retried without briefly
 * flashing DSML or persisting it as an assistant message.
 */
internal class AgentFinalOutputGate(
    private val onDelta: (String) -> Unit,
    private val holdBackCharacters: Int = 64
) {
    private val content = StringBuilder()
    private var forwardedCharacters = 0
    private var holdingMetadata = false

    fun accept(delta: String) {
        if (delta.isEmpty()) return
        val scanStart = (content.length - holdBackCharacters).coerceAtLeast(0)
        content.append(delta)
        if (containsLeakedAgentFunctionProtocol(content.substring(scanStart))) {
            throw AgentProtocolViolationException()
        }
        // A private block can span arbitrarily many chunks. Once encountered, release only
        // the cleaned remainder at completion. Normal prose still streams incrementally.
        if (!holdingMetadata && MetadataStart.containsMatchIn(content.substring(scanStart))) {
            holdingMetadata = true
        }
        if (!holdingMetadata) forwardUntil((content.length - holdBackCharacters).coerceAtLeast(0))
    }

    fun finish(answer: String): String {
        if (answer.isBlank()) throw MissingAgentBodyException()
        if (containsLeakedAgentFunctionProtocol(answer)) throw AgentProtocolViolationException()
        if (content.toString() != answer) {
            throw IllegalStateException("AI 流式响应内容不完整，请重试")
        }
        if (!holdingMetadata) {
            forwardUntil(content.length)
            return answer
        }
        val visible = visibleAgentAnswer(answer)
        val prefix = content.substring(0, forwardedCharacters).trimStart()
        if (!visible.startsWith(prefix)) throw AgentProtocolViolationException()
        visible.removePrefix(prefix).takeIf(String::isNotEmpty)?.let(onDelta)
        return visible
    }

    private fun forwardUntil(endExclusive: Int) {
        if (endExclusive <= forwardedCharacters) return
        onDelta(content.substring(forwardedCharacters, endExclusive))
        forwardedCharacters = endExclusive
    }
}

/**
 * Tool payloads are an internal transport detail. Never persist or render them as assistant text.
 *
 * The incomplete form matters for streaming: from the first opening tag until its closing tag
 * arrives, the partial payload stays invisible. Once the close tag arrives, any natural-language
 * answer after it becomes visible immediately.
 */
private val MetadataStart = Regex("""<(?:agent_run_trace|think|thinking|analysis|reasoning|tool_result|tool_call)\b""",
    RegexOption.IGNORE_CASE)
private val PrivateModelBlock = Regex(
    """<(think|thinking|analysis|reasoning)\b[^>]*>.*?(?:</\1\s*>|$)""",
    setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
)
private val PartialMetadata = Regex("""<(?:agent_run_trace|think|thinking|analysis|reasoning)\b.*$""",
    setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

internal fun sanitizeAgentToolOutput(raw: String): String {
    val content = raw.replace(PrivateModelBlock, "").replace(PartialMetadata, "")
    if (containsLeakedAgentFunctionProtocol(content)) return ""
    val completeMatches = CompleteAgentToolResult.findAll(content).toList()
    if (completeMatches.isNotEmpty()) {
        return content
            .substring(completeMatches.last().range.last + 1)
            .replace(IncompleteAgentToolResult, "")
            .trim()
    }
    if (IncompleteAgentToolResult.containsMatchIn(content)) return ""
    return content.trim()
}
