package com.xiaomanjun.sleepdownschedule.domain.campus

import java.io.ByteArrayOutputStream
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * JVM-backed cryptographic primitives for the `campus-packs` v2 expression sandbox.
 * Accepts both UTF-8 strings and raw byte arrays consistently with the upstream specification.
 */
internal object CampusCrypto {
    private val random = SecureRandom()
    private val rsaAlgorithmOid = byteArrayOf(
        0x30, 0x0d, 0x06, 0x09, 0x2a, 0x86.toByte(), 0x48, 0x86.toByte(),
        0xf7.toByte(), 0x0d, 0x01, 0x01, 0x01, 0x05, 0x00,
    )

    fun md5Hex(bytes: ByteArray): String = digestHex("MD5", bytes)
    fun sha1Hex(bytes: ByteArray): String = digestHex("SHA-1", bytes)
    fun sha256Hex(bytes: ByteArray): String = digestHex("SHA-256", bytes)

    fun base64Encode(bytes: ByteArray): String =
        if (bytes.isEmpty()) "" else Base64.getEncoder().encodeToString(bytes)

    /** Lenient Base64 decoder ignoring ASCII whitespace, optional trailing padding, and post-'=' junk. */
    fun base64Decode(text: String): ByteArray {
        val cleaned = buildString(text.length) {
            for (ch in text) {
                if (ch != ' ' && ch != '\t' && ch != '\r' && ch != '\n') append(ch)
            }
        }
        if (cleaned.length % 4 == 1) throw CampusExprException("Base64 长度不合法")
        val out = ByteArrayOutputStream((cleaned.length * 3) / 4 + 3)
        var buffer = 0
        var bits = 0
        for (ch in cleaned) {
            if (ch == '=') break
            val value = base64Index(ch)
            if (value < 0) throw CampusExprException("base64Decode 失败：Base64 含非法字符：$ch")
            buffer = (buffer shl 6) or value
            bits += 6
            if (bits >= 8) {
                bits -= 8
                out.write((buffer shr bits) and 0xFF)
                buffer = if (bits > 0) buffer and ((1 shl bits) - 1) else 0
            }
        }
        return out.toByteArray()
    }

