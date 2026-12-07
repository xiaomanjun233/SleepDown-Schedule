package com.xiaomanjun.sleepdownschedule.feature.importing.xiqueer

import java.io.IOException
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal data class XiqueerSchool(val code: String, val name: String)

internal data class XiqueerTerm(val code: String, val name: String, val current: Boolean)

internal class XiqueerSession private constructor(private val data: JSONObject) {
    val school = XiqueerSchool(data.getString("xxdm"), data.getString("xxmc"))
    val userId: String = data.getString("userid")
    val userType: String = data.getString("usertype")
    val token: String = data.getString("token")
    val uuid: String = data.optString("uuid").ifBlank { userId }
    val name: String = data.text("xm")
    val cacheMd5: String = data.optJSONObject("cache")?.text("md5").orEmpty()

    init {
        require(userId.isNotBlank() && userType.isNotBlank() && token.isNotBlank())
    }

    fun encode(): String = data.toString()

    companion object {
        fun decode(value: String): XiqueerSession = XiqueerSession(JSONObject(value))

        fun fromLogin(data: JSONObject, school: XiqueerSchool) = XiqueerSession(
            JSONObject()
                .put("xxdm", data.text("xxdm").ifBlank { school.code })
                .put("xxmc", data.text("xxmc").ifBlank { school.name })
                .put("userid", data.text("userid"))
                .put("usertype", data.text("usertype"))
                .put("token", data.text("token"))
                .put("uuid", data.text("uuid"))
                .put("xm", data.text("xm"))
                .put("cache", JSONObject().put("md5", data.optJSONObject("cache")?.text("md5").orEmpty()))
        )
    }
}

internal class XiqueerSignInRequired : IllegalStateException("喜鹊儿登录已失效，请重新登录")

internal object XiqueerClient {
    private val gateway = "https://api.xiqueer.com/manager//wap/wapController.jsp".toHttpUrl()
    private val http = OkHttpClient.Builder()
        .callTimeout(20, TimeUnit.SECONDS)
        .followRedirects(false)
        .build()

    suspend fun searchSchools(keyword: String): List<XiqueerSchool> {
        val query = keyword.trim()
        val response = read(post(mapOf("action" to "getAgent", "xxmc" to query, "appver" to AppVersion)))
        return JSONArray(response).objects().mapNotNull {
            val name = it.text("xxmc")
            val code = it.text("xxdm")
            if (code.isNotBlank() && name.contains(query, ignoreCase = true)) XiqueerSchool(code, name) else null
        }.distinctBy(XiqueerSchool::code).sortedWith(
            compareBy<XiqueerSchool> { !it.name.equals(query, ignoreCase = true) }
                .thenBy { !it.name.startsWith(query, ignoreCase = true) }
                .thenBy { it.name.length }
                .thenBy { it.name }
        )
    }

    suspend fun login(school: XiqueerSchool, account: String, password: String): XiqueerSession {
        val raw = listOf(
            "loginId" to account, "xxdm" to school.code, "pwd" to xiqueerEscape(password), "pwdsfzm" to "1",
            "action" to "getLoginInfoNew", "zddl" to "1", "isky" to "1", "sjbz" to "", "sswl" to "",
            "sjxh" to Model, "os" to "Android", "xtbb" to "10", "loginmode" to "0", "appver" to AppVersion
        ).toRaw()
        val body = read(post(sign(raw, "00000"))).trim()
        val data = try {
            if (body.startsWith("{")) JSONObject(body) else JSONObject(decryptLogin(body))
        } catch (_: Exception) {
            throw IllegalStateException("喜鹊儿返回了无效的登录结果")
        }
        check(data.text("flag") == "0" && data.text("token").isNotBlank()) {
            "登录喜鹊儿失败，请检查所选学校、账号和密码"
        }
        return XiqueerSession.fromLogin(data, school)
    }

    suspend fun terms(session: XiqueerSession): List<XiqueerTerm> =
        get(session, listOf("userId" to session.userId, "usertype" to session.userType,
            "action" to "getXtgn", "step" to "xnxq"))
            .getJSONArray("xnxq").objects().mapNotNull {
                val code = it.text("dm")
                if (code.isBlank()) null else XiqueerTerm(code, it.text("mc").ifBlank { code }, it.text("dqxq") == "1")
            }.distinctBy(XiqueerTerm::code)

    suspend fun timetable(session: XiqueerSession, term: String, week: String): JSONObject =
        get(session, listOf(
            "usertype" to session.userType, "action" to "getKb", "step" to "kbdetail_bz",
            "bjdm" to "", "jsdm" to "", "xnxq" to term, "week" to week,
            "userId" to session.userId, "channel" to "jrkb"
        ))

