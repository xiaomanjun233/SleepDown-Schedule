package com.xiaomanjun.sleepdownschedule.feature.agent

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import androidx.core.content.edit
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import com.xiaomanjun.sleepdownschedule.core.legal.OnboardingConsentStore
import com.xiaomanjun.sleepdownschedule.data.preferences.DayAgentPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.OffsetDateTime
import kotlin.math.roundToInt

private const val DayAgentWeatherCacheMillis = 30 * 60 * 1000L
private const val WeatherTimeoutMillis = 8_000
private const val XiaomiWeatherBaseUrl = "https://weatherapi.market.xiaomi.com/wtr-v3/"
private const val XiaomiWeatherAppKey = "weather20151024"
private const val XiaomiWeatherSign = "zUFJoAR2ZVrDy1vF3D07"
private const val OpenMeteoForecastUrl = "https://api.open-meteo.com/v1/forecast"

internal fun isDayAgentWeatherCacheFresh(fetchedAt: Long, now: Long): Boolean {
    if (fetchedAt <= 0L) return false
    return now - fetchedAt in 0L..DayAgentWeatherCacheMillis
}

object DayAgentWeatherStore {
    private const val Prefs = "day_agent_weather"

    fun load(context: Context): AgentWeatherSnapshot? {
        val prefs = context.getSharedPreferences(Prefs, Context.MODE_PRIVATE)
        val fetchedAt = prefs.getLong("fetched_at", 0L)
        if (!isDayAgentWeatherCacheFresh(fetchedAt, System.currentTimeMillis())) return null
        val summary = prefs.getString("summary", null) ?: return null
        return AgentWeatherSnapshot(
            summary = summary,
            temperature = prefs.getInt("temperature", 0),
            apparentTemperature = prefs.getInt("apparent_temperature", 0),
            precipitationProbability = prefs.getInt("precipitation_probability", 0),
            windSpeed = prefs.getInt("wind_speed", 0),
            fetchedAt = fetchedAt
        )
    }

    fun save(context: Context, weather: AgentWeatherSnapshot) {
        context.getSharedPreferences(Prefs, Context.MODE_PRIVATE).edit {
                putLong("fetched_at", weather.fetchedAt)
                .putString("summary", weather.summary)
                .putInt("temperature", weather.temperature)
                .putInt("apparent_temperature", weather.apparentTemperature)
                .putInt("precipitation_probability", weather.precipitationProbability)
                .putInt("wind_speed", weather.windSpeed)
            }
    }

}

class DayAgentWeatherRepository(private val context: Context) {
    fun hasLocationPermission(): Boolean = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_COARSE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED

    suspend fun getWeather(forceRefresh: Boolean = false): AgentWeatherSnapshot? = withContext(Dispatchers.IO) {
        // Without privacy consent only the locally cached snapshot may be shown; no weather request.
        val consent = OnboardingConsentStore.currentConsent(context)
        fun allowed() = consent() && DayAgentPreferences.isWeatherEnabled(context) && hasLocationPermission()
        if (!allowed()) {
            return@withContext if (forceRefresh) null else DayAgentWeatherStore.load(context)
        }
        if (!forceRefresh) DayAgentWeatherStore.load(context)?.let { return@withContext it }
        runCatching {
            val location = lastKnownLocation()
            val coordinates = location?.let { it.latitude to it.longitude } ?: return@runCatching null
            val weather = fetchMultiSourceWeather(coordinates.first, coordinates.second, ::allowed) ?: return@runCatching null
            if (!allowed()) return@runCatching null
            DayAgentWeatherStore.save(context, weather)
            weather
        }.getOrNull()
    }

    @SuppressLint("MissingPermission")
    private fun lastKnownLocation(): Location? {
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        return manager.getProviders(true)
            .mapNotNull { provider -> runCatching { manager.getLastKnownLocation(provider) }.getOrNull() }
            .maxByOrNull { it.time }
    }

