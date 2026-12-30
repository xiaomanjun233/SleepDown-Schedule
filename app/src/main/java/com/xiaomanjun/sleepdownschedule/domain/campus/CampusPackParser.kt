package com.xiaomanjun.sleepdownschedule.domain.campus

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

object CampusPackParser {
    const val PROTOCOL_VERSION = 2
    private const val MAX_CAPTCHA_MODELS = 8
    private const val MAX_CAPTCHA_WEIGHT_BYTES = 4 * 1024 * 1024

    private val idPattern = Regex("^[a-z0-9][a-z0-9_-]{0,63}$")
    private val fieldKeyPattern = Regex("^[A-Za-z_][A-Za-z0-9_]{0,31}$")
    private val defNamePattern = Regex("^[A-Za-z_][A-Za-z0-9_]{0,63}$")
    private val allowedMethods = setOf("GET", "POST", "PUT", "DELETE")
    private val allowedActivations = setOf("linear", "relu", "leaky_relu", "sigmoid", "tanh")
    private val json = Json { ignoreUnknownKeys = true }

    fun isValidId(id: String): Boolean = idPattern.matches(id)
    fun expectedPath(id: String): String = "packs/$id.json"
    fun isStandardPath(id: String, path: String): Boolean =
        isValidId(id) && (path == expectedPath(id) || path == "packs/$id/standard.json")

    fun extensionPath(id: String): String = "packs/$id/extension.json"

    private val versionPattern = Regex("""(?:0|[1-9][0-9]{0,8})(?:\.(?:0|[1-9][0-9]{0,8})){2}""")
    fun isValidVersion(value: String): Boolean = versionPattern.matches(value)

    fun parseCatalogue(text: String, downloaded: Boolean = false): CampusPackCatalogue {
        val root = parseJsonObject(text)
        if (downloaded) requireCurrentProtocol(root)
        val protocolVersion = root.optInt("protocol_version", PROTOCOL_VERSION)
        if (protocolVersion > PROTOCOL_VERSION) {
            return CampusPackCatalogue(protocolVersion, emptyList())
        }
        val packs = root.optArray("packs")
            ?.mapNotNull { runCatching { it.asSummary() }.getOrNull() }
            .orEmpty()
            .distinctBy { it.id }
        if (downloaded) {
            require(packs.size == root.optArray("packs")?.size) { "功能包目录含无效或重复条目" }
        }
        return CampusPackCatalogue(protocolVersion, packs)
    }

    private fun requireCurrentProtocol(root: JsonObject) {
        require(root["protocol_version"] == JsonPrimitive(PROTOCOL_VERSION)) { "功能包协议版本不受支持" }
    }

    fun parsePack(text: String, downloaded: Boolean = false): CampusPack {
        val root = parseJsonObject(text)
        if (downloaded) requireCurrentProtocol(root)
        val protocolVersion = root.optInt("protocol_version", PROTOCOL_VERSION)
        require(protocolVersion <= PROTOCOL_VERSION) { "功能包协议版本过高：$protocolVersion" }
        val id = root.optString("id").trim()
        require(isValidId(id)) { "功能包 id 不合法" }
        val version = root.optString("version").trim()
        require(version.isNotBlank()) { "功能包缺少版本号" }
        val category = root.optString("category").trim().lowercase().ifBlank { CampusPackCategory.SCHOOL }
        require(CampusPackCategory.isValid(category)) { "功能包分类不合法" }
        val fields = root.optArray("fields")?.map { it.asField() }.orEmpty()
        require(fields.map { it.key }.toSet().size == fields.size) { "功能包字段 key 重复" }
        val defs = parseDefs(root.optObject("defs"))
        val captchaModels = parseCaptchaModels(root.optObject("captcha_models"))
        val login = parseLogin(root.optObject("login"))
        val prepare = parsePrepare(root.optArray("prepare"), owner = "prepare", requireEffect = true)
        val webLogin = if ("webLogin" in root) parseWebLogin(root, fields, prepare) else null
        val capabilities = root.optArray("capabilities")?.map { element ->
            parseCapability(element as? JsonObject ?: throw IllegalArgumentException("能力描述必须是对象"))
        }.orEmpty()
        require(capabilities.isNotEmpty()) { "功能包未声明能力" }
        require(capabilities.map { it.id }.toSet().size == capabilities.size) { "功能包能力 id 重复" }
        if (downloaded) {
            require(capabilities.filterIsInstance<CampusTimetableSpec>().singleOrNull()?.id == "timetable") {
                "功能包需声明唯一的课表能力"
            }
        }
        return CampusPack(
            id = id,
            name = root.localizedText("name") ?: CampusLocalizedText.single(id),
            description = root.localizedText("description") ?: CampusLocalizedText.Empty,
            version = version,
            maintainer = root.optString("maintainer").trim(),
            fields = fields,
            login = login,
            webLogin = webLogin,
            prepare = prepare,
            defs = defs,
            capabilities = capabilities,
            captchaModels = captchaModels,
            category = category,
        )
    }

