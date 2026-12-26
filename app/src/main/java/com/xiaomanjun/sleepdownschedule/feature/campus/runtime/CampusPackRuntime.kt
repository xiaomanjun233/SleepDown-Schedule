package com.xiaomanjun.sleepdownschedule.feature.campus.runtime

import com.xiaomanjun.sleepdownschedule.domain.campus.CampusCrypto
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusExpr
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusExprEngine
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusPack
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusPrepareStep
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusRecord
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusRecordsSpec
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusRequestSpec
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusTimeSlot
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusTimetableCourse
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusTimetableResult
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusTimetableSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicInteger

class CampusSessionExpiredException(message: String) : IOException(message)

/**
 * Pure-HTTP runtime executor for `campus-packs` v2.
 * Supports multi-step login with session caching/single-flight, automatic re-login on 401 or
 * `sessionExpired`, `once` + `fallback` semester retry, bounded parallel weekly fetching,
 * `mergeAdjacent` consolidation, and paginated `records`.
 */
class CampusPackRuntime(
    private val httpClient: CampusHttpClient = CampusHttpClient(),
    private val sessionCache: CampusSessionCache = CampusSessionCache.shared,
    private val captchaHandler: ((image: Any?, modelName: String) -> String)? = null,
    private val todayProvider: () -> LocalDate = { LocalDate.now() },
    private val maxWeeklyConcurrency: Int = 4,
) {
    private data class SessionHandle(
        val key: String,
        val jar: CampusCookieJar,
        val outputs: Map<String, Any?>,
        val cached: CampusSessionCache.CachedSession? = null,
    )

    private data class RequestOutcome(
        val result: CampusHttpResult,
        val bodyValue: Any?,
        val rawText: String,
    )

    suspend fun testLogin(pack: CampusPack, credentials: Map<String, String>) = withContext(Dispatchers.IO) {
        val session = acquireSession(pack, credentials, forceFresh = true)
        val env = LinkedHashMap<String, Any?>()
        env.putAll(credentials)
        env.putAll(session.outputs)
        runPrepareSteps(pack, pack.prepare, env, session.jar)
        if (pack.login == null && pack.prepare.none { it.check != null }) {
            // Cookie-only packs without a prepare check must actually contact the declared service.
            when (val capability = pack.capabilities.first()) {
                is CampusTimetableSpec -> {
                    env["week"] = if (capability.probe) null else 1L
                    val response = envWithResponse(env, executeRequest(pack, capability.request, env, session.jar))
                    requireCheck(pack, capability.check, capability.message, capability.errorText?.resolve(), response, "课表加载失败")
                    capability.totalWeeks?.let {
                        val value = evalExpr(pack, it, response)
                        if (!capability.once || value != null) checkedWeekCount(CampusExprEngine.toLong(value))
                    }
                }
                is CampusRecordsSpec -> {
                    runPrepareSteps(pack, capability.prepare, env, session.jar)
                    capability.pagination?.let {
                        env["page"] = 1L
                        env["pageSize"] = it.size.toLong()
                    }
                    val response = envWithResponse(env, executeRequest(pack, capability.request, env, session.jar))
                    requireCheck(pack, capability.check, capability.message, capability.errorText?.resolve(), response, "查询失败")
                }
            }
        }
    }

    suspend fun fetchTimetable(
        pack: CampusPack,
        credentials: Map<String, String>,
        spec: CampusTimetableSpec = pack.timetableCapability()
            ?: error("该功能包未声明课表能力"),
    ): CampusTimetableResult = withContext(Dispatchers.IO) {
        withSessionRetry(pack, credentials) { session ->
            if (spec.once) fetchOnceTimetable(pack, spec, credentials, session)
            else fetchWeeklyTimetable(pack, spec, credentials, session)
        }
    }

    suspend fun fetchRecords(
        pack: CampusPack,
        credentials: Map<String, String>,
        spec: CampusRecordsSpec,
    ): List<CampusRecord> = withContext(Dispatchers.IO) {
        withSessionRetry(pack, credentials) { session ->
            val env = LinkedHashMap<String, Any?>()
            env.putAll(credentials)
            env.putAll(session.outputs)
            runPrepareSteps(pack, pack.prepare, env, session.jar)
            runPrepareSteps(pack, spec.prepare, env, session.jar)

            val pagination = spec.pagination
            val rawRows = mutableListOf<Pair<Any?, Map<String, Any?>>>()

            val seenPages = HashSet<List<*>>()
            var expectedTotal: Long? = null
            for (page in 1..(pagination?.maxPages ?: 1)) {
                val pageEnv = LinkedHashMap(env)
                if (pagination != null) {
                    pageEnv["page"] = page.toLong()
                    pageEnv["pageSize"] = pagination.size.toLong()
                }
                val outcome = executeRequest(pack, spec.request, pageEnv, session.jar)
                checkSessionExpired(pack, pageEnv, outcome)
                val bodyEnv = envWithResponse(pageEnv, outcome)
                requireCheck(pack, spec.check, spec.message, spec.errorText?.resolve(), bodyEnv, "查询失败")
                val pageRows = requireRows(pack, spec.rows, bodyEnv)
                if (pageRows.isEmpty() && expectedTotal != null) throw IOException("查询结果不完整，请稍后重试")
                if (pagination != null && pageRows.isNotEmpty() && !seenPages.add(pageRows)) {
                    throw IOException("查询返回重复页，未能取得完整记录")
                }
                pageRows.forEach { rawRows.add(it to bodyEnv) }
                if (pagination == null) break

                // Some packs compute the stopping total from the current semester/page.
                val total = pagination.total?.let { evalExpr(pack, it, bodyEnv) }
                if (total != null && total != "") {
                    val count = CampusExprEngine.toLong(total)
                    if (count > 0) expectedTotal = count
                }
                val complete = expectedTotal?.let { rawRows.size.toLong() >= it }
                    ?: (pageRows.size < pagination.size)
                if (complete) break
                if (pageRows.isEmpty() || page == pagination.maxPages) {
                    throw IOException("查询结果不完整，请稍后重试")
                }
            }

            rawRows.mapNotNull { (row, pageBodyEnv) ->
                val rowEnv = LinkedHashMap(pageBodyEnv)
                rowEnv["row"] = row
                val title = CampusExprEngine.toText(evalExpr(pack, spec.rowTitle, rowEnv)).trim()
                if (title.isEmpty()) return@mapNotNull null
                val details = mutableListOf<String>()
                val fields = LinkedHashMap<String, String>()
                for (column in spec.columns) {
                    val value = CampusExprEngine.toText(evalExpr(pack, column.expr, rowEnv)).trim()
                    if (value.isEmpty()) continue
                    if (column.key.isNotEmpty()) fields[column.key] = value
                    val label = column.label?.resolve().orEmpty().trim()
                    details.add(if (label.isNotEmpty()) "$label: $value" else value)
                }
                CampusRecord(title = title, details = details, fields = fields)
            }
        }
    }

    private suspend fun fetchOnceTimetable(
        pack: CampusPack,
        spec: CampusTimetableSpec,
        credentials: Map<String, String>,
        session: SessionHandle,
    ): CampusTimetableResult {
        val loginEnv = credentials + session.outputs
        fun request(overrides: Map<*, *>): MutableMap<String, Any?> {
            // A new candidate must not see a previous prepare step's outputs.
            val env = LinkedHashMap(loginEnv)
            for ((name, value) in overrides) {
                if (name !is String || name in loginEnv || pack.fields.any { it.key == name }) {
                    throw IOException("候选学期参数不能覆盖账号或登录信息")
                }
                env[name] = value
            }
            runPrepareSteps(pack, pack.prepare, env, session.jar)
            env["week"] = if (spec.probe) null else 1L
            val outcome = executeRequest(pack, spec.request, env, session.jar)
            checkSessionExpired(pack, env, outcome)
            val response = envWithResponse(env, outcome)
            requireCheck(pack, spec.check, spec.message, spec.errorText?.resolve(), response, "课表加载失败")
            return response
        }

        val response = request(emptyMap<String, Any?>())
        val first = parseOnceTimetable(pack, spec, response)
        val fallback = spec.fallback ?: return first
        if (first.courses.isNotEmpty() || first.skippedCount > 0) return first
        val candidates = evalExpr(pack, fallback.candidates, response) as? List<*>
            ?: throw IOException("候选学期列表格式错误")
        for (candidate in candidates.take(fallback.maxTries)) {
            val overrides = candidate as? Map<*, *> ?: throw IOException("候选学期参数格式错误")
            val result = parseOnceTimetable(pack, spec, request(overrides))
            if (result.courses.isNotEmpty() || result.skippedCount > 0) return result
        }
        return first
    }

    private fun parseOnceTimetable(
        pack: CampusPack,
        spec: CampusTimetableSpec,
        bodyEnv: Map<String, Any?>,
    ): CampusTimetableResult {
        val maxSections = CampusExprEngine.toLong(evalExpr(pack, spec.maxSections, bodyEnv)).coerceIn(1L, 30L).toInt()
        val term = CampusExprEngine.toText(evalExpr(pack, spec.term, bodyEnv)).trim()
        val startDate = spec.startDate?.let { CampusExprEngine.toText(evalExpr(pack, it, bodyEnv)).trim().ifBlank { null } }
        val timeSlots = parseTimeSlots(spec.timeSlots?.let { evalExpr(pack, it, bodyEnv) })

        val rowsEnv = bodyEnv + ("maxSections" to maxSections.toLong())
        val rows = requireRows(pack, requireNotNull(spec.rows), rowsEnv)
        val rowBase = rowsEnv - "week"
        val parsedCourses = mutableListOf<CampusTimetableCourse>()
        var skippedCount = 0
        for (row in rows) {
            val rowEnv = LinkedHashMap(rowBase)
            rowEnv["row"] = row
            val name = CampusExprEngine.toText(evalExpr(pack, spec.row.name, rowEnv)).trim()
            if (name.isEmpty()) {
                skippedCount++
                continue
            }
            val day = spec.row.day?.let { evalIntOrNull(pack, it, rowEnv) } ?: run {
                skippedCount++
                continue
            }
            if (day !in 1..7) {
                skippedCount++
                continue
            }
            val sections = parseSections(evalExpr(pack, spec.row.sections, rowEnv), maxSections) ?: run {
                skippedCount++
                continue
            }
            val weeksRaw = spec.row.weeks?.let { evalExpr(pack, it, rowEnv) } as? List<*> ?: run {
                skippedCount++
                continue
            }
            val weeks = weeksRaw.mapNotNull { runCatching { CampusExprEngine.toLong(it) }.getOrNull() }
                .filter { it > 0L }
                .map(::checkedWeekCount)
                .distinct()
                .sorted()
            if (weeks.isEmpty()) {
                skippedCount++
                continue
            }
            val (customStart, customEnd) = parseCourseClock(pack, spec.row, rowEnv)
            parsedCourses.add(
                CampusTimetableCourse(
                    name = name,
                    code = CampusExprEngine.toText(evalExpr(pack, spec.row.code, rowEnv)).trim(),
                    group = CampusExprEngine.toText(evalExpr(pack, spec.row.group, rowEnv)).trim(),
                    teacher = CampusExprEngine.toText(evalExpr(pack, spec.row.teacher, rowEnv)).trim(),
                    room = CampusExprEngine.toText(evalExpr(pack, spec.row.room, rowEnv)).trim(),
                    weekday = day,
                    startSection = sections.first,
                    endSection = sections.second,
                    weeks = weeks,
                    note = CampusExprEngine.toText(evalExpr(pack, spec.row.note, rowEnv)).trim(),
                    startTime = customStart,
                    endTime = customEnd,
                )
            )
        }
        val merged = mergeCourses(parsedCourses, spec.mergeAdjacent)
        val totalWeeks = spec.totalWeeks?.let { evalExpr(pack, it, bodyEnv) }
            ?.let { checkedWeekCount(CampusExprEngine.toLong(it)) }
            ?: merged.maxOfOrNull { it.weeks.last() } ?: 20
        return CampusTimetableResult(term, totalWeeks, startDate, timeSlots, merged, skippedCount = skippedCount)
    }

    private suspend fun fetchWeeklyTimetable(
        pack: CampusPack,
        spec: CampusTimetableSpec,
        credentials: Map<String, String>,
        session: SessionHandle,
    ): CampusTimetableResult {
        val baseEnv = LinkedHashMap<String, Any?>()
        baseEnv.putAll(credentials)
        baseEnv.putAll(session.outputs)
        runPrepareSteps(pack, pack.prepare, baseEnv, session.jar)

        val probeEnv = LinkedHashMap(baseEnv)
        probeEnv["week"] = if (spec.probe) null else 1L
        val probeOutcome = executeRequest(pack, spec.request, probeEnv, session.jar)
        checkSessionExpired(pack, probeEnv, probeOutcome)
        val probeBodyEnv = envWithResponse(probeEnv, probeOutcome)
        requireCheck(pack, spec.check, spec.message, spec.errorText?.resolve(), probeBodyEnv, "课表加载失败")

        val totalExpr = spec.totalWeeks ?: throw IOException("缺少周次信息")
        val totalWeeks = requireWeekCount(pack, totalExpr, probeBodyEnv)
        val maxSections = CampusExprEngine.toLong(evalExpr(pack, spec.maxSections, probeBodyEnv)).coerceIn(1L, 30L).toInt()
        val term = CampusExprEngine.toText(evalExpr(pack, spec.term, probeBodyEnv)).trim()
        val startDate = spec.startDate?.let { CampusExprEngine.toText(evalExpr(pack, it, probeBodyEnv)).trim().ifBlank { null } }
        val timeSlots = parseTimeSlots(spec.timeSlots?.let { evalExpr(pack, it, probeBodyEnv) })

        val semaphore = Semaphore(maxWeeklyConcurrency.coerceIn(1, 6))
        val skippedCount = AtomicInteger(0)
        val weeklyCourses = coroutineScope {
            (1..totalWeeks).map { week ->
                async {
                    semaphore.withPermit {
                        val weekEnv = LinkedHashMap(baseEnv)
                        weekEnv["week"] = week.toLong()
                        val bodyEnv = if (!spec.probe && week == 1) {
                            envWithResponse(weekEnv, probeOutcome)
                        } else {
                            val outcome = executeRequest(pack, spec.request, weekEnv, session.jar)
                            checkSessionExpired(pack, weekEnv, outcome)
                            envWithResponse(weekEnv, outcome).also {
                                requireCheck(pack, spec.check, spec.message, spec.errorText?.resolve(), it, "课表加载失败")
                            }
                        }
                        bodyEnv["maxSections"] = maxSections.toLong()
                        val echoed = spec.weekNumber?.let { CampusExprEngine.toLong(evalExpr(pack, it, bodyEnv)) }
                        if ((echoed != null && echoed != week.toLong()) ||
                            requireWeekCount(pack, totalExpr, bodyEnv) != totalWeeks ||
                            CampusExprEngine.toText(evalExpr(pack, spec.term, bodyEnv)).trim() != term
                        ) throw IOException("第 ${week} 周课表数据不一致，请稍后重试")
                        extractWeekCourses(pack, spec, bodyEnv, week, maxSections, skippedCount)
                    }
                }
            }.awaitAll().flatten()
        }
        return CampusTimetableResult(
            term,
            totalWeeks,
            startDate,
            timeSlots,
            mergeCourses(weeklyCourses, spec.mergeAdjacent),
            skippedCount = skippedCount.get(),
        )
    }

    private fun requireWeekCount(pack: CampusPack, expr: CampusExpr, env: Map<String, Any?>): Int =
        checkedWeekCount(CampusExprEngine.toLong(evalExpr(pack, expr, env)))

    private fun checkedWeekCount(weeks: Long): Int {
        if (weeks !in 1L..30L) throw IOException("周次信息异常")
        return weeks.toInt()
    }

    private fun requireRows(
        pack: CampusPack,
        expr: CampusExpr,
        env: Map<String, Any?>,
        weekly: Boolean = false,
    ): List<*> {
        val rows = evalExpr(pack, expr, env)
        // A JSON null response is the documented empty-week representation for some schools.
        if (weekly && env["body"] == null && rows == null) return emptyList<Any?>()
        return rows as? List<*> ?: throw IOException("教务系统未返回有效的数据列表")
    }

    private fun extractWeekCourses(
        pack: CampusPack,
        spec: CampusTimetableSpec,
        bodyEnv: Map<String, Any?>,
        week: Int,
        maxSections: Int,
        skippedCount: AtomicInteger,
    ): List<CampusTimetableCourse> {
        val out = mutableListOf<CampusTimetableCourse>()
        if (spec.rows != null) {
            val rows = requireRows(pack, spec.rows, bodyEnv, weekly = true)
            for (row in rows) {
                val rowEnv = LinkedHashMap(bodyEnv)
                rowEnv["row"] = row
                rowEnv["maxSections"] = maxSections.toLong()
                val day = spec.row.day?.let { evalIntOrNull(pack, it, rowEnv) } ?: run {
                    skippedCount.incrementAndGet()
                    continue
                }
                if (day !in 1..7) {
                    skippedCount.incrementAndGet()
                    continue
                }
                mapCourseRow(pack, spec, rowEnv, day, week, maxSections, skippedCount)?.let(out::add)
            }
        } else {
            val bodyMap = bodyEnv["body"] as? Map<*, *> ?: throw IOException("按天课表格式错误")
            spec.days.forEachIndexed { idx, key ->
                if (key !in bodyMap) return@forEachIndexed
                val day = idx + 1
                val bucket = bodyMap[key]
                val items = when (bucket) {
                    is List<*> -> bucket
                    is Map<*, *> -> bucket.values.toList()
                    else -> throw IOException("按天课表列表格式错误")
                }
                for (row in items) {
                    val rowEnv = LinkedHashMap(bodyEnv)
                    rowEnv["row"] = row
                    rowEnv["maxSections"] = maxSections.toLong()
                    mapCourseRow(pack, spec, rowEnv, day, week, maxSections, skippedCount)?.let(out::add)
                }
            }
        }
        return out
    }

    private fun mapCourseRow(
        pack: CampusPack,
        spec: CampusTimetableSpec,
        rowEnv: Map<String, Any?>,
        day: Int,
        week: Int,
        maxSections: Int,
        skippedCount: AtomicInteger,
    ): CampusTimetableCourse? {
        val name = CampusExprEngine.toText(evalExpr(pack, spec.row.name, rowEnv)).trim()
        if (name.isEmpty()) {
            skippedCount.incrementAndGet()
            return null
        }
        val sections = parseSections(evalExpr(pack, spec.row.sections, rowEnv), maxSections) ?: run {
            skippedCount.incrementAndGet()
            return null
        }
        val (customStart, customEnd) = parseCourseClock(pack, spec.row, rowEnv)
        return CampusTimetableCourse(
            name = name,
            code = CampusExprEngine.toText(evalExpr(pack, spec.row.code, rowEnv)).trim(),
            group = CampusExprEngine.toText(evalExpr(pack, spec.row.group, rowEnv)).trim(),
            teacher = CampusExprEngine.toText(evalExpr(pack, spec.row.teacher, rowEnv)).trim(),
            room = CampusExprEngine.toText(evalExpr(pack, spec.row.room, rowEnv)).trim(),
            weekday = day,
            startSection = sections.first,
            endSection = sections.second,
            weeks = listOf(week),
            note = CampusExprEngine.toText(evalExpr(pack, spec.row.note, rowEnv)).trim(),
            startTime = customStart,
            endTime = customEnd,
        )
    }

    private suspend fun <T> withSessionRetry(
        pack: CampusPack,
        credentials: Map<String, String>,
        block: suspend (SessionHandle) -> T,
    ): T {
        val first = acquireSession(pack, credentials, forceFresh = false)
        return try {
            block(first)
        } catch (expired: CampusSessionExpiredException) {
            if (pack.login == null) throw expired
            // A concurrent request may already have replaced the expired session.
            sessionCache.invalidate(first.key, first.cached)
            val refreshed = acquireSession(pack, credentials, forceFresh = false)
            block(refreshed)
        }
    }

    private suspend fun acquireSession(
        pack: CampusPack,
        credentials: Map<String, String>,
        forceFresh: Boolean,
    ): SessionHandle {
        val key = sessionKey(pack, credentials)
        val login = pack.login ?: return SessionHandle(key, CampusCookieJar(), emptyMap())
        return sessionCache.mutexFor(key).withLock {
            if (!forceFresh) {
                sessionCache.getValid(key)?.let { cached ->
                    return@withLock SessionHandle(key, CampusCookieJar().apply { restore(cached.cookies) }, cached.outputs, cached)
                }
            }
            var lastError = login.errorText?.resolve().orEmpty().ifBlank { "登录失败，请检查账号或密码" }
            for (attempt in 1..login.attempts) {
                val jar = CampusCookieJar()
                val env = LinkedHashMap<String, Any?>()
                env.putAll(credentials)
                var lastBodyEnv: Map<String, Any?> = env
                var failedStep = false
                var stopImmediately = false
                try {
                    for (step in login.steps) {
                        val outcome = executeRequest(pack, step.request, env, jar, checkAuth = false)
                        val bodyEnv = envWithResponse(env, outcome)
                        lastBodyEnv = bodyEnv
                        if (step.check != null && !CampusExprEngine.truthy(evalExpr(pack, step.check, bodyEnv))) {
                            val msg = step.message?.let { CampusExprEngine.toText(evalExpr(pack, it, bodyEnv)).trim() }.orEmpty()
                            lastError = msg.ifBlank { step.errorText?.resolve().orEmpty().ifBlank { lastError } }
                            failedStep = true
                            break
                        }
                        applyOutputs(pack, step, env, bodyEnv)
                    }
                    if (!failedStep && CampusExprEngine.truthy(evalExpr(pack, login.success, lastBodyEnv))) {
                        val outputs = login.steps.flatMap { it.outputs }.associate { (name, _) -> name to env[name] }
                        val cached = sessionCache.put(key, jar.snapshot(), outputs, login.sessionTtlMinutes)
                        return@withLock SessionHandle(key, jar, outputs, cached)
                    }
                    val failureMsg = login.message?.let {
                        runCatching { CampusExprEngine.toText(evalExpr(pack, it, lastBodyEnv)).trim() }.getOrNull()
                    }.orEmpty()
                    if (failureMsg.isNotEmpty()) lastError = failureMsg
                    stopImmediately = login.stop?.let {
                        runCatching { CampusExprEngine.truthy(evalExpr(pack, it, lastBodyEnv)) }.getOrDefault(false)
                    } ?: false
                    if (stopImmediately) throw IOException(lastError)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (e: IOException) {
                    if (stopImmediately || attempt >= login.attempts) throw e
                    lastError = e.message ?: lastError
                }
            }
            throw IOException(lastError)
        }
    }

    private fun runPrepareSteps(
        pack: CampusPack,
        steps: List<CampusPrepareStep>,
        env: MutableMap<String, Any?>,
        jar: CampusCookieJar,
    ) {
        for (step in steps) {
            val outcome = executeRequest(pack, step.request, env, jar)
            checkSessionExpired(pack, env, outcome)
            val bodyEnv = envWithResponse(env, outcome)
            requireCheck(pack, step.check, step.message, step.errorText?.resolve(), bodyEnv, "准备步骤失败")
            applyOutputs(pack, step, env, bodyEnv)
        }
    }

    // Outputs are ordered. Later expressions in the same response may depend on earlier ones.
    private fun applyOutputs(
        pack: CampusPack,
        step: CampusPrepareStep,
        env: MutableMap<String, Any?>,
        response: MutableMap<String, Any?>,
    ) {
        for ((name, expr) in step.outputs) {
            val value = evalExpr(pack, expr, response)
            response[name] = value
            env[name] = value
        }
    }

    private fun executeRequest(
        pack: CampusPack,
        spec: CampusRequestSpec,
        baseEnv: Map<String, Any?>,
        jar: CampusCookieJar,
        checkAuth: Boolean = true,
    ): RequestOutcome {
        val env = LinkedHashMap(baseEnv)
        env["cookies"] = ""
        for ((key, expr) in spec.vars) {
            env[key] = evalExpr(pack, expr, env)
        }
        var url = CampusExprEngine.toText(evalExpr(pack, spec.url, env)).trim()
        require(url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)) {
            "请求地址必须是 HTTP/HTTPS"
        }
        env["cookies"] = jar.headerFor(url)

        val headers = spec.headers.map { (name, expr) ->
            name to CampusExprEngine.toText(evalExpr(pack, expr, env))
        }.toMutableList()

        val charsetName = spec.charset.ifBlank { "utf-8" }
        var bodyBytes: ByteArray? = null
        var contentType: String? = null

        if (spec.method == "GET") {
            if (spec.body.isNotEmpty()) {
                val query = spec.body.joinToString("&") { (k, expr) ->
                    "${CampusExprEngine.urlEncode(k, charsetName)}=${CampusExprEngine.urlEncode(CampusExprEngine.toText(evalExpr(pack, expr, env)), charsetName)}"
                }
                url += if ('?' in url) "&$query" else "?$query"
            }
        } else {
            contentType = spec.contentType
            bodyBytes = when {
                spec.bodyJson != null -> {
                    val value = evalExpr(pack, spec.bodyJson, env)
                    CampusHttpClient.valueToJsonString(value).toByteArray(Charsets.UTF_8)
                }
                spec.contentType.contains("json", ignoreCase = true) -> {
                    val map = LinkedHashMap<String, String>()
                    for ((k, expr) in spec.body) {
                        map[k] = CampusExprEngine.toText(evalExpr(pack, expr, env))
                    }
                    CampusHttpClient.valueToJsonString(map).toByteArray(Charsets.UTF_8)
                }
                else -> {
                    val form = spec.body.joinToString("&") { (k, expr) ->
                        "${CampusExprEngine.urlEncode(k, charsetName)}=${CampusExprEngine.urlEncode(CampusExprEngine.toText(evalExpr(pack, expr, env)), charsetName)}"
                    }
                    form.toByteArray(Charsets.UTF_8)
                }
            }
        }

        val result = try {
            httpClient.execute(
                method = spec.method,
                url = url,
                headers = headers,
                bodyBytes = bodyBytes,
                contentType = contentType,
                cookieJar = jar,
                manualRedirect = spec.manualRedirect,
                acceptHttpError = spec.acceptHttpError,
            )
        } catch (e: CampusHttpException) {
            if (checkAuth && pack.login != null && e.status == 401) {
                throw CampusSessionExpiredException("登录已失效")
            }
            throw e
        }
        val charset = CampusHttpClient.resolveCharset(spec.charset, result.contentType, result.bytes)
        val bodyValue = if (spec.binary) result.bytes else CampusHttpClient.decodeBodyAsValue(result.bytes, spec.raw, charset)
        val rawText = if (spec.binary) "" else result.bytes.toString(charset)
        return RequestOutcome(result, bodyValue, rawText)
    }

    private fun checkSessionExpired(pack: CampusPack, baseEnv: Map<String, Any?>, outcome: RequestOutcome) {
        val login = pack.login ?: return
        if (outcome.result.status == 401) throw CampusSessionExpiredException("登录已失效")
        val expiredExpr = login.sessionExpired ?: return
        val checkEnv = LinkedHashMap(baseEnv)
        checkEnv["httpStatus"] = outcome.result.status.toLong()
        checkEnv["finalUrl"] = outcome.result.finalUrl
        checkEnv["body"] = outcome.rawText
        if (runCatching { CampusExprEngine.truthy(evalExpr(pack, expiredExpr, checkEnv)) }.getOrDefault(false)) {
            throw CampusSessionExpiredException("登录已失效")
        }
    }

    private fun requireCheck(
        pack: CampusPack,
        check: CampusExpr?,
        message: CampusExpr?,
        errorFallback: String?,
        bodyEnv: Map<String, Any?>,
        defaultMessage: String,
    ) {
        if (check == null) return
        if (CampusExprEngine.truthy(evalExpr(pack, check, bodyEnv))) return
        val extracted = message?.let {
            runCatching { CampusExprEngine.toText(evalExpr(pack, it, bodyEnv)).trim() }.getOrNull()
        }.orEmpty()
        throw IOException(extracted.ifBlank { errorFallback.orEmpty().ifBlank { defaultMessage } })
    }

    private fun envWithResponse(baseEnv: Map<String, Any?>, outcome: RequestOutcome): MutableMap<String, Any?> =
        LinkedHashMap(baseEnv).apply {
            this["body"] = outcome.bodyValue
            this["finalUrl"] = outcome.result.finalUrl
            this["httpStatus"] = outcome.result.status.toLong()
        }

    private fun evalExpr(pack: CampusPack, expr: CampusExpr, env: Map<String, Any?>): Any? =
        CampusExprEngine(
            defs = pack.defs,
            captchaModels = pack.captchaModels.keys,
            captchaHandler = captchaHandler ?: { image, modelName ->
                CampusCaptchaEngine.solve(pack, image, modelName)
            },
            todayProvider = todayProvider,
        ).eval(expr, env)

    private fun evalIntOrNull(pack: CampusPack, expr: CampusExpr, env: Map<String, Any?>): Int? =
        runCatching { CampusExprEngine.toLong(evalExpr(pack, expr, env)).toInt() }.getOrNull()

    private fun parseSections(raw: Any?, maxSections: Int): Pair<Int, Int>? {
        val list = raw as? List<*> ?: return null
        if (list.size < 2) return null
        val start = runCatching { CampusExprEngine.toLong(list[0]).toInt() }.getOrNull() ?: return null
        val end = runCatching { CampusExprEngine.toLong(list[1]).toInt() }.getOrNull() ?: return null
        if (start < 1 || end < start || end > maxSections) return null
        return start to end
    }

    private fun parseCourseClock(
        pack: CampusPack,
        row: com.xiaomanjun.sleepdownschedule.domain.campus.CampusTimetableRowSpec,
        rowEnv: Map<String, Any?>,
    ): Pair<String?, String?> {
        val startExpr = row.startTime ?: return null to null
        val endExpr = row.endTime ?: return null to null
        val start = normalizeHm(CampusExprEngine.toText(evalExpr(pack, startExpr, rowEnv))) ?: return null to null
        val end = normalizeHm(CampusExprEngine.toText(evalExpr(pack, endExpr, rowEnv))) ?: return null to null
        return if (hmToMinutes(end) > hmToMinutes(start)) start to end else null to null
    }

    private fun normalizeHm(raw: String): String? {
        val m = HmRegex.matchEntire(raw.trim()) ?: return null
        return "${m.groupValues[1].padStart(2, '0')}:${m.groupValues[2]}"
    }

    private fun hmToMinutes(hm: String): Int {
        val parts = hm.split(':')
        return parts[0].toInt() * 60 + parts[1].toInt()
    }

    private fun parseTimeSlots(raw: Any?): List<CampusTimeSlot> {
        val list = raw as? List<*> ?: return emptyList()
        return list.mapIndexedNotNull { index, item ->
            when (item) {
                is String -> {
                    val parts = item.split('-').map { it.trim() }
                    if (parts.size != 2) return@mapIndexedNotNull null
                    val start = normalizeHm(parts[0]) ?: return@mapIndexedNotNull null
                    val end = normalizeHm(parts[1]) ?: return@mapIndexedNotNull null
                    if (hmToMinutes(end) <= hmToMinutes(start)) null else CampusTimeSlot(index + 1, start, end)
                }
                is Map<*, *> -> {
                    val number = item["number"]?.let { runCatching { CampusExprEngine.toLong(it).toInt() }.getOrNull() }
                        ?: (index + 1)
                    val start = normalizeHm(CampusExprEngine.toText(item["start"] ?: item["startTime"])) ?: return@mapIndexedNotNull null
                    val end = normalizeHm(CampusExprEngine.toText(item["end"] ?: item["endTime"])) ?: return@mapIndexedNotNull null
                    if (hmToMinutes(end) <= hmToMinutes(start)) null else CampusTimeSlot(number, start, end)
                }
                else -> null
            }
        }
    }

    private fun mergeCourses(raw: List<CampusTimetableCourse>, mergeAdjacent: Boolean): List<CampusTimetableCourse> {
        val grouped = LinkedHashMap<String, MutableSet<Int>>()
        val prototypes = LinkedHashMap<String, CampusTimetableCourse>()
        for (course in raw) {
            val key = listOf(
                course.name, course.code, course.group, course.teacher, course.room,
                course.weekday, course.startSection, course.endSection, course.note,
                course.startTime.orEmpty(), course.endTime.orEmpty(),
            ).joinToString("|")
            grouped.getOrPut(key) { linkedSetOf() }.addAll(course.weeks)
            prototypes.putIfAbsent(key, course)
        }
        val combined = prototypes.map { (key, proto) ->
            proto.copy(weeks = grouped.getValue(key).sorted())
        }
        if (!mergeAdjacent) return combined
        val bySlot = combined.groupBy {
            listOf(
                it.name, it.code, it.group, it.teacher, it.room, it.weekday, it.weeks.joinToString(","), it.note,
                it.startTime.orEmpty(), it.endTime.orEmpty(),
            ).joinToString("|")
        }
        return bySlot.values.flatMap { list ->
            val sorted = list.sortedWith(compareBy({ it.startSection }, { it.endSection }))
            val merged = mutableListOf<CampusTimetableCourse>()
            for (item in sorted) {
                val prev = merged.lastOrNull()
                if (prev != null &&
                    prev.startTime == null && item.startTime == null &&
                    item.startSection <= prev.endSection + 1
                ) {
                    merged[merged.lastIndex] = prev.copy(endSection = maxOf(prev.endSection, item.endSection))
                } else {
                    merged.add(item)
                }
            }
            merged
        }
    }

    companion object {
        private val HmRegex = Regex("^([01]?\\d|2[0-3]):([0-5]\\d)$")
    }

    private fun sessionKey(pack: CampusPack, credentials: Map<String, String>): String {
        val canonical = CampusHttpClient.valueToJsonString(credentials.toSortedMap())
        return "${pack.id}:${pack.version}:${CampusCrypto.md5Hex(canonical.toByteArray(Charsets.UTF_8))}"
    }
}