    private suspend fun fetchMultiSourceWeather(latitude: Double, longitude: Double, allowed: () -> Boolean): AgentWeatherSnapshot? =
        coroutineScope {
            val now = System.currentTimeMillis()
            val xiaomiTask = async { runCatching { fetchXiaomiWeather(latitude, longitude, now, allowed) }.getOrNull() }
            val openMeteoTask = async { if (allowed()) runCatching { fetchOpenMeteoWeather(latitude, longitude) }.getOrNull() else null }
            mergeWeatherReadings(xiaomiTask.await(), openMeteoTask.await(), now)
        }

    private fun fetchXiaomiWeather(latitude: Double, longitude: Double, fetchedAt: Long, allowed: () -> Boolean): WeatherReading? {
        if (!allowed()) return null
        val locateUrl = "${XiaomiWeatherBaseUrl}location/city/geo" +
            "?latitude=$latitude&longitude=$longitude&locale=zh_cn" +
            "&appKey=$XiaomiWeatherAppKey&sign=$XiaomiWeatherSign"
        val locationKey = parseXiaomiLocationKey(httpGet(locateUrl)) ?: return null
        if (!allowed()) return null
        val encodedKey = URLEncoder.encode(locationKey, Charsets.UTF_8.name())
        val forecastUrl = "${XiaomiWeatherBaseUrl}weather/all" +
            "?latitude=$latitude&longitude=$longitude&isLocated=false" +
            "&locationKey=$encodedKey&days=2&locale=zh_cn&isGlobal=false" +
            "&appKey=$XiaomiWeatherAppKey&sign=$XiaomiWeatherSign"
        return parseXiaomiWeatherReading(httpGet(forecastUrl), fetchedAt)
    }

    private fun fetchOpenMeteoWeather(latitude: Double, longitude: Double): WeatherReading? {
        val url = "$OpenMeteoForecastUrl?latitude=$latitude&longitude=$longitude" +
            "&current=temperature_2m,apparent_temperature,weather_code,wind_speed_10m,is_day" +
            "&hourly=precipitation_probability&forecast_hours=24&timezone=auto&wind_speed_unit=ms"
        return parseOpenMeteoWeatherReading(httpGet(url))
    }
}

internal data class WeatherReading(
    val condition: String,
    val temperature: Int,
    val apparentTemperature: Int? = null,
    val precipitationProbability: Int? = null,
    val windSpeed: Int? = null
)

internal fun mergeWeatherReadings(
    primary: WeatherReading?,
    fallback: WeatherReading?,
    fetchedAt: Long = System.currentTimeMillis()
): AgentWeatherSnapshot? {
    val base = primary ?: fallback ?: return null
    val other = if (primary != null) fallback else null
    val condition = base.condition.ifBlank { other?.condition.orEmpty() }.ifBlank { "天气情况未知" }
    val apparent = base.apparentTemperature ?: other?.apparentTemperature ?: base.temperature
    val probability = (base.precipitationProbability ?: other?.precipitationProbability ?: 0).coerceIn(0, 100)
    val wind = (base.windSpeed ?: other?.windSpeed ?: 0).coerceAtLeast(0)
    val summary = "${condition}，${base.temperature}°C，体感 ${apparent}°C，降雨概率 ${probability}%"
    return AgentWeatherSnapshot(
        summary = summary,
        temperature = base.temperature,
        apparentTemperature = apparent,
        precipitationProbability = probability,
        windSpeed = wind,
        fetchedAt = fetchedAt
    )
}

internal fun parseXiaomiLocationKey(payload: String): String? {
    val array = DayAgentJson.parseToJsonElement(payload) as? JsonArray ?: return null
    return array.firstOrNull()?.jsonObject?.get("locationKey")?.jsonPrimitive?.contentOrNull
        ?.trim()
        ?.takeIf { it.isNotEmpty() && ':' in it }
}

