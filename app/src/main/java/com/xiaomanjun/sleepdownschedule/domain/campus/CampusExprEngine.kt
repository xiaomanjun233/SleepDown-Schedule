package com.xiaomanjun.sleepdownschedule.domain.campus

import java.nio.charset.Charset
import java.time.DateTimeException
import java.time.LocalDate
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

class CampusExprException(message: String) : IllegalArgumentException(message)

/** Parsed immutable expression node from the `campus-packs` v2 expression language. */
class CampusExpr internal constructor(
    val source: String,
    internal val root: CampusExprNode,
) {
    override fun toString(): String = source

    companion object {
        fun parse(source: String): CampusExpr {
            val parser = CampusExprParser(source)
            val node = parser.parseExpression()
            parser.expectEnd()
            return CampusExpr(source, node)
        }
    }
}

internal sealed interface CampusExprNode {
    data class Literal(val value: Any?) : CampusExprNode
    data class Ident(val name: String) : CampusExprNode
    data class ArrayLit(val items: List<CampusExprNode>) : CampusExprNode
    data class ObjectLit(val entries: List<Pair<String, CampusExprNode>>) : CampusExprNode
    data class Block(val statements: List<CampusExprNode>) : CampusExprNode
    data class Let(val name: String, val value: CampusExprNode, val body: CampusExprNode) : CampusExprNode
    data class Lambda(val params: List<String>, val body: CampusExprNode) : CampusExprNode
    data class Unary(val op: String, val operand: CampusExprNode) : CampusExprNode
    data class Binary(val op: String, val left: CampusExprNode, val right: CampusExprNode) : CampusExprNode
    data class Ternary(val cond: CampusExprNode, val whenTrue: CampusExprNode, val whenFalse: CampusExprNode) : CampusExprNode
    data class Index(val target: CampusExprNode, val key: CampusExprNode) : CampusExprNode
    data class Call(val callee: CampusExprNode, val args: List<CampusExprNode>) : CampusExprNode
}

private class CampusExprParser(private val s: String) {
    private var pos = 0

    private fun skip() {
        while (pos < s.length && s[pos].isWhitespace()) pos++
    }

    private fun peek(): Char = if (pos < s.length) s[pos] else '\u0000'

    private fun expect(c: Char) {
        skip()
        if (peek() != c) throw CampusExprException("表达式缺少 '$c'（位置 $pos）：$s")
        pos++
    }

    private fun matchWord(word: String): Boolean {
        skip()
        if (!s.startsWith(word, pos)) return false
        val after = pos + word.length
        if (after < s.length && (s[after].isLetterOrDigit() || s[after] == '_')) return false
        pos = after
        return true
    }

    private fun readOp(op: String): Boolean {
        if (!s.startsWith(op, pos)) return false
        pos += op.length
        return true
    }

    private fun readIdent(): String {
        skip()
        val start = pos
        if (pos >= s.length || !(s[pos].isLetter() || s[pos] == '_')) {
            throw CampusExprException("缺少标识符（位置 $pos）：$s")
        }
        while (pos < s.length && (s[pos].isLetterOrDigit() || s[pos] == '_')) pos++
        return s.substring(start, pos)
    }

    private fun readString(): String {
        val quote = s[pos++]
        val out = StringBuilder()
        while (true) {
            if (pos >= s.length) throw CampusExprException("字符串未闭合：$s")
            val c = s[pos++]
            if (c == quote) return out.toString()
            if (c == '\\') {
                if (pos >= s.length) throw CampusExprException("字符串转义不完整：$s")
                when (val e = s[pos++]) {
                    'n' -> out.append('\n')
                    't' -> out.append('\t')
                    'r' -> out.append('\r')
                    '\\' -> out.append('\\')
                    '"' -> out.append('"')
                    '\'' -> out.append('\'')
                    'u' -> {
                        if (pos + 4 > s.length) throw CampusExprException("字符串转义不完整：$s")
                        val hex = s.substring(pos, pos + 4)
                        val code = hex.toIntOrNull(16)
                            ?: throw CampusExprException("字符串转义不完整：$s")
                        pos += 4
                        out.append(code.toChar())
                    }
                    else -> {
                        out.append('\\')
                        out.append(e)
                    }
                }
            } else {
                out.append(c)
            }
        }
    }

    private fun readNumber(): Long {
        val start = pos
        while (pos < s.length && s[pos].isDigit()) pos++
        val token = s.substring(start, pos)
        return token.toLongOrNull() ?: throw CampusExprException("数字不合法：$token")
    }

    fun parseExpression(): CampusExprNode {
        skip()
        if (matchWord("let")) {
            val name = readIdent()
            expect('=')
            val value = parseExpression()
            expect(';')
            val body = parseExpression()
            return CampusExprNode.Let(name, value, body)
        }
        return parseTernary()
    }

    private fun parseTernary(): CampusExprNode {
        val cond = parseOr()
        skip()
        if (peek() == '?') {
            pos++
            val a = parseExpression()
            expect(':')
            val b = parseExpression()
            return CampusExprNode.Ternary(cond, a, b)
        }
        return cond
    }

    private fun parseOr(): CampusExprNode {
        var left = parseAnd()
        while (true) {
            skip()
            if (readOp("||")) left = CampusExprNode.Binary("||", left, parseAnd()) else return left
        }
    }

    private fun parseAnd(): CampusExprNode {
        var left = parseEquality()
        while (true) {
            skip()
            if (readOp("&&")) left = CampusExprNode.Binary("&&", left, parseEquality()) else return left
        }
    }

    private fun parseEquality(): CampusExprNode {
        var left = parseRelational()
        while (true) {
            skip()
            val op = when {
                readOp("==") -> "=="
                readOp("!=") -> "!="
                else -> return left
            }
            left = CampusExprNode.Binary(op, left, parseRelational())
        }
    }

