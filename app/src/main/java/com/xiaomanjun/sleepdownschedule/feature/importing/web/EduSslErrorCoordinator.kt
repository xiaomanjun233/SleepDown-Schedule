package com.xiaomanjun.sleepdownschedule.feature.importing.web

import android.net.http.SslError
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.xiaomanjun.sleepdownschedule.R
import java.net.URI
import java.util.Locale

internal data class EduSslErrorPrompt(
    val hostKey: String,
    val displayHost: String,
    val primaryError: Int,
)

/**
 * Coordinates session-scoped user confirmation when a school portal presents an
 * untrusted HTTPS certificate in the foreground education browser.
 *
 * - Coalesces concurrent callbacks for the same host so subresources never stack
 *   duplicate dialogs or orphan [android.webkit.SslErrorHandler] instances.
 * - Remembers user approval strictly in memory for the current browser session.
 * - Cancels all pending callbacks on disposal.
 */
internal class EduSslErrorCoordinator {
    private data class PendingHandler(
        val proceed: () -> Unit,
        val cancel: () -> Unit,
    )

    private data class PendingHost(
        val prompt: EduSslErrorPrompt,
        val handlers: MutableList<PendingHandler>,
    )

    private val trustedHosts = linkedSetOf<String>()
    private val pendingByHost = linkedMapOf<String, PendingHost>()

    var activePrompt: EduSslErrorPrompt? by mutableStateOf(null)
        private set

    fun onReceivedSslError(
        url: String?,
        fallbackUrl: String?,
        primaryError: Int,
        proceed: () -> Unit,
        cancel: () -> Unit,
    ) {
        val hostKey = eduSslHostKey(url) ?: eduSslHostKey(fallbackUrl) ?: ""
        if (hostKey.isNotEmpty() && hostKey in trustedHosts) {
            proceed()
            return
        }
        val existing = pendingByHost[hostKey]
        if (existing != null) {
            existing.handlers.add(PendingHandler(proceed, cancel))
            return
        }
        val prompt = EduSslErrorPrompt(
            hostKey = hostKey,
            displayHost = hostKey.ifBlank {
                url?.trim().orEmpty().ifBlank { fallbackUrl?.trim().orEmpty() }
            },
            primaryError = primaryError,
        )
        pendingByHost[hostKey] = PendingHost(
            prompt = prompt,
            handlers = mutableListOf(PendingHandler(proceed, cancel)),
        )
        if (activePrompt == null) {
            activePrompt = prompt
        }
    }

    fun proceedActive() {
        val current = activePrompt ?: return
        val entry = pendingByHost.remove(current.hostKey)
        if (current.hostKey.isNotEmpty()) {
            trustedHosts.add(current.hostKey)
        }
        activePrompt = pendingByHost.values.firstOrNull()?.prompt
        entry?.handlers?.forEach { it.proceed() }
    }

    fun cancelActive() {
        val current = activePrompt ?: return
        val entry = pendingByHost.remove(current.hostKey)
        activePrompt = pendingByHost.values.firstOrNull()?.prompt
        entry?.handlers?.forEach { it.cancel() }
    }

    fun cancelAll() {
        val remaining = pendingByHost.values.toList()
        pendingByHost.clear()
        activePrompt = null
        remaining.forEach { entry ->
            entry.handlers.forEach { it.cancel() }
        }
    }

    companion object {
        fun eduSslHostKey(url: String?): String? {
            val trimmed = url?.trim().orEmpty()
            if (trimmed.isEmpty()) return null
            val schemeIdx = trimmed.indexOf("://")
            val authority = if (schemeIdx >= 0) {
                trimmed.substring(schemeIdx + 3)
                    .substringBefore('/')
                    .substringBefore('?')
                    .substringBefore('#')
                    .substringAfterLast('@')
                    .trim()
            } else {
                ""
            }
            if (authority.isEmpty()) return null
            val uri = runCatching { URI("https://$authority") }.getOrNull() ?: return null
            val host = uri.host?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() } ?: return null
            val port = uri.port
            return if (port > 0 && port != 443) "$host:$port" else host
        }

        fun reasonStringRes(primaryError: Int): Int = when (primaryError) {
            SslError.SSL_EXPIRED -> R.string.import_ssl_reason_expired
            SslError.SSL_NOTYETVALID -> R.string.import_ssl_reason_not_yet_valid
            SslError.SSL_IDMISMATCH -> R.string.import_ssl_reason_id_mismatch
            SslError.SSL_UNTRUSTED -> R.string.import_ssl_reason_untrusted
            SslError.SSL_DATE_INVALID -> R.string.import_ssl_reason_date_invalid
            else -> R.string.import_ssl_reason_invalid
        }
    }
}
