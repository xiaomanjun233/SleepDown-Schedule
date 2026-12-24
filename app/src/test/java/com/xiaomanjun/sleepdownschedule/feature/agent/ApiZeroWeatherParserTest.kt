package com.xiaomanjun.sleepdownschedule.feature.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ApiZeroWeatherParserTest {
    @Test
    fun parsesCurrentSummaryAndFirstHourlyProbability() {
        val result = parseApiZeroWeatherPayload(
            payload = """
                {
                  "code": 0,
                  "data": {
                    "summary": {
                      "skycon": "阴",
                      "temperature": 22.3,
                      "apparent_temperature": 24.4,
                      "wind": { "speed_ms": 5.4 }
                    },
                    "hourly": {
                      "precipitation": [
                        { "datetime": "2026-08-25T22:00+08:00", "probability": 70 }
                      ]
                    }
                  }
                }
            """.trimIndent(),
            fetchedAt = 123L
        )

        requireNotNull(result)
        assertEquals("阴，22°C，体感 24°C，降雨概率 70%", result.summary)
        assertEquals(22, result.temperature)
        assertEquals(24, result.apparentTemperature)
        assertEquals(70, result.precipitationProbability)
        assertEquals(5, result.windSpeed)
        assertEquals(123L, result.fetchedAt)
    }

    @Test
    fun rejectsNonSuccessEnvelope() {
        assertNull(parseApiZeroWeatherPayload("""{"code": 429, "data": {}}"""))
    }

    @Test
    fun parsesXiaomiLocationAndWeatherIncludingNightClearAndWindConversion() {
        val locationKey = parseXiaomiLocationKey(
            """[{"locationKey":"weathercn:101011600","name":"东城区"}]"""
        )
        assertEquals("weathercn:101011600", locationKey)

        val nightMs = java.time.OffsetDateTime.parse("2026-12-23T21:00:00+08:00").toInstant().toEpochMilli()
        val reading = parseXiaomiWeatherReading(
            payload = """
                {
                  "current": {
                    "temperature": {"value": "-1.2"},
                    "feelsLike": {"value": "-3.8"},
                    "weather": "0",
                    "wind": {"speed": {"value": "7.2"}}
                  },
                  "forecastDaily": {
                    "precipitationProbability": {"value": ["0", "20"]},
                    "sunRiseSet": {"value": [{"from": "2026-12-23T07:33:00+08:00", "to": "2026-12-23T16:53:00+08:00"}]}
                  }
                }
            """.trimIndent(),
            fetchedAt = nightMs
        )
        requireNotNull(reading)
        assertEquals("CLEAR_NIGHT", reading.condition)
        assertEquals(-1, reading.temperature)
        assertEquals(-4, reading.apparentTemperature)
        assertEquals(0, reading.precipitationProbability)
        assertEquals(2, reading.windSpeed)
    }

    @Test
    fun parsesOpenMeteoAndMergesFallbackFieldsOnlyWhenPrimaryMissing() {
        val fallback = parseOpenMeteoWeatherReading(
            """
                {
                  "current": {
                    "temperature_2m": 18.6,
                    "apparent_temperature": 17.4,
                    "weather_code": 61,
                    "wind_speed_10m": 3.4,
                    "is_day": 1
                  },
                  "hourly": { "precipitation_probability": [65, 40] }
                }
            """.trimIndent()
        )
        requireNotNull(fallback)
        assertEquals("小雨", fallback.condition)
        assertEquals(19, fallback.temperature)
        assertEquals(17, fallback.apparentTemperature)
        assertEquals(65, fallback.precipitationProbability)
        assertEquals(3, fallback.windSpeed)

        val partialPrimary = WeatherReading(condition = "多云", temperature = 20, precipitationProbability = 0)
        val merged = mergeWeatherReadings(partialPrimary, fallback, fetchedAt = 999L)
        requireNotNull(merged)
        assertEquals("多云，20°C，体感 17°C，降雨概率 0%", merged.summary)
        assertEquals(20, merged.temperature)
        assertEquals(17, merged.apparentTemperature)
        assertEquals(0, merged.precipitationProbability)
        assertEquals(3, merged.windSpeed)
        assertEquals(999L, merged.fetchedAt)

        val openMeteoOnly = mergeWeatherReadings(null, fallback, fetchedAt = 1000L)
        requireNotNull(openMeteoOnly)
        assertEquals("小雨，19°C，体感 17°C，降雨概率 65%", openMeteoOnly.summary)
    }
}
