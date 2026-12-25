package com.xiaomanjun.sleepdownschedule.domain.festive

import com.xiaomanjun.sleepdownschedule.model.festive.FestiveCornerOrnamentSpec
import com.xiaomanjun.sleepdownschedule.model.festive.FestiveDateSchedule
import com.xiaomanjun.sleepdownschedule.model.festive.FestiveDockAccentSpec
import com.xiaomanjun.sleepdownschedule.model.festive.FestiveDockRimSpec
import com.xiaomanjun.sleepdownschedule.model.festive.FestiveDockTrimSpec
import com.xiaomanjun.sleepdownschedule.model.festive.FestiveHolidayIndex
import com.xiaomanjun.sleepdownschedule.model.festive.FestiveHolidaySummary
import com.xiaomanjun.sleepdownschedule.model.festive.FestiveParticleDirection
import com.xiaomanjun.sleepdownschedule.model.festive.FestiveParticlePreset
import com.xiaomanjun.sleepdownschedule.model.festive.FestiveParticleSpec
import com.xiaomanjun.sleepdownschedule.model.festive.FestivePlusTrimSpec
import com.xiaomanjun.sleepdownschedule.model.festive.FestiveThemePack
import com.xiaomanjun.sleepdownschedule.model.festive.FestiveVectorGraphic
import com.xiaomanjun.sleepdownschedule.model.festive.FestiveVectorLayer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import java.time.LocalDate

/**
 * Strict, defensive parser for SleepDown-Themes Protocol v1 (`index.json` and `themes/<id>.json`).
 * Clamps all visual dimensions, layer counts, and particle counts so malformed remote data can
 * never cause OOM, path traversal, or layout breakage.
 */
object FestiveThemeParser {
    const val SUPPORTED_PROTOCOL_VERSION = 1
    private const val MAX_LAYERS_PER_GRAPHIC = 24
    private const val MAX_ACCENTS_PER_DOCK = 6
    private const val MAX_PATH_LENGTH = 4096
    private const val MAX_PARTICLE_COUNT = 32

    private val idPattern = Regex("^[a-z0-9_-]{1,40}$")
    private val assetPattern = Regex("^assets/[a-z0-9_-]{1,64}\\.(webp|png)$")
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun isValidId(id: String): Boolean = idPattern.matches(id)

    fun expectedThemePath(id: String): String = "themes/$id.json"

    fun isValidAssetPath(path: String): Boolean = assetPattern.matches(path)

    fun parseIndex(rawJson: String): FestiveHolidayIndex {
        val root = json.parseToJsonElement(rawJson) as? JsonObject
            ?: throw IllegalArgumentException("节日索引根元素必须为 JSON 对象")
        val protocol = root.int("protocolVersion") ?: 1
        require(protocol in 1..SUPPORTED_PROTOCOL_VERSION) {
            "不支持的节日索引协议版本：v$protocol"
        }
        val revision = root.long("revision") ?: 0L
        val refreshHours = (root.int("refreshIntervalHours") ?: 24).coerceIn(1, 24 * 14)
        val rawHolidays = root["holidays"] as? JsonArray ?: JsonArray(emptyList())
        val holidays = rawHolidays.mapNotNull { elem ->
            (elem as? JsonObject)?.let(::parseHolidaySummaryOrNull)
        }
        return FestiveHolidayIndex(
            protocolVersion = protocol,
            revision = revision,
            refreshIntervalHours = refreshHours,
            holidays = holidays,
        )
    }

