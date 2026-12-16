package com.xiaomanjun.sleepdownschedule.feature.importing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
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
}