    private fun parseRelational(): CampusExprNode {
        var left = parseAdditive()
        while (true) {
            skip()
            val op = when {
                readOp("<=") -> "<="
                readOp(">=") -> ">="
                readOp("<") -> "<"
                readOp(">") -> ">"
                else -> return left
            }
            left = CampusExprNode.Binary(op, left, parseAdditive())
        }
    }

    private fun parseAdditive(): CampusExprNode {
        var left = parseMultiplicative()
        while (true) {
            skip()
            val op = when {
                readOp("+") -> "+"
                readOp("-") -> "-"
                else -> return left
            }
            left = CampusExprNode.Binary(op, left, parseMultiplicative())
        }
    }

    private fun parseMultiplicative(): CampusExprNode {
        var left = parseUnary()
        while (true) {
            skip()
            val op = when {
                readOp("*") -> "*"
                readOp("/") -> "/"
                readOp("%") -> "%"
                else -> return left
            }
            left = CampusExprNode.Binary(op, left, parseUnary())
        }
    }

    private fun parseUnary(): CampusExprNode {
        skip()
        if (peek() == '!' && !s.startsWith("!=", pos)) {
            pos++
            return CampusExprNode.Unary("!", parseUnary())
        }
        if (peek() == '-' && !s.startsWith("->", pos)) {
            pos++
            return CampusExprNode.Unary("-", parseUnary())
        }
        return parsePostfix()
    }

    private fun parsePostfix(): CampusExprNode {
        var node = parsePrimary()
        while (true) {
            skip()
            when (peek()) {
                '[' -> {
                    pos++
                    val idx = parseExpression()
                    expect(']')
                    node = CampusExprNode.Index(node, idx)
                }
                '(' -> {
                    pos++
                    val args = mutableListOf<CampusExprNode>()
                    skip()
                    if (peek() != ')') {
                        while (true) {
                            args.add(parseExpression())
                            skip()
                            if (peek() == ',') {
                                pos++
                                continue
                            }
                            break
                        }
                    }
                    expect(')')
                    node = CampusExprNode.Call(node, args)
                }
                else -> return node
            }
        }
    }

    private fun looksLikeObject(): Boolean {
        val saved = pos
        return try {
            pos++
            skip()
            if (peek() == '}') return false
            if (peek() == '"' || peek() == '\'') {
                readString()
            } else {
                val first = peek()
                if (!(first.isLetter() || first == '_')) return false
                while (pos < s.length && (s[pos].isLetterOrDigit() || s[pos] == '_')) pos++
            }
            skip()
            peek() == ':'
        } catch (_: Exception) {
            false
        } finally {
            pos = saved
        }
    }

    private fun parsePrimary(): CampusExprNode {
        skip()
        val c = peek()
        if (c == '{') {
            if (looksLikeObject()) {
                pos++
                val entries = mutableListOf<Pair<String, CampusExprNode>>()
                while (true) {
                    skip()
                    if (peek() == '}') {
                        pos++
                        break
                    }
                    val key = if (peek() == '"' || peek() == '\'') readString() else readIdent()
                    skip()
                    expect(':')
                    val value = parseExpression()
                    entries.add(key to value)
                    skip()
                    when (peek()) {
                        ',' -> pos++
                        '}' -> {
                            pos++
                            break
                        }
                        else -> throw CampusExprException("对象字面量缺少 , 或 }：$s")
                    }
                }
                return CampusExprNode.ObjectLit(entries)
            }
            pos++
            val statements = mutableListOf<CampusExprNode>()
            while (true) {
                skip()
                if (peek() == '}') {
                    pos++
                    break
                }
                statements.add(parseExpression())
                skip()
                when (peek()) {
                    ';' -> pos++
                    '}' -> {
                        pos++
                        break
                    }
                    else -> throw CampusExprException("表达式块缺少 ; 或 }：$s")
                }
            }
            if (statements.isEmpty()) throw CampusExprException("空表达式块")
            return CampusExprNode.Block(statements)
        }
        if (c == '[') {
            pos++
            val items = mutableListOf<CampusExprNode>()
            skip()
            if (peek() != ']') {
                while (true) {
                    items.add(parseExpression())
                    skip()
                    if (peek() == ',') {
                        pos++
                        continue
                    }
                    break
                }
            }
            expect(']')
            return CampusExprNode.ArrayLit(items)
        }
        if (c == '(') {
            pos++
            val inner = parseExpression()
            expect(')')
            return inner
        }
        if (c == '"' || c == '\'') return CampusExprNode.Literal(readString())
        if (c.isDigit()) return CampusExprNode.Literal(readNumber())
        if (c.isLetter() || c == '_') {
            val word = readIdent()
            return when (word) {
                "true" -> CampusExprNode.Literal(true)
                "false" -> CampusExprNode.Literal(false)
                "null" -> CampusExprNode.Literal(null)
                "fn" -> {
                    expect('(')
                    val params = mutableListOf<String>()
                    skip()
                    if (peek() != ')') {
                        while (true) {
                            params.add(readIdent())
                            skip()
                            if (peek() == ',') {
                                pos++
                                continue
                            }
                            break
                        }
                    }
                    expect(')')
                    CampusExprNode.Lambda(params, parseExpression())
                }
                else -> CampusExprNode.Ident(word)
            }
        }
        throw CampusExprException("表达式无法解析（位置 $pos）：$s")
    }

    fun expectEnd() {
        skip()
        if (pos != s.length) throw CampusExprException("表达式末尾有多余内容：$s")
    }
}

internal interface CampusCallable {
    fun call(args: List<Any?>): Any?
}

/**
 * Sandboxed evaluator for `campus-packs` v2 expressions with step/depth/list-size guards.
 * Mirrors the upstream `campus_expr.py` semantics cleanly on the JVM without side effects.
 */
