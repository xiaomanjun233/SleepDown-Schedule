package com.xiaomanjun.sleepdownschedule.feature.schedule.autorefresh

import com.xiaomanjun.sleepdownschedule.feature.importing.EduAdapter
import com.xiaomanjun.sleepdownschedule.feature.importing.EduSchool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest

class ShiguangApiAdapterCatalogTest {
    private fun adapter(schoolId: String, assetJsPath: String) = EduAdapter(
        EduSchool(schoolId, schoolId, schoolId), "${schoolId}_01", schoolId,
        "BACHELOR_AND_ASSOCIATE", assetJsPath, "https://school.example.edu", "", ""
    )

    @Test fun htmlCourseRequestsAreEligibleWithoutAReviewedCatalogEntry() {
        val fixtures = listOf(
            adapter("SICNU", "school.js") to """
                async function run() {
                    const html = await fetch('/student/for-std/course-table/get-data').then(r => r.text());
                    window.shiguangBridge.saveImportedCourses(JSON.stringify(parseSchedule(html)));
                }
            """.trimIndent(),
            adapter("CUP", "cup_02.js") to """
                function run() {
                    const xhr = new XMLHttpRequest();
                    xhr.open('POST', '/jsxsd/xskb/xskb_list.do', false);
                    xhr.send('xnxq01id=2026-2027-1');
                    window.shiguangBridge.saveImportedCourses(JSON.stringify(parseHtml(xhr.responseText)));
                }
            """.trimIndent(),
            adapter("HIIT", "hiit_01.js") to """
                function run() {
                    $.ajax({ url: '/jwglxt/kbcx/xskbcx_cxXsgrkb.html', success: function(res) {
                        window.shiguangBridge.saveImportedCourses(JSON.stringify(res));
                    }});
                }
            """.trimIndent()
        )
        fixtures.forEach { (candidate, source) ->
            assertTrue(
                candidate.school.id,
                ShiguangApiAdapterCatalog.isLikelyApiAdapter(candidate, source)
            )
        }
    }

    @Test fun domOnlyPagesKeepTheManualWebViewRoute() {
        val domOnlySource = """
            (function () {
                const table = document.querySelector('#kbtable');
                const courses = Array.from(table.querySelectorAll('tr')).map(parseRow);
                window.shiguangBridge.saveImportedCourses(JSON.stringify(courses));
            })();
        """.trimIndent()
        val monthlySource = """
            async function selectMonth() {
                return await window.shiguangBridgePromise.showSingleSelection('请选择要获取课程的月份', '[]', 0);
            }
            async function fetchCoursesData() {
                const month = await selectMonth();
                const res = await fetch('/api/month?m=' + month).then(r => r.json());
                window.shiguangBridge.saveImportedCourses(JSON.stringify(res));
            }
        """.trimIndent()

        val candidate = adapter("BUPT", "bupt_01.js")
        assertFalse(ShiguangApiAdapterCatalog.isLikelyApiAdapter(candidate, domOnlySource))
        val monthly = adapter("HNSF", "hnsf_02.js")
        assertFalse(ShiguangApiAdapterCatalog.isLikelyApiAdapter(monthly, monthlySource))
    }

    @Test fun monthlyAndMissingCourseRequestsAreNotUnattendedImports() {
        val candidate = adapter("NEW", "new.js")
        assertTrue(ShiguangApiAdapterCatalog.isLikelyApiAdapter(candidate,
            "const html = await fetch('/semester').then(r => r.text()); window.shiguangBridge.saveImportedCourses(html);"))
        assertFalse(ShiguangApiAdapterCatalog.isLikelyApiAdapter(candidate,
            "const rows = document.querySelectorAll('table tr'); window.shiguangBridge.saveImportedCourses(rows);"))
        assertFalse(ShiguangApiAdapterCatalog.isLikelyApiAdapter(candidate,
            "async function selectMonth() {} const html = await fetch('/course').then(r => r.text()); window.shiguangBridge.saveImportedCourses(html);"))
        assertFalse(ShiguangApiAdapterCatalog.isLikelyApiAdapter(candidate,
            "const html = await fetch('/course').then(r => r.text());"))
    }

    @Test fun debugScriptFingerprintStillRejectsChangedSource() {
        val source = "window.shiguangBridge.showToast('test');\n"
        val digest = MessageDigest.getInstance("SHA-256").digest(source.toByteArray())
            .joinToString("") { "%02x".format(it) }
        val reviewed = adapter("TEST", "test.js").copy(warehouseGeneration = digest)
        assertTrue(ShiguangApiAdapterCatalog.matchesReviewedSource(reviewed, source.replace("\n", "\r\n")))
        assertFalse(ShiguangApiAdapterCatalog.matchesReviewedSource(reviewed, source + "fetch('/changed');"))
        assertEquals(1, ShiguangApiAdapterCatalog.parseCatalog(
            listOf("TEST", "Test", "TEST", "T", "TEST_01", "Test", "BACHELOR_AND_ASSOCIATE",
                "test.js", "https://school.example.edu", "", "", digest).joinToString("\t")
        ).size)
    }

    @Test fun loginSelectionMatchesTheSchoolAndEntranceWithoutPreclassifyingEveryScript() {
        val supported = adapter("CUP", "cup_02.js")
        assertEquals(supported, ShiguangApiAdapterCatalog.find(listOf(supported), "CUP", "CUP_01"))
        assertEquals(null, ShiguangApiAdapterCatalog.find(listOf(supported), "CUP", "CUP_02"))
        assertEquals(null, ShiguangApiAdapterCatalog.find(listOf(supported), "OTHER", "CUP_01"))
    }
}
