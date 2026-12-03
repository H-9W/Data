package com.yuqi.portal.core

import android.content.Context
import com.yuqi.portal.session.AuthMode
import com.yuqi.portal.session.SessionSettings
import java.security.MessageDigest
import java.util.Locale

class SettingsStore(context: Context) : SessionSettings {

    private val prefs = context.applicationContext
        .getSharedPreferences("yq_portal", Context.MODE_PRIVATE)

    var authMode: AuthMode
        get() = runCatching {
            AuthMode.valueOf(prefs.getString(KEY_MODE, AuthMode.PASSWORD.name) ?: AuthMode.PASSWORD.name)
        }.getOrDefault(AuthMode.PASSWORD)
        set(value) {
            prefs.edit().putString(KEY_MODE, value.name).apply()
        }

    var portalPort: Int
        get() = prefs.getInt(KEY_PORT, DEFAULT_PORT).coerceIn(1, 65535)
        set(value) {
            prefs.edit().putInt(KEY_PORT, value.coerceIn(1, 65535)).apply()
        }

    var overrideIface: String?
        get() = prefs.getString(KEY_IFACE, null)?.takeIf { it.isNotBlank() }
        set(value) {
            prefs.edit().apply {
                if (value.isNullOrBlank()) remove(KEY_IFACE) else putString(KEY_IFACE, value.trim())
            }.apply()
        }

    var overrideGateway: String?
        get() = prefs.getString(KEY_GATEWAY, null)?.takeIf { it.isNotBlank() }
        set(value) {
            prefs.edit().apply {
                if (value.isNullOrBlank()) remove(KEY_GATEWAY) else putString(KEY_GATEWAY, value.trim())
            }.apply()
        }

    val hasCustomPassword: Boolean
        get() = prefs.contains(KEY_PASSWORD_HASH)

    val defaultPassword: String get() = DEFAULT_PASSWORD

    override fun checkPassword(pwd: String): Boolean {
        val stored = prefs.getString(KEY_PASSWORD_HASH, null)
        return if (stored == null) pwd == DEFAULT_PASSWORD else sha256(pwd) == stored
    }

    fun setPassword(pwd: String) {
        require(pwd.length >= 4) { "密码长度至少 4 位" }
        prefs.edit().putString(KEY_PASSWORD_HASH, sha256(pwd)).apply()
    }

    override fun approvedName(mac: String): String? {
        val key = normalize(mac)
        return prefs.getStringSet(KEY_APPROVED, emptySet())
            ?.firstOrNull { it.startsWith("$key$SEP") }
            ?.substringAfter(SEP)
    }

    override fun setApproved(mac: String, name: String) {
        val key = normalize(mac)
        val set = currentApproved().filterNot { it.startsWith("$key$SEP") }.toMutableSet()
        set += "$key$SEP$name"
        prefs.edit().putStringSet(KEY_APPROVED, set).apply()
    }

    override fun removeApproved(mac: String) {
        val key = normalize(mac)
        val set = currentApproved().filterNot { it.startsWith("$key$SEP") }.toSet()
        prefs.edit().putStringSet(KEY_APPROVED, set).apply()
    }

    fun clearApprovals() {
        prefs.edit().remove(KEY_APPROVED).apply()
    }

    /** 设备自定义名称：键为规范化 MAC，值为用户设置的名字。 */
    fun deviceAlias(mac: String): String? {
        val key = normalize(mac)
        return (prefs.getStringSet(KEY_ALIASES, emptySet()) ?: emptySet())
            .firstOrNull { it.startsWith("$key$SEP") }
            ?.substringAfter(SEP)
            ?.takeIf { it.isNotBlank() }
    }

    fun setDeviceAlias(mac: String, name: String?) {
        val key = normalize(mac)
        if (key.isBlank()) return
        val set = (prefs.getStringSet(KEY_ALIASES, emptySet()) ?: emptySet())
            .filterNot { it.startsWith("$key$SEP") }
            .toMutableSet()
        if (!name.isNullOrBlank()) set += "$key$SEP${name.trim()}"
        prefs.edit().putStringSet(KEY_ALIASES, set).apply()
    }

    private fun currentApproved(): Set<String> =
        HashSet(prefs.getStringSet(KEY_APPROVED, emptySet()) ?: emptySet())

    private fun normalize(mac: String): String = mac.trim().lowercase(Locale.US)

    private fun sha256(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { String.format(Locale.US, "%02x", it) }
    }

    companion object {
        private const val KEY_MODE = "auth_mode"
        private const val KEY_PORT = "portal_port"
        private const val KEY_IFACE = "override_iface"
        private const val KEY_GATEWAY = "override_gateway"
        private const val KEY_PASSWORD_HASH = "password_hash"
        private const val KEY_APPROVED = "approved_devices"
        private const val KEY_ALIASES = "device_aliases"
        private const val SEP = "\u0001"
        private const val DEFAULT_PORT = 8080
        const val DEFAULT_PASSWORD = "12345678"
    }
}
