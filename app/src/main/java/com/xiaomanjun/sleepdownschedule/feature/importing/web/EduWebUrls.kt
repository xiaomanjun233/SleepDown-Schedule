package com.xiaomanjun.sleepdownschedule.feature.importing.web

import java.net.URI
import java.util.Locale

internal fun normalizeEduUrl(input: String): String {
    val trimmed = input.trim()
    return when {
        trimmed.isBlank() ||
            trimmed.equals("http://", ignoreCase = true) ||
            trimmed.equals("https://", ignoreCase = true) -> ""
        trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
        !HostPortPrefix.containsMatchIn(trimmed) && ExplicitUriScheme.containsMatchIn(trimmed) -> ""
        else -> "https://$trimmed"
    }
}

private val HostPortPrefix = Regex(
    "^(?:\\[[^\\]]+]|localhost|[^/:?#]+\\.[^/:?#]+):\\d+(?:[/?#]|$)",
    RegexOption.IGNORE_CASE
)
private val ExplicitUriScheme = Regex("^[A-Za-z][A-Za-z0-9+.-]*:")

/** Exact origins only: sharing a vendor, parent domain or CAS login never proves a school match. */
internal fun eduOrigin(value: String): String? = runCatching {
    val uri = URI(value.trim())
    val scheme = uri.scheme?.lowercase() ?: return null
    if (scheme !in setOf("http", "https") || uri.userInfo != null) return null
    val host = uri.host?.lowercase()?.trimEnd('.') ?: return null
    val port = uri.port.takeIf { it >= 0 } ?: if (scheme == "https") 443 else 80
    "$scheme://$host:$port"
}.getOrNull()

internal fun eduWebOrigin(url: String?): String? = runCatching {
    val uri = URI(url ?: return null)
    val scheme = uri.scheme?.lowercase(Locale.ROOT)
    if (scheme != "http" && scheme != "https") return null
    val host = uri.host?.lowercase(Locale.ROOT) ?: return null
    val port = if (uri.port >= 0) uri.port else if (scheme == "https") 443 else 80
    "$scheme://$host:$port"
}.getOrNull()

/**
 * 诊断用：保留地址与参数名，丢掉 ticket / code 等一次性凭证的值。
 * 只在排查跳转链时进入 logcat，不含可直接重放的凭据。
 */
internal fun eduWebLogUrl(url: String?): String = runCatching {
    val uri = URI(url ?: return "null")
    val keys = uri.rawQuery.orEmpty().split('&')
        .map { it.substringBefore('=') }
        .filter { it.isNotBlank() }
    val suffix = if (keys.isEmpty()) "" else "?[${keys.joinToString(",")}]"
    "${uri.scheme}://${uri.host}${uri.path}$suffix"
}.getOrDefault("invalid")

private data class AuthUrlParts(
    val host: String,
    val path: String,
    val fragmentPath: String,
    val queryKeys: Set<String>
)

private fun parseAuthUrlParts(url: String?): AuthUrlParts? {
    val normalized = normalizeEduUrl(url ?: return null)
    if (normalized.isBlank()) return null
    val uri = runCatching { URI(normalized) }.getOrNull() ?: return null
    val rawFragment = uri.rawFragment.orEmpty()
    val fragmentPath = rawFragment.substringBefore('?').lowercase(Locale.ROOT)
    val fragmentQuery = rawFragment.substringAfter('?', "").lowercase(Locale.ROOT)
    val mergedQuery = listOf(uri.rawQuery.orEmpty().lowercase(Locale.ROOT), fragmentQuery)
        .filter { it.isNotBlank() }
        .joinToString("&")
    val queryKeys = mergedQuery.split('&')
        .map { it.substringBefore('=').trim() }
        .filter { it.isNotBlank() }
        .toSet()
    return AuthUrlParts(
        host = uri.host.orEmpty().lowercase(Locale.ROOT),
        path = uri.path.orEmpty().lowercase(Locale.ROOT),
        fragmentPath = fragmentPath,
        queryKeys = queryKeys
    )
}

private val OneTimeAuthTokenKeys = setOf(
    "ticket", "samlresponse", "samlart", "relaystate", "id_token", "access_token", "lt", "execution"
)

