package com.xiaomanjun.sleepdownschedule.feature.importing

import com.xiaomanjun.sleepdownschedule.domain.importing.EduAdapter
import com.xiaomanjun.sleepdownschedule.domain.importing.EduAdapterSource
import com.xiaomanjun.sleepdownschedule.domain.importing.EduSchool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class EduSchoolSearchTest {
    private val school = EduSchool("S01", "甲大学", "school", "j")
    private val primary = EduAdapter(
        school, "edu01", "正方", "SCHOOL", "", "", "Author", "本科"
    )
    private val secondary = primary.copy(
        source = EduAdapterSource.AI_DOCK, adapterId = "edu02", adapterName = "A 系统", maintainer = "Other"
    )

    @Test fun successiveQueriesKeepSourceOrderAndRestoreAllResults() {
        val search = EduSchoolSearch(listOf(secondary, primary))
        val all = search.matches("")
        assertEquals(listOf(primary, secondary), all)
        assertEquals(all, search.matches("  s01 "))
        assertEquals(listOf(secondary), search.matches("EDU02"))
        assertEquals(listOf(primary), search.matches("author"))
        assertEquals(all, search.matches("本科"))
        assertSame(all, search.matches("   "))
        val group = eduSchoolSections(all).single().schools.single()
        assertEquals(listOf(secondary, primary), group.adapters)
    }

    @Test fun pinnedToolsAndLocalSchoolsStayOutOfAlphabeticIndex() {
        val tool = primary.copy(
            school = school.copy(id = "GLOBAL_TOOLS"), category = "GENERAL_TOOL", warehouseGeneration = "self-use-v1"
        )
        val unknown = primary.copy(school = school.copy(id = "unknown", initial = ""))
        val sections = eduSchoolSections(listOf(primary, unknown, aiEduImportAdapter(), tool))
        assertEquals(listOf("ai-edu", "general-edu", "local-edu", "#", "J"), sections.map { it.key })
        assertEquals(tool, sections[1].schools.single().adapters.single())
        assertEquals(tool, sections[2].schools.single().adapters.single())
    }

    @Test fun onlyOfficialAiMaintainersCarryAiGeneratedBadge() {
        val nexio = secondary.copy(maintainer = "Nexio课程表")
        val sleepDownAi = secondary.copy(maintainer = "SleepDown课程表AI")
        val sleepDownAiLower = secondary.copy(maintainer = " sleepdown课程表ai ")
        val contributor = secondary.copy(maintainer = "huoxk")
        val blank = secondary.copy(maintainer = "")
        val shiguang = primary.copy(maintainer = "Nexio课程表")

        assertTrue(nexio.isAiGeneratedAdapter())
        assertTrue(sleepDownAi.isAiGeneratedAdapter())
        assertTrue(sleepDownAiLower.isAiGeneratedAdapter())
        assertFalse(contributor.isAiGeneratedAdapter())
        assertFalse(blank.isAiGeneratedAdapter())
        assertFalse(shiguang.isAiGeneratedAdapter())

        assertEquals("AI 生成", defaultEduAdapterBadge(nexio))
        assertEquals("AI 生成", defaultEduAdapterBadge(sleepDownAi))
        assertNull(defaultEduAdapterBadge(contributor))
        assertNull(defaultEduAdapterBadge(blank))
        assertNull(defaultEduAdapterBadge(shiguang))
    }
}
