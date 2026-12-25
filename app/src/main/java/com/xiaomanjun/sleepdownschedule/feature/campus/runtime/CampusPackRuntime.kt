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
import java.util.Locale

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
                    capability.totalWeeks?.let { requireWeekCount(pack, it, response) }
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
            val rawRows = mutableListOf<Any?>()
            var lastBodyEnv: Map<String, Any?> = env

            if (pagination == null) {
                val outcome = executeRequest(pack, spec.request, env, session.jar)
                checkSessionExpired(pack, env, outcome)
                val bodyEnv = envWithResponse(env, outcome)
                lastBodyEnv = bodyEnv
                requireCheck(pack, spec.check, spec.message, spec.errorText?.resolve(), bodyEnv, "查询失败")
                val rows = evalExpr(pack, spec.rows, bodyEnv) as? List<*> ?: emptyList<Any?>()
                rawRows.addAll(rows)
            } else {
                var page = 1
                var expectedTotal: Long? = null
                while (page <= pagination.maxPages) {
                    val pageEnv = LinkedHashMap(env)
                    pageEnv["page"] = page.toLong()
                    pageEnv["pageSize"] = pagination.size.toLong()
                    val outcome = executeRequest(pack, spec.request, pageEnv, session.jar)
                    checkSessionExpired(pack, pageEnv, outcome)
                    val bodyEnv = envWithResponse(pageEnv, outcome)
                    lastBodyEnv = bodyEnv
                    requireCheck(pack, spec.check, spec.message, spec.errorText?.resolve(), bodyEnv, "查询失败")
                    val pageRows = evalExpr(pack, spec.rows, bodyEnv) as? List<*> ?: emptyList<Any?>()
                    rawRows.addAll(pageRows)
                    if (pagination.total != null && expectedTotal == null) {
                        expectedTotal = runCatching {
                            CampusExprEngine.toLong(evalExpr(pack, pagination.total, bodyEnv))
                        }.getOrNull()
                    }
                    if (pageRows.isEmpty()) break
                    if (expectedTotal != null && rawRows.size.toLong() >= expectedTotal) break
                    if (expectedTotal == null && pageRows.size < pagination.size) break
                    page++
                }
            }

            rawRows.mapNotNull { row ->
                val rowEnv = LinkedHashMap(lastBodyEnv)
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
        val baseEnv = LinkedHashMap<String, Any?>()
        baseEnv.putAll(credentials)
        baseEnv.putAll(session.outputs)
        runPrepareSteps(pack, pack.prepare, baseEnv, session.jar)

        val firstAttempt = runOnceAttempt(pack, spec, baseEnv, session.jar)
        if (firstAttempt.courses.isNotEmpty() || spec.fallback == null) return firstAttempt

        val rawCandidates = evalExpr(pack, spec.fallback.candidates, baseEnv) as? List<*> ?: return firstAttempt
        val candidates = rawCandidates.filterIsInstance<Map<*, *>>().take(spec.fallback.maxTries)
        for (override in candidates) {
            val candidateEnv = LinkedHashMap<String, Any?>()
            candidateEnv.putAll(credentials)
            candidateEnv.putAll(session.outputs)
            override.forEach { (k, v) -> candidateEnv[CampusExprEngine.toText(k)] = v }
            try {
                runPrepareSteps(pack, pack.prepare, candidateEnv, session.jar)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (expired: CampusSessionExpiredException) {
                throw expired
            } catch (_: Throwable) {
                continue
            }
            val result = try {
                runOnceAttempt(pack, spec, candidateEnv, session.jar)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (expired: CampusSessionExpiredException) {
                throw expired
            } catch (_: Throwable) {
                null
            }
            if (result != null && result.courses.isNotEmpty()) return result
        }
        return firstAttempt
    }

    private fun runOnceAttempt(
        pack: CampusPack,
        spec: CampusTimetableSpec,
        env: Map<String, Any?>,
        jar: CampusCookieJar,
    ): CampusTimetableResult {
        val outcome = executeRequest(pack, spec.request, env, jar)
        checkSessionExpired(pack, env, outcome)
        val bodyEnv = envWithResponse(env, outcome)
        requireCheck(pack, spec.check, spec.message, spec.errorText?.resolve(), bodyEnv, "课表加载失败")
        val maxSections = evalInt(pack, spec.maxSections, bodyEnv, 14).coerceIn(1, 30)
        val term = CampusExprEngine.toText(evalExpr(pack, spec.term, bodyEnv)).trim()
        val startDate = spec.startDate?.let { CampusExprEngine.toText(evalExpr(pack, it, bodyEnv)).trim().ifBlank { null } }
        val timeSlots = parseTimeSlots(spec.timeSlots?.let { evalExpr(pack, it, bodyEnv) })

        val rows = spec.rows?.let { evalExpr(pack, it, bodyEnv) as? List<*> }.orEmpty()
        val parsedCourses = mutableListOf<CampusTimetableCourse>()
        for (row in rows) {
            val rowEnv = LinkedHashMap(bodyEnv)
            rowEnv["row"] = row
            rowEnv["maxSections"] = maxSections.toLong()
            val name = CampusExprEngine.toText(evalExpr(pack, spec.row.name, rowEnv)).trim()
            if (name.isEmpty()) continue
            val day = spec.row.day?.let { evalIntOrNull(pack, it, rowEnv) } ?: continue
            if (day !in 1..7) continue
            val sections = parseSections(evalExpr(pack, spec.row.sections, rowEnv), maxSections) ?: continue
            val weeksRaw = spec.row.weeks?.let { evalExpr(pack, it, rowEnv) } as? List<*> ?: continue
            val weeks = weeksRaw.mapNotNull { runCatching { CampusExprEngine.toLong(it).toInt() }.getOrNull() }
                .filter { it >= 1 }
                .distinct()
                .sorted()
            if (weeks.isEmpty()) continue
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
                )
            )
        }
        val merged = mergeCourses(parsedCourses, spec.mergeAdjacent)
        val totalWeeks = spec.totalWeeks?.let { evalIntOrNull(pack, it, bodyEnv) }
            ?.coerceIn(1, 60)
            ?: (merged.flatMap { it.weeks }.maxOrNull() ?: 20).coerceIn(1, 60)
        return CampusTimetableResult(term, totalWeeks, startDate, timeSlots, merged)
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
        baseEnv["maxSections"] = maxSections.toLong()
        val term = CampusExprEngine.toText(evalExpr(pack, spec.term, probeBodyEnv)).trim()
        val startDate = spec.startDate?.let { CampusExprEngine.toText(evalExpr(pack, it, probeBodyEnv)).trim().ifBlank { null } }
        val timeSlots = parseTimeSlots(spec.timeSlots?.let { evalExpr(pack, it, probeBodyEnv) })

        val semaphore = Semaphore(maxWeeklyConcurrency.coerceIn(1, 6))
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
                            envWithResponse(weekEnv, outcome)
                        }
                        requireCheck(pack, spec.check, spec.message, spec.errorText?.resolve(), bodyEnv, "课表加载失败")
                        val echoed = spec.weekNumber?.let { CampusExprEngine.toLong(evalExpr(pack, it, bodyEnv)) }
                        if ((echoed != null && echoed != week.toLong()) ||
                            requireWeekCount(pack, totalExpr, bodyEnv) != totalWeeks ||
                            CampusExprEngine.toText(evalExpr(pack, spec.term, bodyEnv)).trim() != term
                        ) throw IOException("第 ${week} 周课表数据不一致，请稍后重试")
                        extractWeekCourses(pack, spec, bodyEnv, week, maxSections)
                    }
                }
            }.awaitAll().flatten()
        }
        return CampusTimetableResult(term, totalWeeks, startDate, timeSlots, mergeCourses(weeklyCourses, spec.mergeAdjacent))
    }

    private fun requireWeekCount(pack: CampusPack, expr: CampusExpr, env: Map<String, Any?>): Int {
        val weeks = CampusExprEngine.toLong(evalExpr(pack, expr, env))
        if (weeks !in 1L..60L) throw IOException("周次信息异常")
        return weeks.toInt()
    }

    private fun extractWeekCourses(
        pack: CampusPack,
        spec: CampusTimetableSpec,
        bodyEnv: Map<String, Any?>,
        week: Int,
        maxSections: Int,
    ): List<CampusTimetableCourse> {
        val out = mutableListOf<CampusTimetableCourse>()
        if (spec.rows != null) {
            val rows = evalExpr(pack, spec.rows, bodyEnv) as? List<*> ?: return emptyList()
            for (row in rows) {
                val rowEnv = LinkedHashMap(bodyEnv)
                rowEnv["row"] = row
                rowEnv["maxSections"] = maxSections.toLong()
                val day = spec.row.day?.let { evalIntOrNull(pack, it, rowEnv) } ?: continue
                if (day !in 1..7) continue
                mapCourseRow(pack, spec, rowEnv, day, week, maxSections)?.let(out::add)
            }
        } else {
            val bodyMap = bodyEnv["body"] as? Map<*, *> ?: return emptyList()
            spec.days.forEachIndexed { idx, key ->
                val day = idx + 1
                val bucket = bodyMap[key] ?: return@forEachIndexed
                val items = when (bucket) {
                    is List<*> -> bucket
                    is Map<*, *> -> bucket.values.toList()
                    else -> emptyList()
                }
                for (row in items) {
                    val rowEnv = LinkedHashMap(bodyEnv)
                    rowEnv["row"] = row
                    rowEnv["maxSections"] = maxSections.toLong()
                    mapCourseRow(pack, spec, rowEnv, day, week, maxSections)?.let(out::add)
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
    ): CampusTimetableCourse? {
        val name = CampusExprEngine.toText(evalExpr(pack, spec.row.name, rowEnv)).trim()
        if (name.isEmpty()) return null
        val sections = parseSections(evalExpr(pack, spec.row.sections, rowEnv), maxSections) ?: return null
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
            sessionCache.invalidate(first.key)
            val refreshed = acquireSession(pack, credentials, forceFresh = true)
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
                    return@withLock SessionHandle(key, CampusCookieJar().apply { restore(cached.cookies) }, cached.outputs)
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
                        sessionCache.put(key, jar.snapshot(), outputs, login.sessionTtlMinutes)
                        return@withLock SessionHandle(key, jar, outputs)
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
            contentType = if (spec.bodyJson != null && !spec.contentType.contains("json", ignoreCase = true)) {
                "application/json;charset=UTF-8"
            } else spec.contentType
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
            captchaHandler = captchaHandler,
            todayProvider = todayProvider,
        ).eval(expr, env)

    private fun evalInt(pack: CampusPack, expr: CampusExpr, env: Map<String, Any?>, fallback: Int): Int =
        evalIntOrNull(pack, expr, env) ?: fallback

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

    private fun parseTimeSlots(raw: Any?): List<CampusTimeSlot> {
        val list = raw as? List<*> ?: return emptyList()
        val timeRe = Regex("^([01]?\\d|2[0-3]):([0-5]\\d)$")
        fun toMin(hm: String): Int? {
            val m = timeRe.matchEntire(hm.trim()) ?: return null
            return m.groupValues[1].toInt() * 60 + m.groupValues[2].toInt()
        }
        return list.mapIndexedNotNull { index, item ->
            when (item) {
                is String -> {
                    val parts = item.split('-').map { it.trim() }
                    if (parts.size != 2) return@mapIndexedNotNull null
                    val s = toMin(parts[0]) ?: return@mapIndexedNotNull null
                    val e = toMin(parts[1]) ?: return@mapIndexedNotNull null
                    if (e <= s) null else CampusTimeSlot(index + 1, parts[0], parts[1])
                }
                is Map<*, *> -> {
                    val number = item["number"]?.let { runCatching { CampusExprEngine.toLong(it).toInt() }.getOrNull() }
                        ?: (index + 1)
                    val start = CampusExprEngine.toText(item["start"] ?: item["startTime"]).trim()
                    val end = CampusExprEngine.toText(item["end"] ?: item["endTime"]).trim()
                    val s = toMin(start) ?: return@mapIndexedNotNull null
                    val e = toMin(end) ?: return@mapIndexedNotNull null
                    if (e <= s) null else CampusTimeSlot(number, start, end)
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
            ).joinToString("|")
            grouped.getOrPut(key) { linkedSetOf() }.addAll(course.weeks)
            prototypes.putIfAbsent(key, course)
        }
        val combined = prototypes.map { (key, proto) ->
            proto.copy(weeks = grouped.getValue(key).sorted())
        }
        if (!mergeAdjacent) return combined
        val bySlot = combined.groupBy {
            listOf(it.name, it.code, it.group, it.teacher, it.room, it.weekday, it.weeks.joinToString(","), it.note).joinToString("|")
        }
        return bySlot.values.flatMap { list ->
            val sorted = list.sortedWith(compareBy({ it.startSection }, { it.endSection }))
            val merged = mutableListOf<CampusTimetableCourse>()
            for (item in sorted) {
                val prev = merged.lastOrNull()
                if (prev != null && item.startSection <= prev.endSection + 1) {
                    merged[merged.lastIndex] = prev.copy(endSection = maxOf(prev.endSection, item.endSection))
                } else {
                    merged.add(item)
                }
            }
            merged
        }
    }

    private fun sessionKey(pack: CampusPack, credentials: Map<String, String>): String {
        val canonical = credentials.entries.sortedBy { it.key }.joinToString("\n") { "${it.key}=${it.value}" }
        return "${pack.id}:${CampusCrypto.md5Hex(canonical.toByteArray(Charsets.UTF_8))}"
    }
}