    fun parseThemePack(rawJson: String): FestiveThemePack {
        val root = json.parseToJsonElement(rawJson) as? JsonObject
            ?: throw IllegalArgumentException("节日主题根元素必须为 JSON 对象")
        val protocol = root.int("protocolVersion") ?: 1
        require(protocol in 1..SUPPORTED_PROTOCOL_VERSION) {
            "不支持的节日主题协议版本：v$protocol"
        }
        val id = root.str("id").orEmpty()
        require(isValidId(id)) { "节日主题 id 不合法：$id" }
        val version = (root.int("version") ?: 1).coerceAtLeast(1)
        val nameZh = root.str("nameZh")?.takeIf { it.isNotBlank() } ?: id
        val nameEn = root.str("nameEn")?.takeIf { it.isNotBlank() } ?: nameZh
        return FestiveThemePack(
            protocolVersion = protocol,
            id = id,
            version = version,
            nameZh = nameZh,
            nameEn = nameEn,
            accentLightArgb = parseHexColorOrNull(root.str("accentLight")),
            accentDarkArgb = parseHexColorOrNull(root.str("accentDark")),
            assistantCorner = (root["assistantCorner"] as? JsonObject)?.let(::parseCornerOrNull),
            dockTopTrim = (root["dockTopTrim"] as? JsonObject)?.let(::parseDockTrimOrNull),
            dockPlusTrim = (root["dockPlusTrim"] as? JsonObject)?.let(::parsePlusTrimOrNull),
            particles = (root["particles"] as? JsonObject)?.let(::parseParticlesOrNull),
        )
    }

    private fun parseHolidaySummaryOrNull(obj: JsonObject): FestiveHolidaySummary? {
        val id = obj.str("id") ?: return null
        if (!isValidId(id)) return null
        val path = obj.str("path") ?: return null
        if (path != expectedThemePath(id)) return null
        val scheduleObj = obj["schedule"] as? JsonObject ?: return null
        val schedule = parseScheduleOrNull(scheduleObj) ?: return null
        val nameZh = obj.str("nameZh")?.takeIf { it.isNotBlank() } ?: id
        val nameEn = obj.str("nameEn")?.takeIf { it.isNotBlank() } ?: nameZh
        return FestiveHolidaySummary(
            id = id,
            nameZh = nameZh,
            nameEn = nameEn,
            version = (obj.int("version") ?: 1).coerceAtLeast(1),
            path = path,
            sha256 = obj.str("sha256")?.takeIf { it.length == 64 },
            priority = obj.int("priority") ?: 0,
            schedule = schedule,
        )
    }

    private fun parseScheduleOrNull(obj: JsonObject): FestiveDateSchedule? = when (obj.str("type")) {
        "solar_range" -> {
            val sm = obj.int("startMonth") ?: return null
            val sd = obj.int("startDay") ?: return null
            val em = obj.int("endMonth") ?: return null
            val ed = obj.int("endDay") ?: return null
            if (sm !in 1..12 || em !in 1..12 || sd !in 1..31 || ed !in 1..31) return null
            FestiveDateSchedule.SolarRange(sm, sd, em, ed)
        }
        "lunar_range" -> {
            val sm = obj.int("startMonth") ?: return null
            val sd = obj.int("startDay") ?: return null
            val em = obj.int("endMonth") ?: return null
            val ed = obj.int("endDay") ?: return null
            if (sm !in 1..12 || em !in 1..12 || sd !in 1..30 || ed !in 1..30) return null
            val overrides = buildMap {
                val mapObj = obj["overrides"] as? JsonObject ?: return@buildMap
                for ((yearKey, rangeElem) in mapObj) {
                    val year = yearKey.toIntOrNull() ?: continue
                    val arr = rangeElem as? JsonArray ?: continue
                    if (arr.size < 2) continue
                    val start = arr[0].strOrNull()?.let(::parseLocalDateOrNull) ?: continue
                    val end = arr[1].strOrNull()?.let(::parseLocalDateOrNull) ?: continue
                    if (!end.isBefore(start)) put(year, start to end)
                }
            }
            FestiveDateSchedule.LunarRange(sm, sd, em, ed, overrides)
        }
        "exact_dates" -> {
            val arr = obj["dates"] as? JsonArray ?: return null
            val dates = arr.mapNotNull { it.strOrNull()?.let(::parseLocalDateOrNull) }.toSet()
            if (dates.isEmpty()) return null
            FestiveDateSchedule.ExactDates(dates)
        }
        else -> null
    }

