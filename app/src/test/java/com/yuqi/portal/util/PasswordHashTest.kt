package com.yuqi.portal.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.5：密码存储格式的回归测试。
 *
 * 重点不是「能不能验证正确密码」，而是三条容易悄悄退化的行为：
 * 同一个密码两次生成的哈希必须不同（说明真的加了随机盐）、
 * 1.4 的老哈希仍然能登录（升级不用逼用户重新设密码）、
 * 老哈希校验通过后能识别为需要升级。
 */
class PasswordHashTest {

    @Test
    fun hashIsSaltedSoSamePasswordDiffers() {
        val first = PasswordHash.hash("12345678", iterations = 10_000)
        val second = PasswordHash.hash("12345678", iterations = 10_000)
        assertTrue(first.startsWith("pbkdf2\$"))
        assertNotEquals(first, second)
        assertTrue(PasswordHash.matches("12345678", first))
        assertTrue(PasswordHash.matches("12345678", second))
    }

    @Test
    fun wrongPasswordIsRejected() {
        val stored = PasswordHash.hash("yuqi-2026", iterations = 10_000)
        assertFalse(PasswordHash.matches("yuqi-2025", stored))
        assertFalse(PasswordHash.matches("", stored))
        assertFalse(PasswordHash.matches("yuqi-2026 ", stored))
    }

    @Test
    fun legacySha256StillVerifiesAndIsFlaggedForUpgrade() {
        val legacy = PasswordHash.sha256Hex("12345678")
        assertTrue(PasswordHash.isLegacy(legacy))
        assertTrue(PasswordHash.matches("12345678", legacy))
        assertFalse(PasswordHash.matches("1234567", legacy))
        assertFalse(PasswordHash.isLegacy(PasswordHash.hash("12345678", iterations = 10_000)))
    }

    @Test
    fun malformedStoredValueNeverMatches() {
        assertFalse(PasswordHash.matches("12345678", ""))
        assertFalse(PasswordHash.matches("12345678", "pbkdf2\$abc"))
        assertFalse(PasswordHash.matches("12345678", "pbkdf2\$10000\$not-base64\$also-not"))
    }

    @Test
    fun derivedKeyLengthIsStable() {
        // 256 位密钥固定 44 个 base64 字符；格式一旦漂移，升级逻辑会静默失配
        val stored = PasswordHash.hash("12345678", iterations = 10_000)
        val parts = stored.split('\$')
        assertEquals(4, parts.size)
        assertEquals(44, parts[3].length)
    }
}