private val AuthHandshakeQueryKeys = setOf(
    "service", "redirect_uri", "cas_login", "samlrequest"
)

private val AuthProtocolPathTokens = listOf(
    "/cas/", "/oauth/", "/oauth2", "/authorize", "/connect/authorize", "/oidc/",
    "/saml", "/idp/", "/authserver", "/lyuapserver", "/tpass/", "/esc-sso",
    "/ucas-sso", "/unified-login", "/zfca/", "/am/ui/login", "/am/oauth2/",
    "/passport/v1/auth/", "/sso/", "/sso.", "/caslogin", "/zllogin", "/ddlogin",
    "/lyiotlogin", "/driotlogin", "/jziotlogin", "/callback/cas",
    "/ids/", "/uap/", "/uaa/", "/iam/"
)

private val CodeAuthPathTokens = listOf(
    "/oauth", "/cas", "/sso", "/auth", "/login", "/callback", "/oidc",
    "/am/", "/ids/", "/uap/", "/uaa/", "/iam/", "/connect/", "/portal"
)

private val AuthHostPrefixes = listOf(
    "cas.", "auth.", "authserver.", "sso.", "ids.", "iam.", "uap.", "uaa.",
    "idm.", "tysf.", "mysso.", "esc-sso.", "passport.", "webvpn.", "atrust."
)

/**
 * 携带一次性回调凭据（CAS ticket / SAML / OAuth code 等）的 URL：绝不能被重发、reload 或回退入口。
 */
internal fun eduWebHasOneTimeToken(url: String?): Boolean {
    val parts = parseAuthUrlParts(url) ?: return false
    return hasOneTimeToken(parts)
}

private fun hasOneTimeToken(parts: AuthUrlParts): Boolean {
    if (parts.queryKeys.any { it in OneTimeAuthTokenKeys }) return true
    if ("code" !in parts.queryKeys) return false
    val hasOAuthState = "state" in parts.queryKeys || "session_state" in parts.queryKeys
    if (hasOAuthState) return true
    return CodeAuthPathTokens.any { token ->
        parts.path.contains(token) || parts.fragmentPath.contains(token)
    }
}

/**
 * SSO / CAS / OAuth / SAML / WebVPN 认证握手或一次性回调地址。
 *
 * 这类地址只能由 WebView 原生网络栈按浏览器正常状态机处理：转发、自动 reload 或
 * 客户端桩页重放会打断 CSRF / Referer / Set-Cookie 链或二次消费一次性凭证，导致认证网关
 * 返回“未经授权的服务”或“未经授权的访问”。
 */
internal fun eduWebIsTransientAuthUrl(url: String?): Boolean {
    val parts = parseAuthUrlParts(url) ?: return false
    if (hasOneTimeToken(parts)) return true
    if (parts.queryKeys.any { it in AuthHandshakeQueryKeys }) return true
    val routes = listOf(parts.path, parts.fragmentPath)
    if (routes.any { route ->
            route.endsWith("/cas") || AuthProtocolPathTokens.any { route.contains(it) }
        }
    ) {
        return true
    }
    val isAuthHost = AuthHostPrefixes.any { parts.host.startsWith(it) } ||
        parts.host.contains("-cas-") || parts.host.contains("-auth-")
    if (isAuthHost && routes.any { route ->
            route.contains("/login") || route.contains("/auth") ||
                route.contains("/authorize") || route.contains("/sign_in") ||
                route.contains("/passport")
        }
    ) {
        return true
    }
    return false
}

internal fun shouldRememberEduUrl(url: String): Boolean {
    val normalized = normalizeEduUrl(url)
    if (normalized.isBlank()) return false
    val uri = runCatching { URI(normalized) }.getOrNull() ?: return false
    val scheme = uri.scheme?.lowercase(Locale.ROOT)
    if (scheme != "http" && scheme != "https") return false
    // 复用 WebView 侧的瞬时认证/一次性凭证判定：能记进历史，就必须是可安全重放的目标页。
    return !eduWebIsTransientAuthUrl(normalized)
}