    private fun parseWebLogin(root: JsonObject, fields: List<CampusPackField>, steps: List<CampusPrepareStep>): CampusWebLogin {
        val web = requireNotNull(root.optObject("webLogin"))
        require(web.keys == setOf("entry", "guide") && "login" !in root && steps.firstOrNull()?.check != null) {
            "webLogin 需要入口、提示和第一步验证，且不能同时配置自动登录"
        }
        val cookie = fields.single { it.key == "cookie" }
        val base = fields.single { it.key == "baseUrl" }
        require(cookie.required && cookie.kind == CampusFieldKind.SECRET && cookie.defaultValue.isEmpty())
        require(base.required && base.kind == CampusFieldKind.URL)
        val guide = requireNotNull(web.localizedText("guide"))
        require(guide.values.values.all { it.isNotBlank() } &&
            (web.optObject("guide")?.size ?: 1) == guide.values.size)
        for (key in listOf("defs", "prepare", "capabilities")) root[key]?.let { checkWebExpressions(it) }
        return CampusWebLogin(web.optString("entry"), guide, base.defaultValue)
    }

    // Reject explicit session variables before evaluation. Runtime also strips them from every environment.
    private val sessionVariable = Regex("""\b(?:cookie|cookies)\b""")
    private val stringLiteral = Regex(""""(?:\\.|[^"\\])*+"|'(?:\\.|[^'\\])*+'""")
    private fun checkWebExpressions(value: JsonElement) {
        when (value) {
            is JsonArray -> value.forEach(::checkWebExpressions)
            is JsonObject -> {
                require("headers" !in value || parsePairs(value, "headers").none { it.first.trim().equals("Cookie", true) }) {
                    "webLogin 会话请求头由客户端管理"
                }
                value.forEach { (key, item) ->
                    if (key !in setOf("title", "action", "label", "error")) checkWebExpressions(item)
                }
            }
            is JsonPrimitive -> if ("cookie" in value.content) {
                require(!sessionVariable.containsMatchIn(stringLiteral.replace(value.content, ""))) { "webLogin 禁止脚本读取会话" }
            }
        }
    }

    private fun JsonElement.asSummary(): CampusPackSummary {
        val obj = this as? JsonObject ?: error("索引条目必须是对象")
        val id = obj.optString("id").trim()
        require(isValidId(id)) { "id 不合法" }
        val path = obj.optString("path").trim()
        require(isStandardPath(id, path)) { "路径不合法" }
        val version = obj.optString("version").trim()
        require(version.isNotBlank()) { "缺少版本号" }
        val category = obj.optString("category").trim().lowercase().ifBlank { CampusPackCategory.SCHOOL }
        require(CampusPackCategory.isValid(category)) { "分类不合法" }
        val capabilities = obj.optArray("capabilities")?.mapNotNull { element ->
            val item = element as? JsonObject ?: return@mapNotNull null
            val capId = item.optString("id").trim().takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            CampusCapabilitySummary(capId, item.localizedText("title") ?: CampusLocalizedText.single(capId))
        }.orEmpty().distinctBy { it.id }
        return CampusPackSummary(
            id = id,
            name = obj.localizedText("name") ?: CampusLocalizedText.single(id),
            description = obj.localizedText("description") ?: CampusLocalizedText.Empty,
            version = version,
            maintainer = obj.optString("maintainer").trim(),
            capabilities = capabilities,
            path = path,
            category = category,
            // A malformed optional entry must never block the standard catalogue.
            extension = obj.optObject("extension")?.let { it.extensionSummary(id) },
        )
    }

    private fun JsonObject.extensionSummary(id: String): CampusExtensionSummary? {
        val path = optString("path")
        val version = optString("version")
        if (path != extensionPath(id) || !isValidVersion(version)) return null
        val ids = optArray("capabilities")?.map {
            (it as? JsonPrimitive)?.takeIf { value -> value.isString && isValidId(value.content) }?.content
                ?: return null
        } ?: return null
        if (ids.isEmpty() || ids.distinct().size != ids.size) return null
        return CampusExtensionSummary(version, path, ids)
    }

