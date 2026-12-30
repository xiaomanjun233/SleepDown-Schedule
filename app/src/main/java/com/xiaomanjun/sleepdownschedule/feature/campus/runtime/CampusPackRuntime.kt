package com.xiaomanjun.sleepdownschedule.feature.campus.runtime

import android.content.Context
import com.xiaomanjun.sleepdownschedule.data.campus.CampusCredentialStore
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusCrypto
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusExprNode
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusServiceQuery
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusFieldKind
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusQueryOption
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusQueryWidget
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
import com.xiaomanjun.sleepdownschedule.feature.campus.session.CampusCookieJar
import com.xiaomanjun.sleepdownschedule.feature.campus.session.CampusSessionCache
import com.xiaomanjun.sleepdownschedule.feature.campus.session.origin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.IOException
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicInteger

class CampusSessionExpiredException(message: String) : IOException(message)

internal data class ClassroomKey(val title: String, val campus: String, val building: String, val floor: String)

internal fun CampusRecord.classroomKey() = ClassroomKey(
    title.trim(), fields["campus"].orEmpty().trim(), fields["building"].orEmpty().trim(), fields["floor"].orEmpty().trim(),
)

data class CampusServiceFilters(
    val options: Map<String, List<CampusQueryOption>> = emptyMap(),
    val periods: List<CampusTimeSlot> = emptyList(),
    val failed: Set<String> = emptySet(),
)

/**
 * Pure-HTTP runtime executor for `campus-packs` v2.
 * Supports multi-step login with session caching/single-flight, automatic re-login on 401 or
 * `sessionExpired`, `once` + `fallback` semester retry, bounded parallel weekly fetching,
 * `mergeAdjacent` consolidation, and paginated `records`.
 */