    private fun parseCornerOrNull(obj: JsonObject): FestiveCornerOrnamentSpec? {
        val kind = obj.str("kind") ?: if (obj["layers"] != null) "vector" else "image"
        val widthDp = (obj.flt("widthDp") ?: 44f).coerceIn(16f, 72f)
        val heightDp = (obj.flt("heightDp") ?: widthDp).coerceIn(16f, 72f)
        val offsetXDp = (obj.flt("offsetXDp") ?: -10f).coerceIn(-28f, 24f)
        val offsetYDp = (obj.flt("offsetYDp") ?: -16f).coerceIn(-36f, 16f)
        val rotationDeg = (obj.flt("rotationDeg") ?: 0f).coerceIn(-45f, 45f)
        return when (kind) {
            "image" -> {
                val asset = obj.str("asset") ?: return null
                if (!isValidAssetPath(asset)) return null
                FestiveCornerOrnamentSpec.Image(
                    asset = asset,
                    sha256 = obj.str("sha256")?.takeIf { it.length == 64 },
                    widthDp = widthDp,
                    heightDp = heightDp,
                    offsetXDp = offsetXDp,
                    offsetYDp = offsetYDp,
                    rotationDeg = rotationDeg,
                )
            }
            "vector" -> {
                val graphic = parseGraphicOrNull(obj) ?: return null
                FestiveCornerOrnamentSpec.Vector(
                    graphic = graphic,
                    widthDp = widthDp,
                    heightDp = heightDp,
                    offsetXDp = offsetXDp,
                    offsetYDp = offsetYDp,
                    rotationDeg = rotationDeg,
                )
            }
            else -> null
        }
    }

    private fun parseDockTrimOrNull(obj: JsonObject): FestiveDockTrimSpec? {
        val kind = obj.str("kind") ?: if (obj["rim"] != null) "composed_dock" else "vector"
        return when (kind) {
            "composed_dock" -> {
                val rimObj = obj["rim"] as? JsonObject ?: return null
                val rim = parseDockRimOrNull(rimObj) ?: return null
                val rawAccents = obj["accents"] as? JsonArray ?: JsonArray(emptyList())
                val accents = rawAccents.take(MAX_ACCENTS_PER_DOCK).mapNotNull { elem ->
                    (elem as? JsonObject)?.let(::parseDockAccentOrNull)
                }
                FestiveDockTrimSpec.Composed(rim = rim, accents = accents)
            }
            "vector" -> {
                val rim = parseDockRimOrNull(obj) ?: return null
                FestiveDockTrimSpec.VectorOnly(rim = rim)
            }
            else -> null
        }
    }

    private fun parseDockRimOrNull(obj: JsonObject): FestiveDockRimSpec? {
        val graphic = parseGraphicOrNull(obj) ?: return null
        return FestiveDockRimSpec(
            heightDp = (obj.flt("heightDp") ?: 18f).coerceIn(4f, 32f),
            overhangTopDp = (obj.flt("overhangTopDp") ?: 5.5f).coerceIn(0f, 18f),
            insetHorizontalDp = (obj.flt("insetHorizontalDp") ?: 5f).coerceIn(0f, 24f),
            graphic = graphic,
        )
    }

    private fun parseDockAccentOrNull(obj: JsonObject): FestiveDockAccentSpec? {
        val asset = obj.str("asset") ?: return null
        if (!isValidAssetPath(asset)) return null
        val widthDp = (obj.flt("widthDp") ?: 22f).coerceIn(10f, 44f)
        val heightDp = (obj.flt("heightDp") ?: widthDp).coerceIn(10f, 48f)
        return FestiveDockAccentSpec(
            asset = asset,
            sha256 = obj.str("sha256")?.takeIf { it.length == 64 },
            anchorXRatio = (obj.flt("anchorXRatio") ?: 0.5f).coerceIn(0f, 1f),
            widthDp = widthDp,
            heightDp = heightDp,
            offsetYDp = (obj.flt("offsetYDp") ?: -10f).coerceIn(-36f, 12f),
            rotationDeg = (obj.flt("rotationDeg") ?: 0f).coerceIn(-45f, 45f),
            flipX = obj.bool("flipX") ?: false,
        )
    }