    fun parseExtension(text: String, pack: CampusPack, summary: CampusExtensionSummary? = null): CampusExtension {
        val root = parseJsonObject(text)
        requireCurrentProtocol(root)
        require(root.keys.all { it in setOf("id", "protocol_version", "version", "authProfiles", "capabilities") })
        val version = root.optString("version")
        require(root.optString("id") == pack.id && isValidVersion(version))
        val specs = requireNotNull(root.optArray("capabilities")).map { it as JsonObject }
        val ids = specs.map { it.optString("id") }
        require(ids.isNotEmpty() && ids.distinct().size == ids.size)
        require(ids.all { it in setOf("classrooms", "water", "electricity", "utilities") && pack.capability(it) == null })
        require("utilities" !in ids || ("water" !in ids && "electricity" !in ids))
        if (summary != null) {
            require(summary.path == extensionPath(pack.id) && version == summary.version)
            require(ids.toSet() == summary.capabilities.toSet())
        }
        val profiles = root.optObject("authProfiles").orEmpty()
        val groups = specs.filter { it.optString("kind") == "records" }.groupBy { it.optString("auth") }
        require(profiles.keys == groups.keys)
        val identities = profiles.mapValues { (name, profile) ->
            require(isValidId(name))
            parseServiceAuth(pack, name, profile as JsonObject, version)
        }
        return CampusExtension(version, specs.map { spec ->
            val id = spec.optString("id")
            val title = requireNotNull(spec.localizedText("title")).also { require(it.resolve().isNotBlank()) }
            when (spec.optString("kind")) {
                "web" -> {
                    require(spec.keys.all { it in setOf("id", "kind", "title", "url") })
                    CampusServiceLink(id, title, checkedWebUrl(spec.optString("url")))
                }
                "app" -> {
                    require(spec.keys.all { it in setOf("id", "kind", "title", "appName", "packageName", "guide", "webTitle", "webAlternative") })
                    val target = spec.optString("packageName")
                    require(Regex("""[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z][a-zA-Z0-9_]*)+""").matches(target))
                    val web = spec.localizedText("webTitle")
                    require(("webAlternative" in spec) == (web != null))
                    CampusServiceLink(
                        id, title, web?.let { checkedWebUrl(spec.optString("webAlternative"), alternative = true) },
                        target, requireNotNull(spec.localizedText("appName")), requireNotNull(spec.localizedText("guide")), web,
                    )
                }
                "records" -> {
                    val auth = identities.getValue(spec.optString("auth"))
                    if (pack.webLogin != null && auth.independent == null) checkWebExpressions(spec)
                    val records = parseCapability(spec) as CampusRecordsSpec
                    for (step in records.prepare) {
                        require(step.outputs.none { it.first == "query" })
                        checkQueryRequest(step.request)
                    }
                    checkQueryRequest(records.request)
                    val hasSlots = auth.independent == null && pack.timetableCapability()?.timeSlots != null
                    CampusServiceQuery(pack.id, version, records, parseQueryParameters(spec, hasSlots), auth)
                }
                else -> error("不支持该拓展服务")
            }
        })
    }

    private fun checkedWebUrl(value: String, alternative: Boolean = false): String {
        val uri = java.net.URI(value)
        require(uri.scheme == "https" && !uri.host.isNullOrBlank() && uri.userInfo == null)
        require(uri.port == -1 || uri.port in 1..65535)
        if (alternative) require(uri.port == -1 && uri.query == null && uri.fragment == null)
        return value
    }

    private fun parseServiceAuth(pack: CampusPack, name: String, profile: JsonObject, version: String): CampusServiceAuth {
        val fields = profile.optArray("fields").orEmpty().map {
            require(it is JsonObject && !it.localizedText("label")?.resolve().isNullOrBlank())
            require(it.optString("kind", "text") in setOf("text", "url", "secret"))
            it.asField()
        }
        val keys = fields.map { it.key }
        require(keys.toSet().size == fields.size && "query" !in keys)
        val common = setOf("mode", "label", "fields")
        val independent = when (profile.optString("mode")) {
            "standard" -> {
                require(profile.keys.all { it in common })
                require(pack.fields.none { it.key in keys || it.key == "query" })
                require(pack.fields.any { it.kind == CampusFieldKind.URL })
                null
            }
            "independent" -> {
                require(profile.keys.all { it in common || it in setOf("login", "prepare", "defs", "captcha_models") })
                CampusPack(
                    id = pack.id, version = version, name = pack.name, description = CampusLocalizedText.Empty,
                    maintainer = pack.maintainer, fields = fields, capabilities = emptyList(),
                    login = parseLogin(profile.optObject("login")),
                    prepare = parsePrepare(profile.optArray("prepare"), "prepare", requireEffect = true),
                    defs = parseDefs(profile.optObject("defs")),
                    captchaModels = parseCaptchaModels(profile.optObject("captcha_models")),
                )
            }
            else -> error("未知拓展认证方式")
        }
        val identity = independent ?: pack
        require("query" !in identity.defs && keys.none { it in identity.defs })
        require(fields.isEmpty() || identity.login != null || identity.prepare.any { it.check != null })
        for (step in identity.login?.steps.orEmpty() + identity.prepare) {
            require(step.outputs.none { it.first == "query" || it.first in keys } && step.request.vars.none { it.first == "query" })
        }
        return CampusServiceAuth(name, profile.localizedText("label"), fields, independent)
    }