internal fun parseXiaomiWeatherReading(
    payload: String,
    fetchedAt: Long = System.currentTimeMillis()
): WeatherReading? {
    val root = DayAgentJson.parseToJsonElement(payload) as? JsonObject ?: return null
    val current = root["current"]?.jsonObject ?: return null
    val temperature = current.unitDouble("temperature")?.roundToInt() ?: return null
    val apparent = current.unitDouble("feelsLike")?.roundToInt()
    val windMs = current["wind"]?.jsonObject?.unitDouble("speed")?.let { (it / 3.6).roundToInt() }
    val probability = root["forecastDaily"]?.jsonObject
        ?.get("precipitationProbability")?.jsonObject
        ?.get("value")?.jsonArray
        ?.firstOrNull()?.jsonPrimitive?.contentOrNull
        ?.toDoubleOrNull()?.roundToInt()?.coerceIn(0, 100)
    val isDay = resolveXiaomiIsDay(root, fetchedAt)
    val rawCode = current["weather"]?.jsonPrimitive?.contentOrNull?.trim()
    val condition = formatChinaWeatherCondition(rawCode, isDay)
    return WeatherReading(
        condition = condition,
        temperature = temperature,
        apparentTemperature = apparent,
        precipitationProbability = probability,
        windSpeed = windMs
    )
}

private fun resolveXiaomiIsDay(root: JsonObject, nowMillis: Long): Boolean? {
    val sun = root["forecastDaily"]?.jsonObject
        ?.get("sunRiseSet")?.jsonObject
        ?.get("value")?.jsonArray
        ?.firstOrNull()?.jsonObject ?: return null
    val rise = sun["from"]?.jsonPrimitive?.contentOrNull?.let(::parseOffsetMillis) ?: return null
    val set = sun["to"]?.jsonPrimitive?.contentOrNull?.let(::parseOffsetMillis) ?: return null
    return nowMillis in rise until set
}

private fun parseOffsetMillis(raw: String): Long? =
    runCatching { OffsetDateTime.parse(raw).toInstant().toEpochMilli() }.getOrNull()
        ?: runCatching { Instant.parse(raw).toEpochMilli() }.getOrNull()

private fun JsonObject.unitDouble(key: String): Double? =
    get(key)?.jsonObject?.get("value")?.jsonPrimitive?.contentOrNull?.trim()?.toDoubleOrNull()

private fun formatChinaWeatherCondition(code: String?, isDay: Boolean?): String = when (code) {
    "0" -> if (isDay == false) "CLEAR_NIGHT" else "晴"
    "1" -> "多云"
    "2" -> "阴"
    "3" -> "阵雨"
    "4" -> "雷阵雨"
    "5" -> "雷阵雨伴有冰雹"
    "6" -> "雨夹雪"
    "7" -> "小雨"
    "8" -> "中雨"
    "9" -> "大雨"
    "10" -> "暴雨"
    "11" -> "大暴雨"
    "12" -> "特大暴雨"
    "13" -> "阵雪"
    "14" -> "小雪"
    "15" -> "中雪"
    "16" -> "大雪"
    "17" -> "暴雪"
    "18", "32", "49", "57", "58" -> "雾"
    "19" -> "冻雨"
    "20", "31" -> "沙尘暴"
    "21" -> "小到中雨"
    "22" -> "中到大雨"
    "23" -> "大到暴雨"
    "24" -> "暴雨到大暴雨"
    "25" -> "大暴雨到特大暴雨"
    "26" -> "小到中雪"
    "27" -> "中到大雪"
    "28" -> "大到暴雪"
    "29" -> "浮尘"
    "30" -> "扬沙"
    "53", "54", "55", "56" -> "霾"
    "301" -> "雨"
    "302" -> "雪"
    else -> "天气情况未知"
}

