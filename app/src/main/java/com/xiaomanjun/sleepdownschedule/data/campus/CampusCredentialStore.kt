package com.xiaomanjun.sleepdownschedule.data.campus

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusFieldKind
import com.xiaomanjun.sleepdownschedule.domain.campus.CampusPack
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.net.URI
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * AndroidKeyStore AES-256-GCM encrypted store for Campus Pack account credentials.
 * Never logs, exports, or persists secrets in plaintext SharedPreferences.
 */
object CampusCredentialStore {
    private const val PrefsName = "campus_pack_credentials"
    private const val EntryPrefix = "enc:"
    private const val KeyAlias = "sleepdown_campus_pack_key"
    private const val LogTag = "CampusCredentialStore"
    private const val WebBinding = "#webBinding"
    private val json = Json { ignoreUnknownKeys = true }
    // Keep the local ownership token and the encrypted credentials in the same commit.
    // Never use a login name, password or a digest of either in cache files.
    private const val BindingPrefix = "binding:"
    private val lock = CampusStorageLock.lock
    private val changes = MutableStateFlow(0L)
    internal val bindingChanges = changes.asStateFlow()

    internal fun bindingId(context: Context, packId: String): String =
        prefs(context).getString(BindingPrefix + packId, null) ?: "initial"

    internal var encryptor: (String) -> String? = ::encryptWithKeystore
    internal var decryptor: (String) -> String? = ::decryptWithKeystore