    fun hexEncode(bytes: ByteArray): String {
        val digits = "0123456789abcdef"
        val chars = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            chars[i * 2] = digits[v ushr 4]
            chars[i * 2 + 1] = digits[v and 0x0F]
        }
        return String(chars)
    }

    fun hexDecode(text: String): ByteArray {
        val cleaned = buildString(text.length) {
            for (ch in text) {
                if (ch != ' ' && ch != '\t' && ch != '\r' && ch != '\n') append(ch)
            }
        }
        if (cleaned.length % 2 != 0) throw CampusExprException("Hex 长度必须为偶数")
        val out = ByteArray(cleaned.length / 2)
        for (i in out.indices) {
            val hi = Character.digit(cleaned[i * 2], 16)
            val lo = Character.digit(cleaned[i * 2 + 1], 16)
            if (hi < 0 || lo < 0) throw CampusExprException("Hex 含非法字符")
            out[i] = ((hi shl 4) or lo).toByte()
        }
        return out
    }

    fun aesEcbEncrypt(plain: ByteArray, key: ByteArray): ByteArray =
        blockCrypt("AES/ECB/PKCS5Padding", "AES", checkAesKey(key), null, plain, Cipher.ENCRYPT_MODE, 16)

    fun aesEcbDecrypt(cipher: ByteArray, key: ByteArray): ByteArray =
        blockCrypt("AES/ECB/PKCS5Padding", "AES", checkAesKey(key), null, cipher, Cipher.DECRYPT_MODE, 16)

    fun aesCbcEncrypt(plain: ByteArray, key: ByteArray, iv: ByteArray): ByteArray =
        blockCrypt("AES/CBC/PKCS5Padding", "AES", checkAesKey(key), checkIv(iv, 16, "AES"), plain, Cipher.ENCRYPT_MODE, 16)

    fun aesCbcDecrypt(cipher: ByteArray, key: ByteArray, iv: ByteArray): ByteArray =
        blockCrypt("AES/CBC/PKCS5Padding", "AES", checkAesKey(key), checkIv(iv, 16, "AES"), cipher, Cipher.DECRYPT_MODE, 16)

    fun desEcbEncrypt(plain: ByteArray, key: ByteArray): ByteArray =
        blockCrypt("DES/ECB/PKCS5Padding", "DES", checkDesKey(key), null, plain, Cipher.ENCRYPT_MODE, 8)

    fun desEcbDecrypt(cipher: ByteArray, key: ByteArray): ByteArray =
        blockCrypt("DES/ECB/PKCS5Padding", "DES", checkDesKey(key), null, cipher, Cipher.DECRYPT_MODE, 8)

    fun desCbcEncrypt(plain: ByteArray, key: ByteArray, iv: ByteArray): ByteArray =
        blockCrypt("DES/CBC/PKCS5Padding", "DES", checkDesKey(key), checkIv(iv, 8, "DES"), plain, Cipher.ENCRYPT_MODE, 8)

    fun desCbcDecrypt(cipher: ByteArray, key: ByteArray, iv: ByteArray): ByteArray =
        blockCrypt("DES/CBC/PKCS5Padding", "DES", checkDesKey(key), checkIv(iv, 8, "DES"), cipher, Cipher.DECRYPT_MODE, 8)

    fun tripleDesEcbEncrypt(plain: ByteArray, key: ByteArray): ByteArray =
        blockCrypt("DESede/ECB/PKCS5Padding", "DESede", expandTripleDesKey(key), null, plain, Cipher.ENCRYPT_MODE, 8)

    fun tripleDesEcbDecrypt(cipher: ByteArray, key: ByteArray): ByteArray =
        blockCrypt("DESede/ECB/PKCS5Padding", "DESede", expandTripleDesKey(key), null, cipher, Cipher.DECRYPT_MODE, 8)

    fun tripleDesCbcEncrypt(plain: ByteArray, key: ByteArray, iv: ByteArray): ByteArray =
        blockCrypt("DESede/CBC/PKCS5Padding", "DESede", expandTripleDesKey(key), checkIv(iv, 8, "DES"), plain, Cipher.ENCRYPT_MODE, 8)

    fun tripleDesCbcDecrypt(cipher: ByteArray, key: ByteArray, iv: ByteArray): ByteArray =
        blockCrypt("DESede/CBC/PKCS5Padding", "DESede", expandTripleDesKey(key), checkIv(iv, 8, "DES"), cipher, Cipher.DECRYPT_MODE, 8)

    fun rsaEncryptPkcs1(plain: ByteArray, publicKeyDer: ByteArray): ByteArray {
        val spki = normalizeRsaPublicKeyToSpki(publicKeyDer)
        return try {
            val key = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(spki))
            val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            cipher.doFinal(plain)
        } catch (e: CampusExprException) {
            throw e
        } catch (e: Exception) {
            throw CampusExprException("RSA 加密失败：${e.message ?: e.javaClass.simpleName}")
        }
    }

    fun randomString(chars: String, length: Int): String {
        if (length <= 0) return ""
        if (chars.isEmpty()) throw CampusExprException("randomString 字符集不能为空")
        if (length > CampusExprEngine.MAX_LIST_SIZE) throw CampusExprException("randomString 长度过大")
        return buildString(length) {
            repeat(length) { append(chars[random.nextInt(chars.length)]) }
        }
    }

    private fun digestHex(algorithm: String, bytes: ByteArray): String =
        hexEncode(MessageDigest.getInstance(algorithm).digest(bytes))

    private fun checkAesKey(key: ByteArray): ByteArray {
        if (key.size !in setOf(16, 24, 32)) {
            throw CampusExprException("AES 密钥须 16/24/32 字节（当前 ${key.size}）")
        }
        return key
    }

    private fun checkDesKey(key: ByteArray): ByteArray {
        if (key.size != 8) throw CampusExprException("DES 密钥须 8 字节（当前 ${key.size}）")
        return key
    }

    private fun expandTripleDesKey(key: ByteArray): ByteArray = when (key.size) {
        16 -> ByteArray(24).also {
            System.arraycopy(key, 0, it, 0, 16)
            System.arraycopy(key, 0, it, 16, 8)
        }
        24 -> key
        else -> throw CampusExprException("3DES 密钥须 16 或 24 字节（当前 ${key.size}）")
    }

    private fun checkIv(iv: ByteArray, expected: Int, label: String): ByteArray {
        if (iv.size != expected) throw CampusExprException("$label IV 须 $expected 字节")
        return iv
    }

    private fun blockCrypt(
        transformation: String,
        algorithm: String,
        keyBytes: ByteArray,
        ivBytes: ByteArray?,
        input: ByteArray,
        mode: Int,
        blockSize: Int,
    ): ByteArray {
        if (mode == Cipher.DECRYPT_MODE && (input.isEmpty() || input.size % blockSize != 0)) {
            throw CampusExprException("$algorithm 密文长度不合法")
        }
        return try {
            val cipher = Cipher.getInstance(transformation)
            val keySpec = SecretKeySpec(keyBytes, algorithm)
            if (ivBytes != null) cipher.init(mode, keySpec, IvParameterSpec(ivBytes))
            else cipher.init(mode, keySpec)
            cipher.doFinal(input)
        } catch (e: CampusExprException) {
            throw e
        } catch (e: Exception) {
            throw CampusExprException("$algorithm 运算失败：${e.message ?: e.javaClass.simpleName}")
        }
    }

    /** Wrap bare PKCS#1 RSAPublicKey DER inside X.509 SubjectPublicKeyInfo when needed. */
    private fun normalizeRsaPublicKeyToSpki(der: ByteArray): ByteArray {
        val (outerTag, outerStart, _, _) = readDerTlv(der, 0)
        if (outerTag != 0x30) throw CampusExprException("RSA 公钥必须是 DER SEQUENCE")
        val (firstTag, _, _, _) = readDerTlv(der, outerStart)
        if (firstTag == 0x30) return der
        if (firstTag != 0x02) throw CampusExprException("RSA 公钥结构无法识别")
        val bitStringBody = byteArrayOf(0x00) + der
        val bitString = wrapDer(0x03, bitStringBody)
        return wrapDer(0x30, rsaAlgorithmOid + bitString)
    }

    private fun readDerTlv(data: ByteArray, pos: Int): DerTlv {
        if (pos + 2 > data.size) throw CampusExprException("DER 数据不完整")
        val tag = data[pos].toInt() and 0xFF
        var cursor = pos + 1
        var length = data[cursor++].toInt() and 0xFF
        if ((length and 0x80) != 0) {
            val count = length and 0x7F
            if (count !in 1..4 || cursor + count > data.size) throw CampusExprException("DER 长度字段非法")
            length = 0
            repeat(count) { length = (length shl 8) or (data[cursor++].toInt() and 0xFF) }
        }
        val end = cursor + length
        if (end > data.size) throw CampusExprException("DER 内容越界")
        return DerTlv(tag, cursor, length, end)
    }

    private fun wrapDer(tag: Int, body: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(body.size + 6)
        out.write(tag)
        val len = body.size
        when {
            len < 0x80 -> out.write(len)
            len <= 0xFF -> {
                out.write(0x81)
                out.write(len)
            }
            len <= 0xFFFF -> {
                out.write(0x82)
                out.write((len ushr 8) and 0xFF)
                out.write(len and 0xFF)
            }
            else -> {
                out.write(0x83)
                out.write((len ushr 16) and 0xFF)
                out.write((len ushr 8) and 0xFF)
                out.write(len and 0xFF)
            }
        }
        out.write(body)
        return out.toByteArray()
    }

    private fun base64Index(ch: Char): Int = when (ch) {
        in 'A'..'Z' -> ch - 'A'
        in 'a'..'z' -> ch - 'a' + 26
        in '0'..'9' -> ch - '0' + 52
        '+' -> 62
        '/' -> 63
        else -> -1
    }

    private data class DerTlv(val tag: Int, val start: Int, val length: Int, val end: Int)
}
