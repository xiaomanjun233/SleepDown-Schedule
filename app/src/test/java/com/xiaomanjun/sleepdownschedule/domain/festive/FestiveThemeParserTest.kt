package com.xiaomanjun.sleepdownschedule.domain.festive

import com.xiaomanjun.sleepdownschedule.model.festive.FestiveCornerOrnamentSpec
import com.xiaomanjun.sleepdownschedule.model.festive.FestiveDateSchedule
import com.xiaomanjun.sleepdownschedule.model.festive.FestiveDockTrimSpec
import com.xiaomanjun.sleepdownschedule.model.festive.FestiveParticleDirection
import com.xiaomanjun.sleepdownschedule.model.festive.FestiveParticlePreset
import com.xiaomanjun.sleepdownschedule.model.festive.FestivePlusTrimSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FestiveThemeParserTest {

    @Test
    fun parsesValidIndexAndIgnoresMalformedEntries() {
        val raw = """
            {
              "protocolVersion": 1,
              "revision": 20261225,
              "refreshIntervalHours": 24,
              "holidays": [
                {
                  "id": "christmas",
                  "nameZh": "圣诞节",
                  "nameEn": "Christmas",
                  "version": 2,
                  "path": "themes/christmas.json",
                  "priority": 10,
                  "schedule": {
                    "type": "solar_range",
                    "startMonth": 12, "startDay": 23,
                    "endMonth": 12, "endDay": 26
                  }
                },
                {
                  "id": "../evil",
                  "nameZh": "bad",
                  "path": "themes/../evil.json",
                  "schedule": { "type": "solar_range", "startMonth": 1, "startDay": 1, "endMonth": 1, "endDay": 2 }
                },
                {
                  "id": "mismatch",
                  "nameZh": "bad path",
                  "path": "themes/other.json",
                  "schedule": { "type": "solar_range", "startMonth": 1, "startDay": 1, "endMonth": 1, "endDay": 2 }
                }
              ]
            }
        """.trimIndent()

        val index = FestiveThemeParser.parseIndex(raw)
        assertEquals(1, index.protocolVersion)
        assertEquals(20261225L, index.revision)
        assertEquals(1, index.holidays.size)
        val christmas = index.holidays.single()
        assertEquals("christmas", christmas.id)
        assertEquals("圣诞节", christmas.nameZh)
        assertEquals("Christmas", christmas.nameEn)
        assertEquals(FestiveDateSchedule.SolarRange(12, 23, 12, 26), christmas.schedule)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsUnsupportedProtocolVersion() {
        FestiveThemeParser.parseIndex("""{"protocolVersion": 2, "holidays": []}""")
    }

    @Test
    fun parsesComposedChristmasThemeAndClampsUnsafeValues() {
        val raw = """
            {
              "protocolVersion": 1,
              "id": "christmas",
              "version": 3,
              "nameZh": "圣诞节",
              "nameEn": "Christmas",
              "accentLight": "#D93829",
              "accentDark": "#FF6B5B",
              "assistantCorner": {
                "kind": "image",
                "asset": "assets/christmas_corner.webp",
                "widthDp": 54,
                "heightDp": 54,
                "offsetXDp": -14,
                "offsetYDp": -20,
                "rotationDeg": -8
              },
              "dockTopTrim": {
                "kind": "composed_dock",
                "rim": {
                  "heightDp": 18,
                  "overhangTopDp": 7.5,
                  "insetHorizontalDp": 4,
                  "viewBoxWidth": 232,
                  "viewBoxHeight": 20,
                  "layers": [
                    { "pathData": "M 0 10 L 232 10 L 232 20 L 0 20 Z", "fillLight": "#FFFFFF", "fillDark": "#EBF4FF" }
                  ]
                },
                "accents": [
                  {
                    "asset": "assets/christmas_tree.webp",
                    "anchorXRatio": 0.14,
                    "widthDp": 32,
                    "heightDp": 36,
                    "offsetYDp": -28
                  },
                  {
                    "asset": "assets/../traversal.webp",
                    "anchorXRatio": 0.5,
                    "widthDp": 24,
                    "heightDp": 24,
                    "offsetYDp": -10
                  }
                ]
              },
              "dockPlusTrim": {
                "kind": "vector",
                "heightDp": 14,
                "overhangTopDp": 5.5,
                "insetHorizontalDp": 3,
                "viewBoxWidth": 56,
                "viewBoxHeight": 16,
                "layers": [
                  { "pathData": "M 4 12 L 52 12 L 52 16 L 4 16 Z", "fillLight": "#FFFFFF" }
                ]
              },
              "particles": {
                "preset": "snowflake",
                "count": 999,
                "direction": "fall",
                "minSizeDp": 3,
                "maxSizeDp": 9,
                "colorsLight": ["#CCFFFFFF", "#E6EEF8FF"],
                "colorsDark": ["#E6FFFFFF"]
              }
            }
        """.trimIndent()

        val pack = FestiveThemeParser.parseThemePack(raw)
        assertEquals("christmas", pack.id)
        assertEquals(0xFFD93829.toInt(), pack.accentLightArgb)
        assertEquals(0xFFFF6B5B.toInt(), pack.accentDarkArgb)

        val corner = pack.assistantCorner as FestiveCornerOrnamentSpec.Image
        assertEquals("assets/christmas_corner.webp", corner.asset)
        assertEquals(54f, corner.widthDp, 0.01f)

        val dock = pack.dockTopTrim as FestiveDockTrimSpec.Composed
        assertEquals(1, dock.accents.size)
        assertEquals("assets/christmas_tree.webp", dock.accents.single().asset)

        assertTrue(pack.dockPlusTrim is FestivePlusTrimSpec.Vector)

        val particles = pack.particles
        assertNotNull(particles)
        assertEquals(FestiveParticlePreset.SNOWFLAKE, particles!!.preset)
        assertEquals(FestiveParticleDirection.FALL, particles.direction)
        assertEquals(32, particles.count)
        assertEquals(0xCCFFFFFF.toInt(), particles.colorsLightArgb.first())

        val referenced = pack.referencedAssets().map { it.first }
        assertEquals(listOf("assets/christmas_corner.webp", "assets/christmas_tree.webp"), referenced)
    }

    @Test
    fun rejectsUnsafeIdsAndAssetPaths() {
        assertTrue(FestiveThemeParser.isValidId("spring_festival"))
        assertFalse(FestiveThemeParser.isValidId("../spring"))
        assertFalse(FestiveThemeParser.isValidId("SpringFestival"))
        assertTrue(FestiveThemeParser.isValidAssetPath("assets/christmas_tree.webp"))
        assertFalse(FestiveThemeParser.isValidAssetPath("assets/sub/tree.webp"))
        assertFalse(FestiveThemeParser.isValidAssetPath("themes/christmas.json"))
        assertNull(FestiveThemeParser.parseHexColorOrNull("red"))
        assertEquals(0x80112233.toInt(), FestiveThemeParser.parseHexColorOrNull("#80112233"))
    }
}