    private fun parseQueryParameters(spec: JsonObject, hasSlots: Boolean): List<CampusQueryParameter> {
        val fields = spec.optArray("parameters").orEmpty()
        require(fields.size <= 12)
        val parameters = fields.map {
            val field = it as JsonObject
            val key = field.optString("key")
            require(fieldKeyPattern.matches(key) && key != "query")
            val widget = when (field.optString("widget", "text")) {
                "text" -> CampusQueryWidget.TEXT
                "date" -> CampusQueryWidget.DATE
                "dropdown", "dialog" -> CampusQueryWidget.CHOICE
                "time" -> CampusQueryWidget.TIME.also { require(hasSlots) }
                "range" -> CampusQueryWidget.RANGE
                else -> error("暂不支持该筛选项")
            }
            val bounds = when (widget) {
                CampusQueryWidget.TIME -> 1..30
                CampusQueryWidget.RANGE -> {
                    val min = requireNotNull((field["min"] as? JsonPrimitive)?.intOrNull)
                    val max = requireNotNull((field["max"] as? JsonPrimitive)?.intOrNull)
                    require(max.toLong() - min in 0L..200L)
                    min..max
                }
                else -> IntRange.EMPTY
            }
            val options = field.optArray("options").orEmpty().map { option ->
                require(option is JsonObject && (option["value"] as? JsonPrimitive)?.isString == true)
                val conditions = option.optObject("when").orEmpty().mapValues { (_, expected) ->
                    require(expected is JsonPrimitive && expected.isString)
                    expected.content
                }
                CampusQueryOption(option.optString("value").trim(), requireNotNull(option.localizedText("label")).resolve(), conditions)
            }
            require(options.distinctBy { it.value }.size == options.size)
            val source = field.optObject("optionsSource")?.let { obj ->
                val request = parseRequest(obj)
                checkQueryRequest(request)
                require(request.method == "GET")
                val depends = obj.optArray("dependsOn").orEmpty().map { (it as JsonPrimitive).content }
                require(depends.distinct().size == depends.size)
                CampusOptionSource(
                    request, depends, optionalExpr(obj, "check"), requiredExpr(obj.optString("rows"), "rows"),
                    optionalExpr(obj, "value") ?: CampusExpr.parse("row['value']"),
                    optionalExpr(obj, "label") ?: CampusExpr.parse("row['label']"),
                )
            }
            require((widget == CampusQueryWidget.CHOICE) == (options.isNotEmpty() || source != null))
            val default = field.optString("default").trim()
            CampusQueryParameter(
                key, requireNotNull(field.localizedText("label")), widget, field.optBoolean("required", true),
                default, options, source, bounds,
            ).also {
                if (default.isNotEmpty() && !bounds.isEmpty()) it.parseRange(default)
                if (default.isNotEmpty() && widget == CampusQueryWidget.DATE) java.time.LocalDate.parse(default)
            }
        }
        require(parameters.distinctBy { it.key }.size == parameters.size)
        val resolved = mutableSetOf<String>()
        while (resolved.size < parameters.size) {
            val next = parameters.firstOrNull { it.key !in resolved && resolved.containsAll(it.dependencies) }
            resolved += requireNotNull(next) { "筛选项存在循环依赖或未知字段" }.key
        }
        return parameters
    }

    // Earlier v2 catalogues shipped the room query in the standard pack. It owns
    // its date expression and has no parameters to display or override.
    fun legacyClassrooms(pack: CampusPack): CampusServiceQuery? {
        val spec = pack.recordsCapability("classrooms") ?: return null
        if (pack.fields.none { it.kind == CampusFieldKind.URL }) return null
        if (!isQueryRequest(spec.request) || spec.prepare.any { !isQueryRequest(it.request) }) return null
        val profile = CampusServiceAuth("academic", null, emptyList(), independent = null)
        return CampusServiceQuery(pack.id, pack.version, spec, emptyList(), profile)
    }

    private fun isQueryRequest(request: CampusRequestSpec): Boolean =
        request.method in setOf("GET", "POST") && !request.binary && !request.manualRedirect &&
            request.vars.none { it.first == "query" }

    private fun checkQueryRequest(request: CampusRequestSpec) {
        require(isQueryRequest(request))
    }

    private fun JsonElement.asField(): CampusPackField {
        val obj = this as? JsonObject ?: error("字段描述必须是对象")
        val key = obj.optString("key").trim()
        require(fieldKeyPattern.matches(key)) { "字段 key 不合法：$key" }
        val kind = when (obj.optString("kind").trim().lowercase()) {
            "secret" -> CampusFieldKind.SECRET
            "url" -> CampusFieldKind.URL
            else -> CampusFieldKind.TEXT
        }
        require(kind != CampusFieldKind.SECRET || obj.optString("default").isEmpty()) {
            "密钥字段不能预填默认值"
        }
        return CampusPackField(
            key = key,
            label = obj.localizedText("label") ?: CampusLocalizedText.single(key),
            kind = kind,
            required = obj.optBoolean("required", true),
            defaultValue = obj.optString("default").trim(),
            group = obj.localizedText("group"),
        )
    }