    fun load(context: Context, packId: String): Map<String, String> = synchronized(lock) {
        val raw = prefs(context).getString(EntryPrefix + packId, null) ?: return emptyMap()
        val plaintext = decryptor(raw)
        if (plaintext == null) {
            Log.w(LogTag, "Stored campus credentials for $packId could not be decrypted (keystore rotated or restored)")
            return emptyMap()
        }
        return runCatching {
            json.parseToJsonElement(plaintext).jsonObject.mapNotNull { (k, v) ->
                val value = (v as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
                k to value
            }.toMap()
        }.getOrDefault(emptyMap())
    }

    /** True when ciphertext exists on disk but the local AndroidKeyStore key can no longer decrypt it. */
    fun hasUnreadableCredentials(context: Context, packId: String): Boolean = synchronized(lock) {
        val raw = prefs(context).getString(EntryPrefix + packId, null) ?: return false
        raw.isNotBlank() && decryptor(raw) == null
    }

    fun save(context: Context, packId: String, values: Map<String, String>) = synchronized(lock) {
        val changed = !prefs(context).contains(EntryPrefix + packId) || load(context, packId) != values
        writeLocked(context, packId, values, changeBinding = changed)
    }

    private fun writeLocked(context: Context, packId: String, values: Map<String, String>, changeBinding: Boolean) {
        val payload = buildJsonObject {
            values.forEach { (k, v) -> put(k, v) }
        }.toString()
        val encrypted = encryptor(payload)
            ?: throw IllegalStateException("无法加密保存校园账号信息")
        val editor = prefs(context).edit().putString(EntryPrefix + packId, encrypted)
        if (changeBinding) {
            editor.putString(BindingPrefix + packId, UUID.randomUUID().toString())
        }
        val ok = editor.commit()
        check(ok) { "校园账号信息保存失败，请重试" }
        if (changeBinding) changes.value++
    }

    fun clear(context: Context, packId: String) = synchronized(lock) {
        val ok = prefs(context).edit().remove(EntryPrefix + packId)
            .putString(BindingPrefix + packId, UUID.randomUUID().toString()).commit()
        check(ok) { "移除校园账号信息失败，请重试" }
        changes.value++
    }

    fun isConfigured(context: Context, pack: CampusPack): Boolean {
        val values = load(context, pack.id)
        return isConfigured(pack, values)
    }

    fun isConfigured(pack: CampusPack, values: Map<String, String>): Boolean =
        (if (pack.webLogin == null) WebBinding !in values else
            values["baseUrl"] == pack.webLogin.directory && !values[WebBinding].isNullOrBlank()) &&
        pack.fields.filter { it.required }.all { values[it.key].orEmpty().isNotBlank() }

    internal fun saveVerifiedWeb(context: Context, pack: CampusPack, values: Map<String, String>) {
        require(pack.webLogin != null && values["baseUrl"] == pack.webLogin.directory && !values["cookie"].isNullOrBlank())
        save(context, pack.id, values + (WebBinding to UUID.randomUUID().toString()))
    }

    /** Cookie rotation preserves account identity. Rebinding, signing out or changing directory does not. */
    internal fun sameAccount(pack: CampusPack, first: Map<String, String>, second: Map<String, String>): Boolean =
        first == second || (pack.webLogin != null && first[WebBinding] != null &&
            (first - "cookie") == (second - "cookie"))

    internal fun renewWeb(context: Context, pack: CampusPack, expected: Map<String, String>, cookie: String) = synchronized(lock) {
        if (pack.webLogin != null && cookie.isNotBlank() && expected["cookie"] != cookie &&
            isConfigured(pack, expected) && load(context, pack.id) == expected) {
            // A renewed session still owns the same cached records and pending timetable review.
            writeLocked(context, pack.id, expected + ("cookie" to cookie), changeBinding = false)
        }
    }

    fun canReuseSecrets(pack: CampusPack, stored: Map<String, String>, draft: Map<String, String>): Boolean =
        (pack.webLogin != null || WebBinding !in stored) &&
        pack.fields.filter { it.kind == CampusFieldKind.URL }.all { field ->
            val target = draft[field.key].orEmpty().trim().ifEmpty { field.defaultValue }
            stored[field.key]?.trim() == target
        }

    /** Empty secret fields can reuse saved values only at the same school endpoint. */
    fun resolve(
        pack: CampusPack,
        stored: Map<String, String>,
        draft: Map<String, String>,
    ): Map<String, String> {
        pack.webLogin?.let {
            require((draft["baseUrl"] ?: it.directory) == it.directory) { "网页登录只能使用功能包指定的教务目录" }
        }
        val result = LinkedHashMap<String, String>()
        val reuseSecrets = canReuseSecrets(pack, stored, draft)
        for (field in pack.fields) {
            // Preserve credential characters verbatim (no destructive trimming for SECRET).
            val rawInput = draft[field.key].orEmpty()
            val input = if (field.kind == CampusFieldKind.SECRET) rawInput else rawInput.trim()
            val value = when {
                field.kind == CampusFieldKind.SECRET && input.isEmpty() && reuseSecrets -> stored[field.key].orEmpty()
                input.isEmpty() && field.defaultValue.isNotEmpty() -> field.defaultValue
                else -> input
            }
            val label = field.label.resolve()
            if (field.required && value.isBlank()) {
                throw IllegalArgumentException("请填写：$label")
            }
            if (field.kind == CampusFieldKind.URL && value.isNotBlank() && !isValidHttpUrl(value)) {
                throw IllegalArgumentException("请输入完整的 HTTP 或 HTTPS 地址")
            }
            result[field.key] = value
        }
        return result
    }

    private fun isValidHttpUrl(raw: String): Boolean = runCatching {
        val uri = URI(raw.trim().trimEnd('/'))
        (uri.scheme.equals("http", ignoreCase = true) || uri.scheme.equals("https", ignoreCase = true)) &&
            !uri.host.isNullOrBlank()
    }.getOrDefault(false)

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PrefsName, Context.MODE_PRIVATE)

    private fun encryptWithKeystore(value: String): String? = runCatching {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        Base64.encodeToString(
            cipher.iv + cipher.doFinal(value.toByteArray(Charsets.UTF_8)),
            Base64.NO_WRAP,
        )
    }.getOrNull()

    private fun decryptWithKeystore(value: String): String? = runCatching {
        val payload = Base64.decode(value, Base64.NO_WRAP)
        require(payload.size > 12)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, payload.copyOfRange(0, 12)))
        String(cipher.doFinal(payload.copyOfRange(12, payload.size)), Charsets.UTF_8)
    }.getOrNull()

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(KeyAlias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder(
                    KeyAlias,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build()
            )
            generateKey()
        }
    }
}