    suspend fun bellTimes(session: XiqueerSession, personal: Boolean): JSONObject =
        get(session, listOf(
            "action" to if (personal) "sksj" else "jwsj",
            "step" to if (personal) "obtainSksj" else "gettime",
            "userId" to session.userId,
            "usertype" to session.userType
        ))

    private suspend fun get(session: XiqueerSession, parameters: List<Pair<String, String>>): JSONObject {
        val raw = (parameters + listOf("xqerxm" to xiqueerEscape(session.name),
            "uuid" to session.uuid, "md5" to session.cacheMd5)).toRaw()
        val url = gateway.newBuilder().apply { sign(raw, session.token).forEach(::addQueryParameter) }.build()
        val data = JSONObject(read(Request.Builder().url(url).build(), authenticated = true))
        val message = data.text("message").ifBlank { data.text("msg") }
        if (LoginExpired.containsMatchIn(message)) throw XiqueerSignInRequired()
        check(!data.has("errcode") || data.text("errcode") == "0") { "喜鹊儿未能返回教务数据" }
        return data
    }

    private fun post(fields: Map<String, String>): Request = Request.Builder().url(gateway)
        .post(FormBody.Builder().apply { fields.forEach(::add) }.build()).build()

    private suspend fun read(request: Request, authenticated: Boolean = false): String =
        suspendCancellableCoroutine { continuation ->
            val call = http.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    continuation.resumeWithException(IOException("连接喜鹊儿失败，请检查网络"))
                }

                override fun onResponse(call: Call, response: Response) {
                    try {
                        response.use {
                            when {
                                authenticated && it.code in setOf(401, 403) -> throw XiqueerSignInRequired()
                                it.code == 429 || it.code >= 500 -> throw IOException("喜鹊儿暂时无法访问，请稍后重试")
                                !it.isSuccessful -> error("喜鹊儿请求失败（HTTP ${it.code}）")
                            }
                            continuation.resume(checkNotNull(it.body).string())
                        }
                    } catch (failure: Exception) {
                        continuation.resumeWithException(failure)
                    }
                }
            })
        }

    private fun sign(raw: String, token: String): Map<String, String> {
        val now = System.currentTimeMillis()
        val digest = xiqueerMd5(raw)
        return mapOf(
            "param" to xiqueerEncode(raw),
            "param2" to xiqueerMd5(digest.filterIndexed { index, _ -> index !in DigestSkip }),
            "timestamp" to (now / 1000).toString(),
            "echo" to "echo" + now.toString().takeLast(8),
            "encrptSecretKey" to "x".repeat(64),
            "xqerSign" to digest,
            "token" to token,
            "appinfo" to "Android2.6.450",
            "appsjxh" to Model
        )
    }

    private fun decryptLogin(body: String): String {
        // The fixed key and IV are wire-format constants shared by XiQueEr clients.
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec("loginkeyapp93214".toByteArray(), "AES"),
            IvParameterSpec("12fg45gpsdfz34ab".toByteArray()))
        val encoded = URLDecoder.decode(body.replace("+", "%2B"), Charsets.UTF_8.name())
        return cipher.doFinal(Base64.getDecoder().decode(encoded)).toString(Charsets.UTF_8)
    }

    private const val AppVersion = "2.6.455"
    private const val Model = "MI 8"
    private val DigestSkip = setOf(2, 9, 16, 24)
    private val LoginExpired = Regex("其它设备上登录|其他设备上登录|重新登录|请.{0,4}登录|未登录|登录.{0,8}失效|token.{0,8}(无效|过期)")
}

internal fun JSONObject.text(key: String): String = if (isNull(key)) "" else optString(key).trim()

internal fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull(::optJSONObject)

private fun List<Pair<String, String>>.toRaw(): String = joinToString("&") { (key, value) -> "$key=$value" }

private fun xiqueerMd5(raw: String): String =
    MessageDigest.getInstance("MD5").digest(raw.toByteArray()).joinToString("") { "%02x".format(it) }

internal fun xiqueerEscape(text: String): String = buildString {
    text.codePoints().forEachOrdered { code ->
        when {
            code in 'a'.code..'z'.code || code in 'A'.code..'Z'.code || code in '0'.code..'9'.code ||
                code <= 127 && code.toChar() in "-_.!~*'()" -> append(code.toChar())
            code <= 127 -> append("%%%02X".format(code))
            else -> append("%%u%04X".format(code))
        }
    }
}

internal fun xiqueerEncode(raw: String): String {
    val key = "yt6n78"
    val digits = buildString {
        raw.codePoints().toArray().forEachIndexed { index, code ->
            append(((code + key[index % key.length].code) % 1000).toString().padStart(3, '0'))
        }
    }
    return digits.chunked(9).joinToString("") { it.toInt().toString(36).padStart(6, '0') }
}
