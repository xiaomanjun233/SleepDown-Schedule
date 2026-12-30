package com.xiaomanjun.sleepdownschedule.domain.campus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class CampusPackParserTest {
    @Test fun portalAndCurrentPathCookiesAreIsolatedFromSingleSignOn() {
        val entry = "https://portal.example.edu/"
        val cookies = mapOf(
            entry to "site=en; session=old",
            "${entry}path/" to "session=new; token=abc==",
            "https://sso.example.edu/" to "sso=unrelated"
        )
        assertEquals("site=en; session=new; token=abc==", campusPortalCookies(entry, "${entry}path/", cookies::get))
        assertEquals("site=en; session=old", campusPortalCookies(entry, "https://sso.example.edu/", cookies::get))
        assertEquals(null, campusPortalCookies("https://another.example.edu/", entry, cookies::get))
        assertEquals("西南大学", campusSchoolKey("西南大学融合门户"))
        assertEquals("西南大学", campusSchoolKey("西南大学"))
        assertEquals("临沂大学", campusSchoolKey("临沂大学教务（新版 WebVPN）"))
        assertEquals("福建农林大学金山学院", campusSchoolKey("福建农林大学金山学院"))
    }

    @Test fun rejectsInvalidIdsPathsAndHigherProtocolVersions() {
        val futureCatalogue = CampusPackParser.parseCatalogue("""{"protocol_version":9,"packs":[]}""")
        assertEquals(9, futureCatalogue.protocolVersion)
        assertTrue(futureCatalogue.packs.isEmpty())

        val badPack = """
            {
              "protocol_version": 2,
              "id": "../evil",
              "version": "1.0.0",
              "capabilities": []
            }
        """.trimIndent()
        val failed = runCatching { CampusPackParser.parsePack(badPack) }.isFailure
        assertTrue(failed)
    }

    @Test fun parsesAllDownloadedUpstreamPacksWhenFixturePresent() {
        val configured = System.getenv("CAMPUS_PACK_FIXTURES")?.takeIf { it.isNotBlank() }
        val fixtureRoot = File(configured ?: "../tmp/campus-packs-fixture")
        val indexFile = File(fixtureRoot, "index.json")
        assumeTrue("Optional campus catalogue fixtures unavailable", configured != null || indexFile.isFile)
        assertTrue("Missing index.json in CAMPUS_PACK_FIXTURES", indexFile.isFile)
        val catalogue = CampusPackParser.parseCatalogue(indexFile.readText(Charsets.UTF_8), downloaded = true)
        assertEquals(2, catalogue.protocolVersion)
        assertTrue(catalogue.packs.isNotEmpty())
        catalogue.packs.forEach { summary ->
            val packFile = File(fixtureRoot, summary.path)
            assertTrue("Missing pack fixture: ${summary.path}", packFile.isFile)
            val pack = CampusPackParser.parsePack(packFile.readText(Charsets.UTF_8), downloaded = true)
            assertEquals(summary.id, pack.id)
            assertEquals(summary.version, pack.version)
            assertEquals(summary.category, pack.category)
            summary.extension?.let { extension ->
                val content = fixtureRoot.resolve(extension.path).readText()
                val services = CampusPackParser.parseExtension(content, pack, extension)
                assertEquals(extension.capabilities.toSet(), services.services.map { it.id }.toSet())
            }
            if (summary.capabilities.isNotEmpty()) {
                assertEquals(summary.id, summary.capabilities.map { it.id }.toSet(), pack.capabilities.map { it.id }.toSet())
            }
            val fields = pack.fields.associate { it.key to it.defaultValue }
            val entry = pack.browserEntry(fields)
            val declared = pack.webLogin?.entry ?: pack.portalField()?.defaultValue.orEmpty()
            if (!pack.usesCookieField || declared.isBlank()) {
                assertEquals(null, entry)
            } else {
                assertEquals(declared, entry)
            }
            assertTrue("Pack ${pack.id} must declare timetable", pack.timetableCapability() != null)
        }
    }
}