    private fun parsePlusTrimOrNull(obj: JsonObject): FestivePlusTrimSpec? {
        val kind = obj.str("kind") ?: if (obj["layers"] != null) "vector" else "image"
        val overhangTopDp = (obj.flt("overhangTopDp") ?: 6f).coerceIn(0f, 24f)
        val offsetXDp = (obj.flt("offsetXDp") ?: 0f).coerceIn(-16f, 16f)
        val rotationDeg = (obj.flt("rotationDeg") ?: 0f).coerceIn(-45f, 45f)
        return when (kind) {
            "image" -> {
                val asset = obj.str("asset") ?: return null
                if (!isValidAssetPath(asset)) return null
                val widthDp = (obj.flt("widthDp") ?: 26f).coerceIn(12f, 48f)
                val heightDp = (obj.flt("heightDp") ?: widthDp).coerceIn(12f, 48f)
                FestivePlusTrimSpec.Image(
                    asset = asset,
                    sha256 = obj.str("sha256")?.takeIf { it.length == 64 },
                    widthDp = widthDp,
                    heightDp = heightDp,
                    overhangTopDp = overhangTopDp,
                    offsetXDp = offsetXDp,
                    rotationDeg = rotationDeg,
                )
            }
            "vector" -> {
                val graphic = parseGraphicOrNull(obj) ?: return null
                FestivePlusTrimSpec.Vector(
                    heightDp = (obj.flt("heightDp") ?: 15f).coerceIn(4f, 26f),
                    insetHorizontalDp = (obj.flt("insetHorizontalDp") ?: 3f).coerceIn(0f, 14f),
                    graphic = graphic,
                    overhangTopDp = overhangTopDp,
                    offsetXDp = offsetXDp,
                    rotationDeg = rotationDeg,
                )
            }
            else -> null
        }
    }

    private fun parseGraphicOrNull(obj: JsonObject): FestiveVectorGraphic? {
        val vw = (obj.flt("viewBoxWidth") ?: return null).takeIf { it > 0.5f && it <= 2048f } ?: return null
        val vh = (obj.flt("viewBoxHeight") ?: return null).takeIf { it > 0.5f && it <= 2048f } ?: return null
        val rawLayers = obj["layers"] as? JsonArray ?: return null
        val layers = rawLayers.take(MAX_LAYERS_PER_GRAPHIC).mapNotNull { elem ->
            (elem as? JsonObject)?.let(::parseLayerOrNull)
        }
        if (layers.isEmpty()) return null
        return FestiveVectorGraphic(vw, vh, layers)
    }

    private fun parseLayerOrNull(obj: JsonObject): FestiveVectorLayer? {
        val pathData = obj.str("pathData")?.trim() ?: return null
        if (pathData.length !in 2..MAX_PATH_LENGTH) return null
        val fillLight = parseHexColorOrNull(obj.str("fillLight"))
        val fillEndLight = parseHexColorOrNull(obj.str("fillEndLight"))
        val fillDark = parseHexColorOrNull(obj.str("fillDark")) ?: fillLight
        val fillEndDark = parseHexColorOrNull(obj.str("fillEndDark")) ?: fillEndLight
        val strokeLight = parseHexColorOrNull(obj.str("strokeLight"))
        val strokeDark = parseHexColorOrNull(obj.str("strokeDark")) ?: strokeLight
        val strokeWidth = (obj.flt("strokeWidth") ?: 0f).coerceIn(0f, 24f)
        if (fillLight == null && fillDark == null && (strokeLight == null && strokeDark == null || strokeWidth <= 0f)) {
            return null
        }
        return FestiveVectorLayer(
            pathData = pathData,
            fillLightArgb = fillLight,
            fillEndLightArgb = fillEndLight,
            fillDarkArgb = fillDark,
            fillEndDarkArgb = fillEndDark,
            gradientAngleDeg = obj.flt("gradientAngleDeg") ?: 90f,
            strokeLightArgb = strokeLight,
            strokeDarkArgb = strokeDark,
            strokeWidth = strokeWidth,
            alpha = (obj.flt("alpha") ?: 1f).coerceIn(0f, 1f),
        )
    }

