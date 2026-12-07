package com.yuqi.portal.util

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.Locale
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * 上网密码的存储与校验（1.5 安全加固）。
 *
 * 1.4 及以前直接存 `sha256(密码)`：无盐、可离线撞库、比较也非常量时间。
 * 1.5 改为 PBKDF2-HMAC-SHA256 加盐派生，并把「旧格式校验通过后自动升级」做在这里，
 * 老用户升级到 1.5 后第一次登录就会把库里的哈希换成新格式，无需重新设置密码。
 *
 * 存储格式：`pbkdf2$迭代次数$盐(base64)$派生结果(base64)`。
 */
object PasswordHash {

    private const val PREFIX = "pbkdf2"
    private const val SEP = '$'
    private const val SALT_BYTES = 16
    private const val KEY_BITS = 256
    private const val ITERATIONS = 120_000
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"

    /** 生成新的带盐哈希。 */
    fun hash(password: String, iterations: Int = ITERATIONS): String {
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val derived = derive(password, salt, iterations)
        return buildString {
            append(PREFIX).append(SEP)
            append(iterations).append(SEP)
            append(Base64.getEncoder().encodeToString(salt)).append(SEP)
            append(Base64.getEncoder().encodeToString(derived))
        }
    }

    /** 是否为 1.4 及更早的旧格式（无盐 sha256 十六进制）。 */
    fun isLegacy(stored: String): Boolean = !stored.startsWith("$PREFIX$SEP")

    /** 校验密码；新格式与旧格式都支持，比较一律走常量时间。 */
    fun matches(password: String, stored: String): Boolean {
        if (stored.isBlank()) return false
        if (isLegacy(stored)) return legacyMatches(password, stored)
        val parts = stored.split(SEP)
        if (parts.size != 4) return false
        val iterations = parts[1].toIntOrNull()?.takeIf { it in 10_000..2_000_000 } ?: return false
        val salt = decode(parts[2]) ?: return false
        val expected = decode(parts[3]) ?: return false
        if (expected.isEmpty()) return false
        val actual = derive(password, salt, iterations)
        return MessageDigest.isEqual(actual, expected)
    }

    /** 旧格式比较：常量时间，避免按字节提前返回泄露前缀信息。 */
    fun legacyMatches(password: String, storedHex: String): Boolean {
        val actual = sha256Hex(password).toByteArray(Charsets.US_ASCII)
        val expected = storedHex.trim().lowercase(Locale.US).toByteArray(Charsets.US_ASCII)
        return MessageDigest.isEqual(actual, expected)
    }

    fun sha256Hex(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { String.format(Locale.US, "%02x", it) }

    private fun derive(password: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun decode(text: String): ByteArray? =
        runCatching { Base64.getDecoder().decode(text) }.getOrNull()
}