class CampusPackRuntime(
    private val httpClient: CampusHttpClient = CampusHttpClient.shared,
    private val sessionCache: CampusSessionCache = CampusSessionCache.shared,
    private val captchaHandler: ((image: Any?, modelName: String) -> String)? = null,
    private val todayProvider: () -> LocalDate = { LocalDate.now() },
    private val maxWeeklyConcurrency: Int = 4,
    private val serviceSessions: CampusSessionCache =
        if (sessionCache === CampusSessionCache.shared) CampusSessionCache.sharedServices else CampusSessionCache(),
    private val storage: Context? = null,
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

    suspend fun testLogin(pack: CampusPack, credentials: Map<String, String>): Map<String, String> = withContext(Dispatchers.IO) {
        val session = acquireSession(pack, credentials, forceFresh = true)
        val env = LinkedHashMap<String, Any?>()
        env.putAll(credentials)
        env.putAll(session.outputs)
        if (pack.webLogin != null) {
            val first = pack.prepare.first()
            require(first.check != null)
            val outcome = executeRequest(pack, first.request, env, session.jar)
            requireCheck(pack, first.check, first.message, first.errorText?.resolve(), envWithResponse(env, outcome), "请登录教务系统后再验证")
            val verified = session.jar.headerFor(pack.webLogin.directory)
            require(verified.isNotBlank()) { "教务会话已失效，请重新登录" }
            return@withContext credentials + ("cookie" to verified)
        }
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
        credentials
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
    ): List<CampusRecord> = fetchRecords(pack, credentials, spec, query = null)

    private data class ServiceAccount(
        val schoolId: String,
        val pack: CampusPack,
        val credentials: Map<String, String>,
        val extra: Map<String, String>,
        val origins: Set<String>,
        val namespace: String?,
    )

    // Extra fields are supplied separately by the foreground form. An independent identity
    // never inherits school credentials, cookies, prepare outputs or captcha models.
    private fun serviceAccount(
        school: CampusPack,
        academic: Map<String, String>,
        service: CampusServiceQuery,
        input: Map<String, String>,
    ): ServiceAccount {
        require(service.packId == school.id)
        val profile = service.auth
        val fields = profile.fields.associate { field ->
            val value = input[field.key] ?: field.defaultValue
            require(!field.required || value.isNotBlank())
            field.key to if (field.kind == CampusFieldKind.SECRET) value else value.trim()
        }
        val independent = profile.independent
        val pack = independent ?: school
        val credentials = if (independent != null) fields else academic
        val origins = pack.fields.filter { it.kind == CampusFieldKind.URL }.mapNotNull { field ->
            (credentials[field.key] ?: field.defaultValue).trim().toHttpUrlOrNull()?.origin
        }.toMutableSet()
        if (independent != null && origins.isEmpty()) {
            val first = pack.login?.steps?.firstOrNull()?.request ?: pack.prepare.firstOrNull()?.request ?: service.records.request
            val literal = (first.url.root as? CampusExprNode.Literal)?.value as? String
            val url = requireNotNull(literal?.toHttpUrlOrNull())
            require(url.isHttps)
            origins += url.origin
        }
        require(origins.isNotEmpty())
        return ServiceAccount(
            school.id, pack, credentials, if (independent == null) fields else emptyMap(), origins,
            independent?.let { "${school.version}:${profile.name}" },
        )
    }

    suspend fun fetchServiceRecords(
        pack: CampusPack,
        credentials: Map<String, String>,
        service: CampusServiceQuery,
        values: Map<String, String>,
        profileFields: Map<String, String> = emptyMap(),
    ): List<CampusRecord> {
        val account = serviceAccount(pack, credentials, service, profileFields)
        return fetchRecords(account.pack, account.credentials, service.records, service.query(values), account)
    }

    suspend fun serviceFilters(
        school: CampusPack,
        academic: Map<String, String>,
        service: CampusServiceQuery,
        values: Map<String, String>,
        keys: Set<String>,
        profileFields: Map<String, String> = emptyMap(),
    ): CampusServiceFilters = withContext(Dispatchers.IO) {
        val account = serviceAccount(school, academic, service, profileFields)
        val (_, pack, credentials, extra, origins) = account
        withSessionRetry(pack, credentials, account) { session ->
            val env = LinkedHashMap<String, Any?>().apply { putAll(credentials); putAll(session.outputs) }
            runPrepareSteps(pack, pack.prepare, env, session.jar, origins.takeIf { account.namespace != null })
            env.putAll(extra)
            val options = mutableMapOf<String, List<CampusQueryOption>>()
            val failed = mutableSetOf<String>()
            var periods = emptyList<CampusTimeSlot>()
            for (field in service.parameters) {
                if (field.key !in keys) continue
                currentCoroutineContext().ensureActive()
                try {
                    if (field.widget == CampusQueryWidget.TIME) {
                        val slots = requireNotNull(pack.timetableCapability()?.timeSlots)
                        periods = parseTimeSlots(evalExpr(pack, slots, env))
                            .filter { it.number in 1..30 }.distinctBy { it.number }.sortedBy { it.number }
                        if (periods.isEmpty()) failed += field.key
                    }
                    val source = field.source ?: continue
                    val query = source.dependsOn.associateWith { values[it].orEmpty().trim() }
                    val requestEnv = env + ("query" to query)
                    val outcome = executeRequest(pack, source.request, requestEnv, session.jar, origins = origins)
                    checkSessionExpired(pack, requestEnv, outcome)
                    val response = envWithResponse(requestEnv, outcome)
                    requireCheck(pack, source.check, null, null, response, "无法获取筛选项")
                    val rows = requireRows(pack, source.rows, response)
                    require(rows.size <= CampusExprEngine.MAX_LIST_SIZE)
                    options[field.key] = rows.mapNotNull { row ->
                        val scope = response + ("row" to row)
                        val value = CampusExprEngine.toText(evalExpr(pack, source.value, scope)).trim()
                        val label = CampusExprEngine.toText(evalExpr(pack, source.label, scope)).trim()
                        if (value.isBlank() || label.isBlank()) null else CampusQueryOption(value, label)
                    }.distinctBy { it.value }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: CampusSessionExpiredException) {
                    throw e
                } catch (_: Exception) {
                    failed += field.key
                }
            }
            CampusServiceFilters(options, periods, failed)
        }
    }

    // Only a foreground room tap requests individual periods. Share the school's preparation
    // (including its calendar and authentication) across this bounded batch.
    internal suspend fun fetchClassroomDay(
        school: CampusPack,
        credentials: Map<String, String>,
        service: CampusServiceQuery,
        values: Map<String, String>,
        numbers: List<Int>,
        profileFields: Map<String, String> = emptyMap(),
    ): Map<Int, Set<ClassroomKey>> = withContext(Dispatchers.IO) {
        require(service.id == "classrooms")
        val time = service.parameters.single { it.widget == CampusQueryWidget.TIME }
        require(numbers.isNotEmpty() && numbers.all { it in 1..30 && it in time.bounds })
        val account = serviceAccount(school, credentials, service, profileFields)
        val pack = account.pack
        withSessionRetry(pack, account.credentials, account) { session ->
            val base = prepareRecords(pack, account.credentials, session, account)
            val slots = requireNotNull(pack.timetableCapability()?.timeSlots)
            val declared = parseTimeSlots(evalExpr(pack, slots, base)).map { it.number }.toSet()
            val completed = mutableMapOf<Int, Set<ClassroomKey>>()
            for (batch in numbers.distinct().filter { it in declared }.chunked(3)) {
                currentCoroutineContext().ensureActive()
                val outcomes = coroutineScope {
                    batch.map { number ->
                        async {
                            val query = service.query(values + (time.key to "$number-$number"))
                            try {
                                val rows = readRecords(pack, service.records, base, session.jar, account.origins, query)
                                number to rows.mapTo(mutableSetOf()) { it.classroomKey() }
                            } catch (error: CampusSessionExpiredException) {
                                throw error
                            } catch (error: IOException) {
                                if (error is CampusHttpException && error.status in listOf(401, 403, 429)) throw error
                                // Only a complete response can rule out a free room.
                                null
                            }
                        }
                    }.awaitAll()
                }
                for ((number, rooms) in outcomes.filterNotNull()) completed[number] = rooms
            }
            completed
        }
    }

    private fun prepareRecords(
        pack: CampusPack,
        credentials: Map<String, String>,
        session: SessionHandle,
        account: ServiceAccount?,
    ): Map<String, Any?> {
        val env = LinkedHashMap<String, Any?>()
        env.putAll(credentials)
        env.putAll(session.outputs)
        runPrepareSteps(pack, pack.prepare, env, session.jar, account?.origins?.takeIf { account.namespace != null })
        account?.let { env.putAll(it.extra) }
        return env
    }

    private suspend fun fetchRecords(
        pack: CampusPack,
        credentials: Map<String, String>,
        spec: CampusRecordsSpec,
        query: Map<String, String>?,
        account: ServiceAccount? = null,
    ): List<CampusRecord> = withContext(Dispatchers.IO) {
        withSessionRetry(pack, credentials, account) { session ->
            val base = prepareRecords(pack, credentials, session, account)
            readRecords(pack, spec, base, session.jar, account?.origins, query)
        }
    }

    private suspend fun readRecords(
        pack: CampusPack,
        spec: CampusRecordsSpec,
        base: Map<String, Any?>,
        jar: CampusCookieJar,
        origins: Set<String>?,
        query: Map<String, String>?,
    ): List<CampusRecord> {
        val env = LinkedHashMap(base)
        if (query != null) env["query"] = query
        runPrepareSteps(pack, spec.prepare, env, jar, origins)

        val pagination = spec.pagination
        val rawRows = mutableListOf<Pair<Any?, Map<String, Any?>>>()

        val seenPages = HashSet<List<*>>()
        var expectedTotal: Long? = null
        for (page in 1..(pagination?.maxPages ?: 1)) {
            currentCoroutineContext().ensureActive()
            val pageEnv = LinkedHashMap(env)
            if (pagination != null) {
                pageEnv["page"] = page.toLong()
                pageEnv["pageSize"] = pagination.size.toLong()
            }
            val outcome = executeRequest(pack, spec.request, pageEnv, jar, origins = origins)
            checkSessionExpired(pack, pageEnv, outcome)
            val bodyEnv = envWithResponse(pageEnv, outcome)
            requireCheck(pack, spec.check, spec.message, spec.errorText?.resolve(), bodyEnv, "查询失败")
            // Legacy room specs wrap even an empty array as a single candidate row.
            val emptyLegacyList = query != null && spec.id == "classrooms" && pack.capability(spec.id) == spec &&
                (outcome.bodyValue as? List<*>)?.isEmpty() == true
            val pageRows = if (emptyLegacyList) emptyList<Any?>() else requireRows(pack, spec.rows, bodyEnv)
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

        return rawRows.mapNotNull { (row, pageBodyEnv) ->
            val rowEnv = LinkedHashMap(pageBodyEnv)
            rowEnv["row"] = row
            val title = CampusExprEngine.toText(evalExpr(pack, spec.rowTitle, rowEnv)).trim()
            if ((query != null || spec.id == "exams") && title.isEmpty()) throw IOException("服务返回的记录缺少标题")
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
        account: ServiceAccount? = null,
        block: suspend (SessionHandle) -> T,
    ): T {
        if (pack.webLogin != null && storage != null) {
            return sessionCache.mutexFor("web:${pack.id}").withLock {
                val latest = CampusCredentialStore.load(storage, pack.id)
                if (!CampusCredentialStore.isConfigured(pack, latest) ||
                    !CampusCredentialStore.sameAccount(pack, credentials, latest)) {
                    throw CampusSessionExpiredException("学校账号已变化，请重新网页登录")
                }
                val scoped = acquireSession(pack, latest, forceFresh = false, account = account)
                val data = block(scoped)
                currentCoroutineContext().ensureActive()
                val renewed = scoped.jar.headerFor(pack.webLogin.directory)
                if (renewed.isBlank()) throw CampusSessionExpiredException("教务会话已失效，请重新网页登录")
                CampusCredentialStore.renewWeb(storage, pack, latest, renewed)
                data
            }
        }
        val first = acquireSession(pack, credentials, forceFresh = false, account = account)
        return try {
            block(first)
        } catch (expired: CampusSessionExpiredException) {
            if (pack.login == null) throw expired
            // A concurrent request may already have replaced the expired session.
            val cache = if (account?.namespace != null) serviceSessions else sessionCache
            cache.invalidate(first.key, first.cached)
            val refreshed = acquireSession(pack, credentials, forceFresh = false, account = account)
            block(refreshed)
        }
    }

    private suspend fun acquireSession(
        pack: CampusPack,
        credentials: Map<String, String>,
        forceFresh: Boolean,
        account: ServiceAccount? = null,
    ): SessionHandle {
        val isolated = account?.takeIf { it.namespace != null }
        val cache = if (isolated != null) serviceSessions else sessionCache
        val key = if (isolated != null) {
            "${isolated.schoolId}:${sessionKey(pack, credentials)}:${isolated.namespace}"
        } else {
            sessionKey(pack, credentials)
        }
        require(pack.webLogin != null || "#webBinding" !in credentials) { "认证方式已变更，请重新配置学校账号" }
        pack.webLogin?.let { web ->
            require(web.directory == credentials["baseUrl"]) { "登录目录已变更，请重新网页登录" }
            val jar = CampusCookieJar()
            jar.importWebSession(web.directory, credentials["cookie"].orEmpty())
            return SessionHandle(key, jar, emptyMap())
        }
        val login = pack.login ?: return SessionHandle(key, CampusCookieJar(), emptyMap())
        return cache.mutexFor(key).withLock {
            if (!forceFresh) {
                cache.getValid(key)?.let { cached ->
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
                        val outcome = executeRequest(pack, step.request, env, jar, checkAuth = false, origins = isolated?.origins)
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
                        val cached = cache.put(key, jar.snapshot(), outputs, login.sessionTtlMinutes)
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
        origins: Set<String>? = null,
    ) {
        for (step in steps) {
            val outcome = executeRequest(pack, step.request, env, jar, origins = origins)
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
        origins: Set<String>? = null,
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
        if (origins != null) {
            require(url.toHttpUrlOrNull()?.origin in origins) { "拓展服务地址与学校账号不匹配" }
        }
        if (pack.webLogin == null) env["cookies"] = jar.headerFor(url)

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
                webLogin = pack.webLogin,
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
        ).eval(expr, if (pack.webLogin == null) env else env - "cookie" - "cookies" - "#webBinding")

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

    private fun normalizeHm(raw: String): String? = CampusExprEngine.clockTime(raw)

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

    private fun sessionKey(pack: CampusPack, credentials: Map<String, String>): String {
        val canonical = CampusHttpClient.valueToJsonString(credentials.toSortedMap())
        return "${pack.id}:${pack.version}:${CampusCrypto.md5Hex(canonical.toByteArray(Charsets.UTF_8))}"
    }
}