    private fun parseParticlesOrNull(obj: JsonObject): FestiveParticleSpec? {
        val count = (obj.int("count") ?: 0).coerceIn(0, MAX_PARTICLE_COUNT)
        if (count <= 0) return null
        val minSize = (obj.flt("minSizeDp") ?: 4f).coerceIn(2f, 20f)
        val maxSize = (obj.flt("maxSizeDp") ?: 10f).coerceIn(minSize, 24f)
        val minSpeed = (obj.flt("minSpeedDpPerSec") ?: 14f).coerceIn(4f, 80f)
        val maxSpeed = (obj.flt("maxSpeedDpPerSec") ?: 36f).coerceIn(minSpeed, 120f)
        val minAL = (obj.flt("minAlphaLight") ?: 0.4f).coerceIn(0.05f, 1f)
        val maxAL = (obj.flt("maxAlphaLight") ?: 0.85f).coerceIn(minAL, 1f)
        val minAD = (obj.flt("minAlphaDark") ?: 0.35f).coerceIn(0.05f, 1f)
        val maxAD = (obj.flt("maxAlphaDark") ?: 0.8f).coerceIn(minAD, 1f)
        val lightColors = parseColorList(obj["colorsLight"]).ifEmpty { listOf(0xFFFFFFFF.toInt()) }
        val darkColors = parseColorList(obj["colorsDark"]).ifEmpty { lightColors }
        return FestiveParticleSpec(
            preset = FestiveParticlePreset.fromWire(obj.str("preset")),
            count = count,
            direction = FestiveParticleDirection.fromWire(obj.str("direction")),
            minSizeDp = minSize,
            maxSizeDp = maxSize,
            minSpeedDpPerSec = minSpeed,
            maxSpeedDpPerSec = maxSpeed,
            swayAmplitudeDp = (obj.flt("swayAmplitudeDp") ?: 12f).coerceIn(0f, 40f),
            swayFrequencyHz = (obj.flt("swayFrequencyHz") ?: 0.32f).coerceIn(0.05f, 2f),
            minAlphaLight = minAL,
            maxAlphaLight = maxAL,
            minAlphaDark = minAD,
            maxAlphaDark = maxAD,
            colorsLightArgb = lightColors,
            colorsDarkArgb = darkColors,
        )
    }

    private fun parseColorList(elem: JsonElement?): List<Int> =
        (elem as? JsonArray)?.mapNotNull { parseHexColorOrNull(it.strOrNull()) }.orEmpty()

    /** Parses `#RRGGBB` or `#AARRGGBB` without relying on Android `Color.parseColor` (pure JVM). */
    fun parseHexColorOrNull(raw: String?): Int? {
        val text = raw?.trim() ?: return null
        if (!text.startsWith("#")) return null
        val hex = text.substring(1)
        return when (hex.length) {
            6 -> hex.toLongOrNull(16)?.let { (0xFF000000L or it).toInt() }
            8 -> hex.toLongOrNull(16)?.toInt()
            else -> null
        }
    }

    private fun parseLocalDateOrNull(raw: String): LocalDate? =
        runCatching { LocalDate.parse(raw.trim()) }.getOrNull()

    private fun JsonObject.str(key: String): String? = this[key]?.strOrNull()
    private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull
    private fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.longOrNull
    private fun JsonObject.flt(key: String): Float? = (this[key] as? JsonPrimitive)?.floatOrNull
    private fun JsonObject.bool(key: String): Boolean? = (this[key] as? JsonPrimitive)?.booleanOrNull
    private fun JsonElement.strOrNull(): String? = (this as? JsonPrimitive)?.contentOrNull
}