    private fun parseDefs(obj: JsonObject?): Map<String, CampusExpr> {
        if (obj == null) return emptyMap()
        return obj.mapNotNull { (name, value) ->
            val exprText = (value as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return@mapNotNull null
            if (!defNamePattern.matches(name)) return@mapNotNull null
            name to CampusExpr.parse(exprText)
        }.toMap()
    }

    private fun parseLogin(obj: JsonObject?): CampusLoginSpec? {
        if (obj == null) return null
        val steps = parsePrepare(obj.optArray("steps") ?: error("login 缺少 steps"), owner = "login", requireEffect = false)
        require(steps.isNotEmpty()) { "login 步骤不能为空" }
        return CampusLoginSpec(
            attempts = obj.optInt("attempts", 3).coerceIn(1, 6),
            steps = steps,
            success = requiredExpr(obj.optString("success"), "login.success"),
            message = optionalExpr(obj, "message"),
            stop = optionalExpr(obj, "stop"),
            errorText = obj.localizedText("error"),
            sessionTtlMinutes = obj.optInt("sessionTtlMinutes", 15).coerceIn(1, 120),
            sessionExpired = optionalExpr(obj, "sessionExpired"),
        )
    }

    private fun parsePrepare(array: JsonArray?, owner: String, requireEffect: Boolean): List<CampusPrepareStep> {
        if (array == null) return emptyList()
        return array.map { element ->
            val obj = element as? JsonObject ?: error("$owner 步骤必须是对象")
            val request = parseRequest(obj.optObject("request") ?: error("$owner 缺少 request"))
            val outputs = parsePairs(obj, "outputs")
            val check = optionalExpr(obj, "check")
            val message = optionalExpr(obj, "message")
            require(!requireEffect || check != null || outputs.isNotEmpty()) { "$owner 步骤没有输出也没有校验" }
            CampusPrepareStep(request, outputs, check, message, obj.localizedText("error"))
        }
    }

    private fun parseCapability(obj: JsonObject): CampusCapabilitySpec {
        val id = obj.optString("id").trim()
        require(id.isNotBlank()) { "能力缺少 id" }
        val kind = obj.optString("kind").trim()
        val action = obj.localizedText("action")
        val title = obj.localizedText("title") ?: action ?: CampusLocalizedText.single(id)
        val resolvedAction = action ?: title
        return when (kind) {
            CampusCapabilityKind.TIMETABLE -> parseTimetable(id, title, resolvedAction, obj)
            CampusCapabilityKind.RECORDS -> parseRecords(id, title, resolvedAction, obj)
            else -> throw IllegalArgumentException("不支持的能力类型：$kind")
        }
    }

    private fun parseTimetable(
        id: String,
        title: CampusLocalizedText,
        action: CampusLocalizedText,
        obj: JsonObject,
    ): CampusTimetableSpec {
        val days = obj.optArray("days")?.mapNotNull { element ->
            (element as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.takeIf { it.isNotEmpty() }
        }.orEmpty()
        require(days.size <= 7) { "days 不能超过 7 项" }
        val rowsExpr = optionalExpr(obj, "rows")
        require((days.isNotEmpty() && rowsExpr == null) || (days.isEmpty() && rowsExpr != null)) {
            "timetable 需要 days（按天分桶）或 rows（平铺行）之一"
        }
        val row = obj.optObject("row") ?: error("timetable 缺少 row")
        val rowDay = optionalExpr(row, "day")
        require(rowsExpr == null || rowDay != null) { "平铺模式需要 row.day" }
        val once = obj.optBoolean("once", false)
        val totalWeeks = optionalExpr(obj, "totalWeeks")
        require(once || totalWeeks != null) { "非 once 模式需要 totalWeeks" }
        val rowWeeks = optionalExpr(row, "weeks")
        require(!once || (rowsExpr != null && rowWeeks != null)) { "once 模式需要 rows 与 row.weeks" }
        val startTime = optionalExpr(row, "startTime")
        val endTime = optionalExpr(row, "endTime")
        require((startTime == null) == (endTime == null)) { "单课起止时间必须成对声明" }
        val fallback = obj.optObject("fallback")?.let { fallbackObj ->
            require(once) { "timetable.fallback 仅支持 once 模式" }
            CampusTimetableFallback(
                candidates = requiredExpr(fallbackObj.optString("candidates"), "timetable.fallback.candidates"),
                maxTries = fallbackObj.optInt("maxTries", 4).coerceIn(1, 12),
            )
        }
        return CampusTimetableSpec(
            id = id,
            title = title,
            action = action,
            request = parseRequest(obj.optObject("request") ?: error("timetable 缺少 request")),
            once = once,
            mergeAdjacent = obj.optBoolean("mergeAdjacent", false),
            probe = obj.optBoolean("probe", true),
            totalWeeks = totalWeeks,
            weekNumber = optionalExpr(obj, "weekNumber"),
            term = requiredExpr(obj.optString("term"), "term"),
            maxSections = requiredExpr(obj.optString("maxSections"), "maxSections"),
            startDate = optionalExpr(obj, "startDate"),
            timeSlots = optionalExpr(obj, "timeSlots"),
            days = days,
            rows = rowsExpr,
            row = CampusTimetableRowSpec(
                name = requiredExpr(row.optString("name"), "row.name"),
                code = requiredExpr(row.optString("code"), "row.code"),
                group = requiredExpr(row.optString("group", "\"\""), "row.group"),
                teacher = requiredExpr(row.optString("teacher", "\"\""), "row.teacher"),
                room = requiredExpr(row.optString("room", "\"\""), "row.room"),
                sections = requiredExpr(row.optString("sections"), "row.sections"),
                note = requiredExpr(row.optString("note", "\"\""), "row.note"),
                day = rowDay,
                weeks = rowWeeks,
                startTime = startTime,
                endTime = endTime,
            ),
            fallback = fallback,
            check = optionalExpr(obj, "check"),
            message = optionalExpr(obj, "message"),
            errorText = obj.localizedText("error"),
        )
    }

    private fun parseRecords(
        id: String,
        title: CampusLocalizedText,
        action: CampusLocalizedText,
        obj: JsonObject,
    ): CampusRecordsSpec {
        val columns = obj.optArray("columns")?.mapNotNull { element ->
            val col = element as? JsonObject ?: return@mapNotNull null
            val exprText = col.optString("expr").trim().takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            CampusRecordColumn(col.localizedText("label"), CampusExpr.parse(exprText), col.optString("key").trim())
        }.orEmpty()
        val pagination = obj.optObject("pagination")?.let { pageObj ->
            CampusRecordsPagination(
                size = pageObj.optInt("size", 100).coerceIn(1, 500),
                total = optionalExpr(pageObj, "total"),
                maxPages = pageObj.optInt("maxPages", 20).coerceIn(1, 100),
            )
        }
        return CampusRecordsSpec(
            id = id,
            title = title,
            action = action,
            request = parseRequest(obj.optObject("request") ?: error("records 缺少 request")),
            rows = requiredExpr(obj.optString("rows"), "rows"),
            rowTitle = requiredExpr(obj.optString("rowTitle"), "rowTitle"),
            columns = columns,
            prepare = parsePrepare(obj.optArray("prepare"), owner = "records.prepare", requireEffect = true),
            check = optionalExpr(obj, "check"),
            message = optionalExpr(obj, "message"),
            errorText = obj.localizedText("error"),
            pagination = pagination,
        )
    }

    private fun parseRequest(obj: JsonObject): CampusRequestSpec {
        val method = obj.optString("method", "GET").trim().uppercase().ifBlank { "GET" }
        require(method in allowedMethods) { "不支持的请求方法：$method" }
        val body = parsePairs(obj, "body")
        val bodyJson = optionalExpr(obj, "bodyJson")
        val contentType = obj.optString("contentType").trim().ifBlank { "application/x-www-form-urlencoded" }
        if (bodyJson != null) {
            require(body.isEmpty()) { "请求不能同时包含 body 和 bodyJson" }
            require(method != "GET" && contentType.contains("json", ignoreCase = true)) {
                "bodyJson 需要非 GET 的 JSON 请求"
            }
        }
        return CampusRequestSpec(
            method = method,
            url = requiredExpr(obj.optString("url"), "request.url"),
            contentType = contentType,
            vars = parsePairs(obj, "vars"),
            body = body,
            bodyJson = bodyJson,
            headers = parsePairs(obj, "headers"),
            raw = obj.optBoolean("raw", false),
            charset = obj.optString("charset").trim(),
            binary = obj.optBoolean("binary", false),
            manualRedirect = obj.optBoolean("manualRedirect", false),
            acceptHttpError = obj.optBoolean("acceptHttpError", false),
        )
    }

    private fun parseCaptchaModels(obj: JsonObject?): Map<String, CampusCaptchaModelSpec> {
        if (obj == null) return emptyMap()
        require(obj.size <= MAX_CAPTCHA_MODELS) { "验证码模型数量过多" }
        return obj.mapNotNull { (name, value) ->
            if (!defNamePattern.matches(name)) return@mapNotNull null
            val modelObj = value as? JsonObject ?: throw IllegalArgumentException("验证码模型 $name 必须是对象")
            name to parseCaptchaModel(name, modelObj)
        }.toMap()
    }

    private fun parseCaptchaModel(name: String, obj: JsonObject): CampusCaptchaModelSpec {
        val type = obj.optString("type").trim().lowercase()
        val alphabet = obj.optString("alphabet")
        require(alphabet.isNotEmpty() && alphabet.toSet().size == alphabet.length) {
            "验证码模型 $name alphabet 非法"
        }
        val charCount = obj.optInt("char_count", 0)
        require(charCount in 1..8) { "验证码模型 $name char_count 非法" }
        val dtype = obj.optString("weights_dtype", "float32").trim().lowercase()
        require(dtype == "float32" || dtype == "float16") { "验证码模型 $name weights_dtype 不支持：$dtype" }
        val dtypeBytes = if (dtype == "float16") 2 else 4
        val weightsBase64 = obj.optString("weights_base64").trim()
        require(weightsBase64.isNotEmpty()) { "验证码模型 $name 缺少权重" }
        val weightsBytes = CampusCrypto.base64Decode(weightsBase64)
        require(weightsBytes.isNotEmpty() && weightsBytes.size <= MAX_CAPTCHA_WEIGHT_BYTES) {
            "验证码模型 $name 权重大小越界"
        }
        require(weightsBytes.size % dtypeBytes == 0) { "验证码模型 $name 权重字节数不对齐" }
        val preprocess = obj.optObject("preprocess")?.let { pre ->
            val thresholdEl = pre["threshold"] as? JsonPrimitive
            val otsu = thresholdEl?.isString == true && thresholdEl.content.equals("otsu", ignoreCase = true)
            val fixed = thresholdEl?.takeIf { !it.isString }?.intOrNull?.coerceIn(0, 255)
            CampusCaptchaPreprocess(
                invert = pre.optBoolean("invert", false),
                autoContrast = pre.optBoolean("auto_contrast", false),
                threshold = fixed,
                otsu = otsu,
            )
        } ?: CampusCaptchaPreprocess()

        return when (type) {
            "linear_char" -> {
                val marginX = obj.optInt("margin_x", 0)
                val pad = obj.optInt("pad", 0)
                val top = obj.optInt("top", 0)
                val bottom = obj.optInt("bottom", 0)
                require(marginX >= 0 && pad >= 0 && top >= 0 && bottom >= 0) {
                    "验证码模型 $name 切字参数不能为负数"
                }
                CampusLinearCaptchaModelSpec(
                    name = name,
                    alphabet = alphabet,
                    charCount = charCount,
                    weightsDtype = dtype,
                    weightsByteSize = weightsBytes.size,
                    preprocess = preprocess,
                    marginX = marginX,
                    pad = pad,
                    top = top,
                    bottom = bottom,
                    weightsBase64 = weightsBase64,
                )
            }
            "cnn_char" -> {
                val width = obj.optInt("input_width", 0)
                val height = obj.optInt("input_height", 0)
                require(width in 8..512 && height in 8..512) { "验证码模型 $name 输入尺寸非法" }
                val splitSlots = obj.optBoolean("split_slots", false)
                val rawLayers = obj.optArray("layers") ?: error("验证码模型 $name 缺少 layers")
                require(rawLayers.isNotEmpty()) { "验证码模型 $name layers 为空" }
                val layers = rawLayers.map { parseCnnLayer(name, it as? JsonObject ?: error("layer 必须是对象")) }
                validateCnnLayers(name, width, height, alphabet.length, charCount, splitSlots, layers, weightsBytes.size / dtypeBytes)
                CampusCnnCaptchaModelSpec(
                    name = name,
                    alphabet = alphabet,
                    charCount = charCount,
                    weightsDtype = dtype,
                    weightsByteSize = weightsBytes.size,
                    preprocess = preprocess,
                    inputWidth = width,
                    inputHeight = height,
                    splitSlots = splitSlots,
                    layers = layers,
                    weightsBase64 = weightsBase64,
                )
            }
            else -> throw IllegalArgumentException("不支持的验证码模型类型：$type")
        }
    }

    private fun parseCnnLayer(modelName: String, obj: JsonObject): CampusCnnLayerSpec {
        val op = obj.optString("op").trim().lowercase()
        val activation = obj.optString("activation", "linear").trim().lowercase()
        require(activation in allowedActivations) { "验证码模型 $modelName 不支持的激活函数：$activation" }
        return CampusCnnLayerSpec(
            op = op,
            outChannels = obj.optInt("out_channels", 0),
            kernel = obj.optInt("kernel", 0),
            stride = obj.optInt("stride", 0),
            padding = obj.optInt("padding", 0),
            size = obj.optInt("size", 0),
            mode = obj.optString("mode").trim().lowercase(),
            outSize = obj.optInt("out_size", 0),
            activation = activation,
        )
    }

    private fun validateCnnLayers(
        name: String,
        inputWidth: Int,
        inputHeight: Int,
        alphabetSize: Int,
        charCount: Int,
        splitSlots: Boolean,
        layers: List<CampusCnnLayerSpec>,
        actualWeightCount: Int,
    ) {
        var channels = 1
        var w = inputWidth
        var h = inputHeight
        var flatSize: Int? = null
        var expectedWeights = 0L
        for (layer in layers) {
            when (layer.op) {
                "conv" -> {
                    require(flatSize == null) { "$name conv 不能在 flatten 之后" }
                    require(layer.outChannels > 0 && layer.kernel > 0 && layer.stride > 0 && layer.padding >= 0) {
                        "$name conv 参数非法"
                    }
                    expectedWeights += layer.outChannels.toLong() * channels * layer.kernel * layer.kernel + layer.outChannels
                    w = (w + 2 * layer.padding - layer.kernel) / layer.stride + 1
                    h = (h + 2 * layer.padding - layer.kernel) / layer.stride + 1
                    require(w > 0 && h > 0) { "$name conv 输出尺寸无效" }
                    channels = layer.outChannels
                }
                "maxpool", "avgpool" -> {
                    require(flatSize == null) { "$name ${layer.op} 不能在 flatten 之后" }
                    val stride = if (layer.stride > 0) layer.stride else layer.size
                    require(layer.size > 0 && stride > 0) { "$name pool 参数非法" }
                    w = (w - layer.size) / stride + 1
                    h = (h - layer.size) / stride + 1
                    require(w > 0 && h > 0) { "$name pool 输出尺寸无效" }
                }
                "global_pool" -> {
                    require(flatSize == null && (layer.mode == "avg" || layer.mode == "max")) { "$name global_pool 非法" }
                    w = 1
                    h = 1
                }
                "dropout" -> Unit
                "flatten" -> flatSize = channels * w * h
                "dense" -> {
                    val inSize = flatSize ?: (channels * w * h)
                    require(layer.outSize > 0) { "$name dense out_size 非法" }
                    expectedWeights += layer.outSize.toLong() * inSize + layer.outSize
                    flatSize = layer.outSize
                }
                else -> throw IllegalArgumentException("$name 不支持的层：${layer.op}")
            }
        }
        val finalDim = flatSize ?: (channels * w * h)
        val expectedDim = if (splitSlots) alphabetSize else charCount * alphabetSize
        require(finalDim == expectedDim) { "$name 输出维度 $finalDim 与期望 $expectedDim 不一致" }
        require(expectedWeights == actualWeightCount.toLong()) {
            "$name 权重数量 $actualWeightCount 与网络定义 $expectedWeights 不一致"
        }
    }

    private fun parsePairs(obj: JsonObject, key: String): List<Pair<String, CampusExpr>> {
        val array = obj.optArray(key)
        if (array != null) {
            return array.mapNotNull { element ->
                val pair = element as? JsonArray ?: return@mapNotNull null
                val name = (pair.getOrNull(0) as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()
                    ?: return@mapNotNull null
                val exprText = (pair.getOrNull(1) as? JsonPrimitive)?.takeIf { it.isString }?.content
                    ?: return@mapNotNull null
                name to CampusExpr.parse(exprText)
            }
        }
        val map = obj.optObject(key) ?: return emptyList()
        return map.mapNotNull { (name, value) ->
            val exprText = (value as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return@mapNotNull null
            name to CampusExpr.parse(exprText)
        }
    }

    private fun requiredExpr(text: String, field: String): CampusExpr {
        val trimmed = text.trim()
        require(trimmed.isNotEmpty()) { "缺少表达式：$field" }
        return CampusExpr.parse(trimmed)
    }

    private fun optionalExpr(obj: JsonObject, key: String): CampusExpr? =
        obj.optString(key).trim().takeIf { it.isNotEmpty() }?.let(CampusExpr::parse)

    private fun parseJsonObject(text: String): JsonObject =
        json.parseToJsonElement(text) as? JsonObject ?: throw IllegalArgumentException("JSON 根元素必须是对象")

    private fun JsonObject.optObject(key: String): JsonObject? = this[key] as? JsonObject
    private fun JsonObject.optArray(key: String): JsonArray? = this[key] as? JsonArray
    private fun JsonObject.optString(key: String, default: String = ""): String =
        (this[key] as? JsonPrimitive)?.contentOrNull ?: default
    private fun JsonObject.optInt(key: String, default: Int): Int =
        (this[key] as? JsonPrimitive)?.intOrNull ?: default
    private fun JsonObject.optBoolean(key: String, default: Boolean): Boolean =
        (this[key] as? JsonPrimitive)?.booleanOrNull ?: default

    private fun JsonObject.localizedText(key: String): CampusLocalizedText? {
        val element = this[key] ?: return null
        return when (element) {
            is JsonPrimitive -> if (element.isString) CampusLocalizedText.single(element.content) else null
            is JsonObject -> {
                val map = element.mapNotNull { (lang, value) ->
                    val text = (value as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return@mapNotNull null
                    lang to text
                }.toMap()
                if (map.isEmpty()) null else CampusLocalizedText(map)
            }
            else -> null
        }
    }
}