internal fun parseOpenMeteoWeatherReading(payload: String): WeatherReading? {
    val root = DayAgentJson.parseToJsonElement(payload) as? JsonObject ?: return null
    val current = root["current"]?.jsonObject ?: return null
    val temperature = current["temperature_2m"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()?.roundToInt()
        ?: return null
    val apparent = current["apparent_temperature"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()?.roundToInt()
    val wind = current["wind_speed_10m"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()?.roundToInt()
    val code = current["weather_code"]?.jsonPrimitive?.intOrNull
    val isDay = current["is_day"]?.jsonPrimitive?.intOrNull?.let { it != 0 }
    val probability = root["hourly"]?.jsonObject
        ?.get("precipitation_probability")?.jsonArray
        ?.firstOrNull()?.jsonPrimitive?.contentOrNull
        ?.toDoubleOrNull()?.roundToInt()?.coerceIn(0, 100)
    return WeatherReading(
        condition = formatWmoWeatherCondition(code, isDay),
        temperature = temperature,
        apparentTemperature = apparent,
        precipitationProbability = probability,
        windSpeed = wind
    )
}

private fun formatWmoWeatherCondition(code: Int?, isDay: Boolean?): String = when (code) {
    0 -> if (isDay == false) "CLEAR_NIGHT" else "晴"
    1 -> "晴间多云"
    2 -> "多云"
    3 -> "阴"
    45, 48 -> "雾"
    51, 53, 55 -> "毛毛雨"
    56, 57 -> "冻毛毛雨"
    61 -> "小雨"
    63 -> "中雨"
    65 -> "大雨"
    66, 67 -> "冻雨"
    71 -> "小雪"
    73 -> "中雪"
    75 -> "大雪"
    77 -> "米雪"
    80, 81, 82 -> "阵雨"
    85, 86 -> "阵雪"
    95 -> "雷暴"
    96, 99 -> "雷暴伴有冰雹"
    else -> "天气情况未知"
}

internal fun parseApiZeroWeatherPayload(
    payload: String,
    fetchedAt: Long = System.currentTimeMillis()
): AgentWeatherSnapshot? {
    val root = DayAgentJson.parseToJsonElement(payload).jsonObject
    if (root["code"]?.jsonPrimitive?.intOrNull != 0) return null
    val data = root["data"]?.jsonObject ?: return null
    val current = data["summary"]?.jsonObject ?: return null
    val temperature = current["temperature"]?.jsonPrimitive?.content
        ?.toDoubleOrNull()?.toInt() ?: return null
    val apparent = current["apparent_temperature"]?.jsonPrimitive?.content
        ?.toDoubleOrNull()?.toInt() ?: temperature
    val wind = current["wind"]?.jsonObject
        ?.get("speed_ms")?.jsonPrimitive?.content?.toDoubleOrNull()?.toInt() ?: 0
    val probability = data["hourly"]?.jsonObject
        ?.get("precipitation")?.jsonArray
        ?.firstOrNull()?.jsonObject
        ?.get("probability")?.jsonPrimitive?.intOrNull ?: 0
    val skyCondition = current["skycon"]?.jsonPrimitive?.contentOrNull
        ?.takeIf { it.isNotBlank() } ?: "天气情况未知"
    val summary = "$skyCondition，${temperature}°C，体感 ${apparent}°C，降雨概率 ${probability}%"
    return AgentWeatherSnapshot(
        summary,
        temperature,
        apparent,
        probability.coerceIn(0, 100),
        wind,
        fetchedAt
    )
}

private fun HttpURLConnection.readResponse(): String {
    val code = responseCode
    check(code in 200..299) { "天气请求失败 ($code)" }
    return inputStream.bufferedReader().use { it.readText() }
}

private fun httpGet(url: String): String {
    val connection = URL(url).openConnection() as HttpURLConnection
    connection.instanceFollowRedirects = false
    connection.connectTimeout = WeatherTimeoutMillis
    connection.readTimeout = WeatherTimeoutMillis
    connection.setRequestProperty("Accept", "application/json")
    return try {
        connection.readResponse()
    } finally {
        connection.disconnect()
    }
}
