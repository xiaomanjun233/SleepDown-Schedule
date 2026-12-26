package com.xiaomanjun.sleepdownschedule.feature.importing.web

import android.net.http.SslError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EduSslErrorCoordinatorTest {
    @Test
    fun hostKeyNormalizesCaseDefaultPortAndUnencodedQuery() {
        assertEquals(
            "jwxt.example.edu.cn",
            EduSslErrorCoordinator.eduSslHostKey("https://JWXT.Example.edu.cn:443/path?name=张三|1")
        )
        assertEquals(
            "jwxt.example.edu.cn:8443",
            EduSslErrorCoordinator.eduSslHostKey("https://jwxt.example.edu.cn:8443/login")
        )
        assertEquals(
            "[::1]:8443",
            EduSslErrorCoordinator.eduSslHostKey("https://[::1]:8443/test")
        )
        assertNull(EduSslErrorCoordinator.eduSslHostKey("about:blank"))
        assertNull(EduSslErrorCoordinator.eduSslHostKey(null))
    }

    @Test
    fun coalescesSameHostProceedsAllAndRemembersForSession() {
        val coordinator = EduSslErrorCoordinator()
        var proceeded = 0
        var cancelled = 0

        coordinator.onReceivedSslError(
            url = "https://jw.example.edu.cn/login",
            fallbackUrl = null,
            primaryError = SslError.SSL_UNTRUSTED,
            proceed = { proceeded++ },
            cancel = { cancelled++ },
        )
        coordinator.onReceivedSslError(
            url = "https://JW.EXAMPLE.EDU.CN/static/app.js",
            fallbackUrl = null,
            primaryError = SslError.SSL_UNTRUSTED,
            proceed = { proceeded++ },
            cancel = { cancelled++ },
        )

        assertEquals("jw.example.edu.cn", coordinator.activePrompt?.hostKey)
        assertEquals(0, proceeded)
        assertEquals(0, cancelled)

        coordinator.proceedActive()
        assertNull(coordinator.activePrompt)
        assertEquals(2, proceeded)
        assertEquals(0, cancelled)

        // Subsequent requests to the same host proceed without showing another dialog.
        coordinator.onReceivedSslError(
            url = "https://jw.example.edu.cn/kb",
            fallbackUrl = null,
            primaryError = SslError.SSL_UNTRUSTED,
            proceed = { proceeded++ },
            cancel = { cancelled++ },
        )
        assertNull(coordinator.activePrompt)
        assertEquals(3, proceeded)
        assertEquals(0, cancelled)
    }

    @Test
    fun queuesDistinctHostsAndCancelsWithoutTrusting() {
        val coordinator = EduSslErrorCoordinator()
        val events = mutableListOf<String>()

        coordinator.onReceivedSslError(
            url = "https://a.edu.cn/1",
            fallbackUrl = null,
            primaryError = SslError.SSL_EXPIRED,
            proceed = { events += "proceed-a" },
            cancel = { events += "cancel-a" },
        )
        coordinator.onReceivedSslError(
            url = "https://b.edu.cn/2",
            fallbackUrl = null,
            primaryError = SslError.SSL_IDMISMATCH,
            proceed = { events += "proceed-b" },
            cancel = { events += "cancel-b" },
        )

        assertEquals("a.edu.cn", coordinator.activePrompt?.hostKey)
        coordinator.cancelActive()
        assertEquals(listOf("cancel-a"), events)
        assertEquals("b.edu.cn", coordinator.activePrompt?.hostKey)

        // Disposal cancels remaining pending handlers cleanly.
        coordinator.cancelAll()
        assertNull(coordinator.activePrompt)
        assertEquals(listOf("cancel-a", "cancel-b"), events)

        // Cancelled host is not remembered as trusted.
        coordinator.onReceivedSslError(
            url = "https://a.edu.cn/3",
            fallbackUrl = null,
            primaryError = SslError.SSL_EXPIRED,
            proceed = { events += "proceed-a2" },
            cancel = { events += "cancel-a2" },
        )
        assertEquals("a.edu.cn", coordinator.activePrompt?.hostKey)
    }
}