internal class CampusExprEngine(
    private val defs: Map<String, CampusExpr> = emptyMap(),
    private val captchaModels: Set<String> = emptySet(),
    private val captchaHandler: ((image: Any?, modelName: String) -> String)? = null,
    private val todayProvider: () -> LocalDate = { LocalDate.now() },
) {
    private var steps = 0
    private var depth = 0

    fun eval(expr: CampusExpr, env: Map<String, Any?> = emptyMap()): Any? {
        steps = 0
        depth = 0
        return evalNode(expr.root, env)
    }

    internal fun evalNode(node: CampusExprNode, env: Map<String, Any?>): Any? {
        steps++
        if (steps > MAX_STEPS) throw CampusExprException("表达式执行步数超限")
        if (depth > MAX_DEPTH) throw CampusExprException("表达式嵌套过深")
        depth++
        return try {
            when (node) {
                is CampusExprNode.Literal -> node.value
                is CampusExprNode.Ident -> resolveIdent(node.name, env)
                is CampusExprNode.ArrayLit -> {
                    if (node.items.size > MAX_LIST_SIZE) throw CampusExprException("数组过大")
                    node.items.map { evalNode(it, env) }
                }
                is CampusExprNode.ObjectLit -> LinkedHashMap<String, Any?>(node.entries.size).also { map ->
                    node.entries.forEach { (k, v) -> map[k] = evalNode(v, env) }
                }
                is CampusExprNode.Block -> {
                    var last: Any? = null
                    node.statements.forEach { last = evalNode(it, env) }
                    last
                }
                is CampusExprNode.Let -> {
                    val value = evalNode(node.value, env)
                    val next = HashMap<String, Any?>(env.size + 1)
                    next.putAll(env)
                    next[node.name] = value
                    evalNode(node.body, next)
                }
                is CampusExprNode.Lambda -> Closure(node.params, node.body, env)
                is CampusExprNode.Index -> indexValue(evalNode(node.target, env), evalNode(node.key, env))
                is CampusExprNode.Call -> {
                    val callee = evalNode(node.callee, env) as? CampusCallable
                        ?: throw CampusExprException("目标不可调用")
                    val args = node.args.map { evalNode(it, env) }
                    callee.call(args)
                }
                is CampusExprNode.Unary -> {
                    val value = evalNode(node.operand, env)
                    when (node.op) {
                        "!" -> !truthy(value)
                        "-" -> -toLong(value)
                        else -> throw CampusExprException("未知一元运算符：${node.op}")
                    }
                }
                is CampusExprNode.Binary -> evalBinary(node, env)
                is CampusExprNode.Ternary ->
                    if (truthy(evalNode(node.cond, env))) evalNode(node.whenTrue, env)
                    else evalNode(node.whenFalse, env)
            }
        } finally {
            depth--
        }
    }

    private fun resolveIdent(name: String, env: Map<String, Any?>): Any? {
        if (env.containsKey(name)) return env[name]
        defs[name]?.let { return evalNode(it.root, env) }
        if (name in BUILTIN_NAMES) return Builtin(name)
        throw CampusExprException("未知标识符：$name")
    }

    private fun evalBinary(node: CampusExprNode.Binary, env: Map<String, Any?>): Any {
        if (node.op == "&&") return truthy(evalNode(node.left, env)) && truthy(evalNode(node.right, env))
        if (node.op == "||") return truthy(evalNode(node.left, env)) || truthy(evalNode(node.right, env))
        val left = evalNode(node.left, env)
        val right = evalNode(node.right, env)
        return when (node.op) {
            "+" -> if (left is String || right is String) toText(left) + toText(right) else toLong(left) + toLong(right)
            "-" -> toLong(left) - toLong(right)
            "*" -> toLong(left) * toLong(right)
            "/" -> {
                val b = toLong(right)
                if (b == 0L) throw CampusExprException("除数不能为 0")
                toLong(left) / b
            }
            "%" -> {
                val b = toLong(right)
                if (b == 0L) throw CampusExprException("除数不能为 0")
                toLong(left) % b
            }
            "==" -> equalsValue(left, right)
            "!=" -> !equalsValue(left, right)
            "<", "<=", ">", ">=" -> {
                val cmp = if (left is String && right is String) {
                    left.compareTo(right)
                } else {
                    toLong(left).compareTo(toLong(right))
                }
                when (node.op) {
                    "<" -> cmp < 0
                    "<=" -> cmp <= 0
                    ">" -> cmp > 0
                    else -> cmp >= 0
                }
            }
            else -> throw CampusExprException("未知运算符：${node.op}")
        }
    }

    private inner class Closure(
        private val params: List<String>,
        private val body: CampusExprNode,
        private val captured: Map<String, Any?>,
    ) : CampusCallable {
        override fun call(args: List<Any?>): Any? {
            val env = HashMap<String, Any?>(captured.size + params.size)
            env.putAll(captured)
            params.forEachIndexed { index, param ->
                env[param] = args.getOrNull(index)
            }
            return evalNode(body, env)
        }
    }

    private inner class Builtin(private val name: String) : CampusCallable {
        override fun call(args: List<Any?>): Any? = callBuiltin(name, args)
    }

    private fun callBuiltin(name: String, args: List<Any?>): Any? = when (name) {
        "len" -> when (val v = args.getOrNull(0)) {
            null -> 0L
            is String -> v.length.toLong()
            is List<*> -> v.size.toLong()
            is Map<*, *> -> v.size.toLong()
            is ByteArray -> v.size.toLong()
            else -> throw CampusExprException("len 不支持该类型")
        }
        "str" -> toText(args.getOrNull(0))
        "int" -> toLong(args.getOrNull(0))
        "charAt" -> {
            val s = toText(args.getOrNull(0))
            val i = toLong(args.getOrNull(1))
            if (i in 0 until s.length.toLong()) s[i.toInt()].toString() else null
        }
        "charCodeAt" -> {
            val s = toText(args.getOrNull(0))
            val i = toLong(args.getOrNull(1))
            if (i in 0 until s.length.toLong()) s[i.toInt()].code.toLong() else null
        }
        "substring" -> {
            val s = toText(args.getOrNull(0))
            val len = s.length.toLong()
            val start = toLong(args.getOrNull(1)).coerceIn(0L, len).toInt()
            val end = if (args.size >= 3) toLong(args[2]).coerceIn(start.toLong(), len).toInt() else s.length
            s.substring(start, end)
        }
        "padStart" -> {
            val s = toText(args.getOrNull(0))
            val width = toLong(args.getOrNull(1)).toInt()
            val pad = args.getOrNull(2)?.let(::toText) ?: " "
            padStartMulti(s, width, pad)
        }
        "takeLast" -> {
            val s = toText(args.getOrNull(0))
            val n = toLong(args.getOrNull(1))
            when {
                n <= 0L -> ""
                n >= s.length.toLong() -> s
                else -> s.substring(s.length - n.toInt())
            }
        }
        "chunk" -> {
            val s = toText(args.getOrNull(0))
            val n = toLong(args.getOrNull(1))
            if (n <= 0L) throw CampusExprException("chunk 长度必须大于 0")
            val step = n.toInt()
            val out = ArrayList<String>((s.length + step - 1) / step)
            var i = 0
            while (i < s.length) {
                out.add(s.substring(i, min(s.length, i + step)))
                i += step
            }
            out
        }
        "join" -> needList(args.getOrNull(0), "join").joinToString(toText(args.getOrNull(1))) { toText(it) }
        "map" -> {
            val list = needList(args.getOrNull(0), "map")
            val fn = needFn(args.getOrNull(1), "map")
            list.mapIndexed { index, item -> fn.call(listOf(item, index.toLong())) }
        }
        "flatMap" -> {
            val list = needList(args.getOrNull(0), "flatMap")
            val fn = needFn(args.getOrNull(1), "flatMap")
            val out = ArrayList<Any?>()
            list.forEachIndexed { index, item ->
                val mapped = fn.call(listOf(item, index.toLong())) as? List<*>
                    ?: throw CampusExprException("flatMap 的函数需要返回数组")
                out.addAll(mapped)
                if (out.size > MAX_LIST_SIZE) throw CampusExprException("数组过大")
            }
            out
        }
        "filter" -> {
            val list = needList(args.getOrNull(0), "filter")
            val fn = needFn(args.getOrNull(1), "filter")
            list.filterIndexed { index, item -> truthy(fn.call(listOf(item, index.toLong()))) }
        }
        "range" -> {
            val start: Long
            val end: Long
            if (args.size >= 2) {
                start = toLong(args[0])
                end = toLong(args[1])
            } else {
                start = 0L
                end = toLong(args.getOrNull(0))
            }
            if (end < start) emptyList<Long>()
            else {
                if (end - start > MAX_LIST_SIZE) throw CampusExprException("range 过大")
                ArrayList<Long>((end - start).toInt()).also { out ->
                    var cur = start
                    while (cur < end) out.add(cur++)
                }
            }
        }
        "md5" -> CampusCrypto.md5Hex(toBytes(args.getOrNull(0)))
        "sha1" -> CampusCrypto.sha1Hex(toBytes(args.getOrNull(0)))
        "sha256" -> CampusCrypto.sha256Hex(toBytes(args.getOrNull(0)))
        "base36" -> base36(args.getOrNull(0))
        "pick" -> pick(args.getOrNull(0), args.getOrNull(1))
        "largestRows" -> largestRows(args.getOrNull(0))
        "sections" -> sections(args.getOrNull(0), args.getOrNull(1))
        "weekRanges" -> weekRanges(toText(args.getOrNull(0)))
        "trim" -> toText(args.getOrNull(0)).trim()
        "replace" -> toText(args.getOrNull(0)).replace(toText(args.getOrNull(1)), toText(args.getOrNull(2)))
        "academicTerm" -> academicTerm(args)
        "daysBetween" -> date(args.getOrNull(1)).toEpochDay() - date(args.getOrNull(0)).toEpochDay()
        "addDays" -> {
            val start = date(args.getOrNull(0))
            val offset = toLong(args.getOrNull(1))
            val epoch = start.toEpochDay()
            if (offset !in (LocalDate.of(1, 1, 1).toEpochDay() - epoch)..(LocalDate.of(9999, 12, 31).toEpochDay() - epoch)) {
                throw CampusExprException("日期超出范围")
            }
            start.plusDays(offset).toString()
        }
        "clockTime" -> clockTime(args.getOrNull(0)).orEmpty()
        "htmlOptionValues" -> htmlOptionValues(toText(args.getOrNull(0)), toText(args.getOrNull(1)))
        "today" -> todayProvider().toString()
        "has" -> {
            val list = args.getOrNull(0) as? List<*> ?: return false
            if (list.size > MAX_LIST_SIZE) throw CampusExprException("数组过大")
            val target = toText(args.getOrNull(1))
            list.any { toText(it) == target }
        }
        "max" -> max(toLong(args.getOrNull(0)), toLong(args.getOrNull(1)))
        "min" -> min(toLong(args.getOrNull(0)), toLong(args.getOrNull(1)))
        "stripTags" -> stripTags(toText(args.getOrNull(0)))
        "regexFirst" -> {
            val rx = compileRegex(toText(args.getOrNull(1)))
            val group = args.getOrNull(2)?.let(::toLong)?.toInt() ?: 1
            rx.find(toText(args.getOrNull(0)))?.let { groupValue(it, group) }.orEmpty()
        }
        "regexAll" -> {
            val rx = compileRegex(toText(args.getOrNull(1)))
            val group = args.getOrNull(2)?.let(::toLong)?.toInt() ?: 1
            val out = ArrayList<String>()
            for (match in rx.findAll(toText(args.getOrNull(0)))) {
                out.add(groupValue(match, group))
                if (out.size > MAX_LIST_SIZE) throw CampusExprException("匹配结果过多")
            }
            out
        }
        "regexReplace" -> {
            val rx = compileRegex(toText(args.getOrNull(1)))
            rx.replace(toText(args.getOrNull(0)), toText(args.getOrNull(2)))
        }
        "contains" -> toText(args.getOrNull(0)).contains(toText(args.getOrNull(1)))
        "split" -> {
            val s = toText(args.getOrNull(0))
            val sep = toText(args.getOrNull(1))
            if (sep.isEmpty()) listOf("") + s.map(Char::toString) + listOf("") else s.split(sep)
        }
        "indexOf" -> toText(args.getOrNull(0)).indexOf(toText(args.getOrNull(1))).toLong()
        "toMap" -> {
            val list = args.getOrNull(0) as? List<*> ?: return linkedMapOf<String, Any?>()
            if (list.size > MAX_LIST_SIZE) throw CampusExprException("数组过大")
            LinkedHashMap<String, Any?>().also { map ->
                for (item in list) {
                    if (item is List<*> && item.size >= 2 && item[0] != null) {
                        map[toText(item[0])] = item[1]
                    }
                }
            }
        }
        "htmlGrid" -> htmlGrid(toText(args.getOrNull(0)), toText(args.getOrNull(1)))
        "htmlGrids" -> htmlGrids(toText(args.getOrNull(0)))
        "urlEncode" -> {
            val charset = args.getOrNull(1)?.let(::toText) ?: "utf-8"
            urlEncode(toText(args.getOrNull(0)), charset)
        }
        "reverse" -> toText(args.getOrNull(0)).reversed()
        "base64Encode" -> CampusCrypto.base64Encode(toBytes(args.getOrNull(0)))
        "base64Decode" -> CampusCrypto.base64Decode(toText(args.getOrNull(0))).decodeToString()
        "base64DecodeBytes" -> CampusCrypto.base64Decode(toText(args.getOrNull(0)))
        "hexEncode" -> CampusCrypto.hexEncode(toBytes(args.getOrNull(0)))
        "hexDecode" -> CampusCrypto.hexDecode(toText(args.getOrNull(0))).decodeToString()
        "hexDecodeBytes" -> CampusCrypto.hexDecode(toText(args.getOrNull(0)))
        "randomString" -> CampusCrypto.randomString(toText(args.getOrNull(0)), toLong(args.getOrNull(1)).toInt())
        "captcha" -> {
            val image = args.getOrNull(0) ?: return ""
            val requested = args.getOrNull(1)?.let(::toText)?.trim().orEmpty()
            val resolvedName = when {
                requested.isNotEmpty() -> {
                    if (requested !in captchaModels) throw CampusExprException("验证码模型不存在：$requested")
                    requested
                }
                captchaModels.size == 1 -> captchaModels.first()
                else -> throw CampusExprException("未声明验证码模型")
            }
            captchaHandler?.invoke(image, resolvedName)
                ?: throw CampusExprException("验证码识别器未就绪（$resolvedName）")
        }
        "aesEcbEncrypt" -> CampusCrypto.base64Encode(CampusCrypto.aesEcbEncrypt(toBytes(args.getOrNull(0)), toBytes(args.getOrNull(1))))
        "aesEcbDecrypt" -> CampusCrypto.aesEcbDecrypt(cipherBytes(args.getOrNull(0)), toBytes(args.getOrNull(1))).decodeToString()
        "aesCbcEncrypt" -> CampusCrypto.base64Encode(
            CampusCrypto.aesCbcEncrypt(toBytes(args.getOrNull(0)), toBytes(args.getOrNull(1)), toBytes(args.getOrNull(2)))
        )
        "aesCbcDecrypt" -> CampusCrypto.aesCbcDecrypt(
            cipherBytes(args.getOrNull(0)), toBytes(args.getOrNull(1)), toBytes(args.getOrNull(2))
        ).decodeToString()
        "desEcbEncrypt" -> CampusCrypto.base64Encode(CampusCrypto.desEcbEncrypt(toBytes(args.getOrNull(0)), toBytes(args.getOrNull(1))))
        "desEcbDecrypt" -> CampusCrypto.desEcbDecrypt(cipherBytes(args.getOrNull(0)), toBytes(args.getOrNull(1))).decodeToString()
        "desCbcEncrypt" -> CampusCrypto.base64Encode(
            CampusCrypto.desCbcEncrypt(toBytes(args.getOrNull(0)), toBytes(args.getOrNull(1)), toBytes(args.getOrNull(2)))
        )
        "desCbcDecrypt" -> CampusCrypto.desCbcDecrypt(
            cipherBytes(args.getOrNull(0)), toBytes(args.getOrNull(1)), toBytes(args.getOrNull(2))
        ).decodeToString()
        "tripleDesEcbEncrypt" -> CampusCrypto.base64Encode(
            CampusCrypto.tripleDesEcbEncrypt(toBytes(args.getOrNull(0)), toBytes(args.getOrNull(1)))
        )
        "tripleDesEcbDecrypt" -> CampusCrypto.tripleDesEcbDecrypt(
            cipherBytes(args.getOrNull(0)), toBytes(args.getOrNull(1))
        ).decodeToString()
        "tripleDesCbcEncrypt" -> CampusCrypto.base64Encode(
            CampusCrypto.tripleDesCbcEncrypt(toBytes(args.getOrNull(0)), toBytes(args.getOrNull(1)), toBytes(args.getOrNull(2)))
        )
        "tripleDesCbcDecrypt" -> CampusCrypto.tripleDesCbcDecrypt(
            cipherBytes(args.getOrNull(0)), toBytes(args.getOrNull(1)), toBytes(args.getOrNull(2))
        ).decodeToString()
        "rsaEncrypt" -> CampusCrypto.base64Encode(
            CampusCrypto.rsaEncryptPkcs1(toBytes(args.getOrNull(0)), cipherBytes(args.getOrNull(1)))
        )
        else -> throw CampusExprException("未知函数：$name")
    }

    private fun needList(value: Any?, name: String): List<Any?> {
        if (value !is List<*>) throw CampusExprException("$name 需要数组")
        if (value.size > MAX_LIST_SIZE) throw CampusExprException("数组过大")
        return value
    }

    private fun needFn(value: Any?, name: String): CampusCallable =
        value as? CampusCallable ?: throw CampusExprException("$name 需要函数")

    companion object {
        const val MAX_STEPS = 1_000_000
        const val MAX_DEPTH = 120
        const val MAX_LIST_SIZE = 4_096

        internal val BUILTIN_NAMES = setOf(
            "len", "str", "int", "charAt", "charCodeAt", "substring", "padStart", "takeLast", "chunk",
            "join", "map", "range", "md5", "base36", "pick", "largestRows", "sections", "weekRanges",
            "trim", "replace", "today", "has", "max", "min", "filter", "stripTags", "regexFirst", "regexAll",
            "academicTerm", "daysBetween", "addDays", "clockTime", "htmlOptionValues",
            "contains", "split", "flatMap", "indexOf", "htmlGrid", "htmlGrids", "regexReplace", "urlEncode",
            "captcha", "toMap", "reverse", "base64Encode", "base64Decode", "base64DecodeBytes",
            "hexEncode", "hexDecode", "hexDecodeBytes",
            "aesCbcEncrypt", "aesCbcDecrypt", "rsaEncrypt", "randomString",
            "sha1", "sha256", "aesEcbEncrypt", "aesEcbDecrypt",
            "desEcbEncrypt", "desEcbDecrypt", "desCbcEncrypt", "desCbcDecrypt",
            "tripleDesEcbEncrypt", "tripleDesEcbDecrypt", "tripleDesCbcEncrypt", "tripleDesCbcDecrypt",
        )

        private val TABLE_RE = Regex("(?is)<table\\b([^>]*)>([\\s\\S]*?)</table>")
        private val TR_RE = Regex("(?is)<tr\\b[^>]*>([\\s\\S]*?)</tr>")
        private val CELL_RE = Regex("(?is)<(t[hd])\\b([^>]*)>([\\s\\S]*?)</\\1>")
        private val ROWSPAN_RE = Regex("(?i)rowspan\\s*=\\s*[\"']?(\\d+)")
        private val COLSPAN_RE = Regex("(?i)colspan\\s*=\\s*[\"']?(\\d+)")
        private val ID_RE = Regex("(?i)\\bid\\s*=\\s*[\"']([^\"']+)[\"']")
        private val WS_RE = Regex("\\s+")
        private val BR_RE = Regex("(?i)<\\s*br\\s*/?>")
        private val BLOCK_CLOSE_RE = Regex("(?i)</\\s*(p|div|li|tr|td|th)\\s*>")
        private val TAG_RE = Regex("<[^>]*>")
        private val INT_RE = Regex("[+-]?\\d+")

        fun toText(value: Any?): String = when (value) {
            null -> ""
            is String -> value
            is Boolean -> if (value) "true" else "false"
            is Long -> value.toString()
            is Int -> value.toString()
            is Double -> when {
                value.isNaN() -> "NaN"
                value.isInfinite() -> if (value > 0) "Infinity" else "-Infinity"
                value == value.toLong().toDouble() -> value.toLong().toString()
                else -> value.toString()
            }
            is List<*> -> "[" + value.joinToString(", ") { toText(it) } + "]"
            is Map<*, *> -> "{" + value.entries.joinToString(", ") { "${it.key}=${toText(it.value)}" } + "}"
            else -> value.toString()
        }

        fun toLong(value: Any?): Long = when (value) {
            is Boolean -> throw CampusExprException("无法转为整数：$value")
            is Long -> value
            is Int -> value.toLong()
            is Number -> {
                val d = value.toDouble()
                val l = d.toLong()
                if (d.isNaN() || d != l.toDouble()) throw CampusExprException("需要整数，得到 $value")
                l
            }
            is String -> {
                val trimmed = value.trim()
                if (INT_RE.matches(trimmed)) trimmed.toLongOrNull()
                    ?: throw CampusExprException("无法转为整数：$value")
                else throw CampusExprException("无法转为整数：$value")
            }
            else -> throw CampusExprException("无法转为整数：$value")
        }

        private fun toLongOrNull(raw: String): Long? {
            val trimmed = raw.trim()
            return if (INT_RE.matches(trimmed)) trimmed.toLongOrNull() else null
        }

        private fun toBytes(value: Any?): ByteArray =
            if (value is ByteArray) value else toText(value).toByteArray(Charsets.UTF_8)

        private fun cipherBytes(value: Any?): ByteArray =
            if (value is ByteArray) value else CampusCrypto.base64Decode(toText(value))

        fun truthy(value: Any?): Boolean = when (value) {
            null -> false
            is Boolean -> value
            is Number -> value.toDouble() != 0.0
            is String -> value.isNotEmpty()
            is List<*> -> value.isNotEmpty()
            is Map<*, *> -> value.isNotEmpty()
            else -> true
        }

        private fun equalsValue(a: Any?, b: Any?): Boolean {
            if (a == null || b == null) return a === b
            if (a is Boolean || b is Boolean) return a is Boolean && b is Boolean && a == b
            if (a is Number && b is Number) return a.toDouble() == b.toDouble()
            if (a is String && b is String) return a == b
            if (a is List<*> && b is List<*>) {
                return a.size == b.size && a.indices.all { equalsValue(a[it], b[it]) }
            }
            if (a is Map<*, *> && b is Map<*, *>) {
                return a.keys == b.keys && a.keys.all { equalsValue(a[it], b[it]) }
            }
            return false
        }

        private fun indexValue(target: Any?, key: Any?): Any? = when (target) {
            null -> null
            is Map<*, *> -> if (key == null) null else target[toText(key)]
            is List<*> -> {
                val i = toLong(key)
                if (i in 0 until target.size.toLong()) target[i.toInt()] else null
            }
            is String -> {
                val i = toLong(key)
                if (i in 0 until target.length.toLong()) target[i.toInt()].toString() else null
            }
            else -> throw CampusExprException("类型不可索引")
        }

        private fun compileRegex(pattern: String): Regex = try {
            Regex(pattern)
        } catch (_: Exception) {
            throw CampusExprException("正则表达式无效")
        }

        private fun groupValue(match: MatchResult, group: Int): String =
            if (group < 0 || group >= match.groupValues.size) match.value else match.groupValues[group]

        private fun padStartMulti(s: String, width: Int, pad: String): String {
            if (s.length >= width || pad.isEmpty()) return s
            val prefix = StringBuilder()
            while (prefix.length + s.length < width) prefix.append(pad)
            val combined = prefix.append(s).toString()
            return combined.substring(combined.length - width)
        }

        private fun base36(value: Any?): String {
            val n = if (value is String) {
                toLongOrNull(value) ?: throw CampusExprException("base36 参数不是整数")
            } else {
                toLong(value)
            }
            return n.toString(36)
        }

        private val datePattern = Regex("""[0-9]{4}-[0-9]{2}-[0-9]{2}""")
        private val clockPattern = Regex("""([01]?[0-9]|2[0-3]):?([0-5][0-9])""")

        private fun date(raw: Any?): LocalDate {
            val text = toText(raw)
            if (!datePattern.matches(text) || text.startsWith("0000")) throw CampusExprException("需要 YYYY-MM-DD 日期")
            return try {
                LocalDate.parse(text)
            } catch (_: DateTimeException) {
                throw CampusExprException("日期无效")
            }
        }

        private fun academicTerm(args: List<Any?>): Map<String, Any> {
            val day = date(args.getOrNull(0))
            val offset = args.getOrNull(1)?.let(::toLong) ?: 0L
            val spring = args.getOrNull(2)?.let(::toLong) ?: 2L
            val autumn = args.getOrNull(3)?.let(::toLong) ?: 8L
            if (offset !in -100L..100L || spring < 1 || spring >= autumn || autumn > 12) {
                throw CampusExprException("学期偏移或分界月份无效")
            }
            val half = offset + if (day.monthValue.toLong() in spring until autumn) 1 else 0
            val year = (if (day.monthValue < autumn) day.year - 1 else day.year) + Math.floorDiv(half, 2L)
            val number = Math.floorMod(half, 2L) + 1
            val schoolYear = "$year-${year + 1}"
            return mapOf("year" to year, "number" to number, "schoolYear" to schoolYear, "id" to "$schoolYear-$number")
        }

        internal fun clockTime(raw: Any?): String? {
            val match = clockPattern.matchEntire(toText(raw).trim()) ?: return null
            return match.groupValues[1].padStart(2, '0') + ":" + match.groupValues[2]
        }

        private val selectPattern = Regex("""(?is)<select\s+([^>]*)>(.*?)</select\s*>""")
        private val optionPattern = Regex("""(?i)<option\s+([^>]*)>""")
        private val attributePattern = Regex("""(?i)(?:^|\s)([^\s=]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))""")

        private fun htmlOptionValues(html: String, target: String): List<String> {
            fun attribute(attrs: String, key: String): String? {
                val match = attributePattern.findAll(attrs).firstOrNull { it.groupValues[1].equals(key, true) }
                    ?: return null
                return match.groups[2]?.value ?: match.groups[3]?.value ?: match.groups[4]?.value
            }
            val block = selectPattern.findAll(html).firstOrNull { attribute(it.groupValues[1], "id") == target }
                ?.groupValues?.get(2) ?: return emptyList()
            return buildList {
                for (option in optionPattern.findAll(block)) {
                    val value = attribute(option.groupValues[1], "value")?.trim().orEmpty()
                    if (value.isNotEmpty()) add(value)
                    if (size > MAX_LIST_SIZE) throw CampusExprException("选项过多")
                }
            }
        }

        internal fun stripTags(html: String): String =
            TAG_RE.replace(BLOCK_CLOSE_RE.replace(BR_RE.replace(html, " "), " "), "")
                .replace("&nbsp;", " ")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&amp;", "&")
                .trim()

        internal fun htmlGrids(html: String): List<Map<String, Any?>> {
            if (html.isBlank()) return emptyList()
            val out = mutableListOf<Map<String, Any?>>()
            for (table in TABLE_RE.findAll(html)) {
                val attrs = table.groupValues[1]
                val cells = gridCells(table.groupValues[2])
                if (cells.isEmpty()) continue
                val rowsMap = sortedMapOf<Int, MutableList<Map<String, Any?>>>()
                cells.forEach { cell ->
                    val rowIdx = (cell["row"] as Long).toInt()
                    rowsMap.getOrPut(rowIdx) { mutableListOf() }.add(cell)
                }
                val id = ID_RE.find(attrs)?.groupValues?.get(1).orEmpty()
                out.add(
                    linkedMapOf(
                        "id" to id,
                        "attrs" to attrs,
                        "cells" to cells,
                        "rows" to rowsMap.values.toList(),
                    )
                )
            }
            return out
        }

        internal fun htmlGrid(html: String, selector: String): List<Map<String, Any?>> {
            val grids = htmlGrids(html)
            if (grids.isEmpty()) return emptyList()
            val key = selector.trim().removePrefix("#").trim()
            val pool = if (key.isNotEmpty()) {
                val matched = grids.filter {
                    val id = it["id"] as String
                    val attrs = it["attrs"] as String
                    id == key || attrs.contains(key, ignoreCase = true)
                }
                matched.ifEmpty { grids }
            } else {
                grids
            }
            @Suppress("UNCHECKED_CAST")
            return pool.maxBy { (it["cells"] as List<*>).size }["cells"] as List<Map<String, Any?>>
        }

        private fun gridCells(tableHtml: String): List<Map<String, Any?>> {
            val occupied = HashSet<Int>()
            val grid = mutableListOf<Map<String, Any?>>()
            var rowIndex = 0
            for (tr in TR_RE.findAll(tableHtml)) {
                var col = 0
                for (cell in CELL_RE.findAll(tr.groupValues[1])) {
                    while (rowIndex * 1000 + col in occupied) col++
                    val attrs = cell.groupValues[2]
                    val inner = cell.groupValues[3]
                    val rowspan = (ROWSPAN_RE.find(attrs)?.groupValues?.get(1)?.toIntOrNull() ?: 1).coerceIn(1, 40)
                    val colspan = (COLSPAN_RE.find(attrs)?.groupValues?.get(1)?.toIntOrNull() ?: 1).coerceIn(1, 20)
                    for (dr in 0 until rowspan) {
                        for (dc in 0 until colspan) occupied.add((rowIndex + dr) * 1000 + (col + dc))
                    }
                    val text = WS_RE.replace(stripTags(inner), " ").trim()
                    grid.add(
                        linkedMapOf(
                            "row" to rowIndex.toLong(),
                            "col" to col.toLong(),
                            "text" to text,
                            "html" to inner,
                        )
                    )
                    col += colspan
                }
                rowIndex++
            }
            return grid
        }

        internal fun weekRanges(text: String): List<Long> {
            if (text.isBlank()) return emptyList()
            val weeks = LinkedHashSet<Long>()
            val normalized = text
                .replace('（', '(')
                .replace('）', ')')
                .replace('，', ',')
                .replace('、', ',')
                .replace(" ", "")
            for (raw in normalized.split(',')) {
                if (raw.isEmpty()) continue
                val parity = when {
                    '单' in raw -> 1
                    '双' in raw -> 2
                    else -> 0
                }
                val part = raw.replace("单", "").replace("双", "").replace("周", "")
                    .replace("(", "").replace(")", "")
                if (part.isEmpty()) continue
                val bounds = part.split('-')
                if (bounds.size > 2) continue
                val start = bounds.first().toLongOrNull() ?: continue
                val end = bounds.last().toLongOrNull() ?: continue
                if (start < 1L || start > end) continue
                var w = start
                while (w <= end) {
                    if (parity == 1 && w % 2L == 0L) {
                        w++
                        continue
                    }
                    if (parity == 2 && w % 2L != 0L) {
                        w++
                        continue
                    }
                    if (weeks.size > MAX_LIST_SIZE) throw CampusExprException("周次过多")
                    weeks.add(w)
                    w++
                }
            }
            return weeks.toList()
        }

        internal fun sections(csv: Any?, dash: Any?): List<Long>? {
            val raw = toText(csv).trim().ifEmpty { toText(dash).trim() }
            if (raw.isEmpty()) return null
            val commaParts = raw.split(',').map { it.trim() }
            if (commaParts.size > 1) {
                val values = commaParts.map { toLongOrNull(it) }
                if (values.all { it != null && it > 0L }) {
                    val nonNull = values.filterNotNull()
                    return listOf(nonNull.min(), nonNull.max())
                }
            }
            val normalized = raw.replace('，', ',').replace('~', '-').replace('—', '-').replace('－', '-')
            val parts = normalized.split('-').map { it.trim() }
            if (parts.size != 2) return null
            val start = toLongOrNull(parts[0]) ?: return null
            val end = toLongOrNull(parts[1]) ?: return null
            return if (start in 1L..end) listOf(start, end) else null
        }

        private fun pick(container: Any?, keysValue: Any?): String {
            if (container !is Map<*, *> || keysValue !is List<*>) return ""
            for (key in keysValue) {
                val raw = container[toText(key)] ?: continue
                val text = toText(raw).trim()
                if (text.isNotEmpty()) return text
            }
            return ""
        }

        private fun largestRows(value: Any?): List<Any?> {
            val candidates = mutableListOf<List<Any?>>()
            fun visit(cur: Any?) {
                when (cur) {
                    is List<*> -> {
                        if (cur.any { it is Map<*, *> }) candidates.add(cur)
                        cur.forEach(::visit)
                    }
                    is Map<*, *> -> cur.values.forEach(::visit)
                }
            }
            visit(value)
            if (candidates.isEmpty()) return emptyList()
            fun flatCount(rows: List<Any?>): Int = rows.count { row ->
                row is Map<*, *> && row.values.none { it is List<*> || it is Map<*, *> }
            }
            return candidates.maxWith(compareBy<List<Any?>>({ it.size }, { flatCount(it) }))
        }

        internal fun urlEncode(text: String, charsetName: String = "utf-8"): String {
            val cs = charsetName.trim().lowercase(Locale.ROOT)
            val charset = if (cs in setOf("gbk", "gb2312", "gb18030", "x-gbk")) {
                Charset.forName("GB18030")
            } else {
                Charsets.UTF_8
            }
            val bytes = text.toByteArray(charset)
            val hex = "0123456789ABCDEF"
            return buildString(bytes.size * 3) {
                for (raw in bytes) {
                    val b = raw.toInt() and 0xFF
                    val plain = b in 48..57 || b in 65..90 || b in 97..122 || b == 45 || b == 95 || b == 46 || b == 126
                    if (plain) append(b.toChar())
                    else {
                        append('%')
                        append(hex[b ushr 4])
                        append(hex[b and 0x0F])
                    }
                }
            }
        }
    }
}
