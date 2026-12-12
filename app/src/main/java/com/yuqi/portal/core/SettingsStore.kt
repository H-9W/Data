package com.yuqi.portal.core

import android.content.Context
import androidx.core.content.edit
import com.yuqi.portal.session.AuthMode
import com.yuqi.portal.session.SessionSettings
import com.yuqi.portal.util.PasswordHash
import java.security.MessageDigest
import java.util.Locale

class SettingsStore(context: Context) : SessionSettings {

    private val prefs = context.applicationContext
        .getSharedPreferences("yq_portal", Context.MODE_PRIVATE)

    override var authMode: AuthMode
        get() = runCatching {
            AuthMode.valueOf(prefs.getString(KEY_MODE, AuthMode.PASSWORD.name) ?: AuthMode.PASSWORD.name)
        }.getOrDefault(AuthMode.PASSWORD)
        set(value) {
            prefs.edit { putString(KEY_MODE, value.name) }
        }

    var portalPort: Int
        get() = prefs.getInt(KEY_PORT, DEFAULT_PORT).coerceIn(1, 65535)
        set(value) {
            prefs.edit { putInt(KEY_PORT, value.coerceIn(1, 65535)) }
        }

    var overrideIface: String?
        get() = prefs.getString(KEY_IFACE, null)?.takeIf { it.isNotBlank() }
        set(value) {
            prefs.edit {
                if (value.isNullOrBlank()) remove(KEY_IFACE) else putString(KEY_IFACE, value.trim())
            }
        }

    var overrideGateway: String?
        get() = prefs.getString(KEY_GATEWAY, null)?.takeIf { it.isNotBlank() }
        set(value) {
            prefs.edit {
                if (value.isNullOrBlank()) remove(KEY_GATEWAY) else putString(KEY_GATEWAY, value.trim())
            }
        }

    /** 是否把未认证设备的 DNS 指到内置应答器，用于稳定触发系统「登录网络」提示。 */
    var dnsHijack: Boolean
        get() = prefs.getBoolean(KEY_DNS_HIJACK, true)
        set(value) {
            prefs.edit { putBoolean(KEY_DNS_HIJACK, value) }
        }

    /** 是否记录访客访问过的域名（1.3）。关闭后只统计流量，不落访问记录。 */
    var activityLog: Boolean
        get() = prefs.getBoolean(KEY_ACTIVITY, true)
        set(value) {
            prefs.edit { putBoolean(KEY_ACTIVITY, value) }
        }

    /** 激活方式：root 或 Shizuku。 */
    var activationMode: ActivationMode
        get() = ActivationMode.parse(prefs.getString(KEY_ACTIVATION, null))
        set(value) {
            prefs.edit { putString(KEY_ACTIVATION, value.name) }
        }

    /** 外观模式（1.6）：跟随系统 / 浅色 / 深色。 */
    var themeMode: ThemeMode
        get() = ThemeMode.parse(prefs.getString(KEY_THEME_MODE, null))
        set(value) {
            prefs.edit { putString(KEY_THEME_MODE, value.name) }
        }

    /** 前台实时刷新间隔（毫秒），1.3.2：用户可在安全中心直接调整。 */
    var sampleIntervalMs: Int
        get() = prefs.getInt(KEY_SAMPLE_INTERVAL, DEFAULT_SAMPLE_INTERVAL_MS)
            .coerceIn(MIN_SAMPLE_INTERVAL_MS, MAX_SAMPLE_INTERVAL_MS)
        set(value) {
            prefs.edit {
                putInt(
                    KEY_SAMPLE_INTERVAL,
                    value.coerceIn(MIN_SAMPLE_INTERVAL_MS, MAX_SAMPLE_INTERVAL_MS)
                )
            }
        }

    /** 上一次导出 HTML 的引用（content:// 或绝对路径），1.3.3：导出页可再次预览。 */
    var lastExportRef: String?
        get() = prefs.getString(KEY_LAST_EXPORT, null)?.takeIf { it.isNotBlank() }
        set(value) {
            prefs.edit {
                if (value.isNullOrBlank()) remove(KEY_LAST_EXPORT) else putString(KEY_LAST_EXPORT, value)
            }
        }

    /** 上一次导出给人看的位置（「下载/域启/xxx.html」），1.3.4：导出页不必显示一长串 content:// 地址。 */
    var lastExportLabel: String?
        get() = prefs.getString(KEY_LAST_EXPORT_LABEL, null)?.takeIf { it.isNotBlank() }
        set(value) {
            prefs.edit {
                if (value.isNullOrBlank()) remove(KEY_LAST_EXPORT_LABEL)
                else putString(KEY_LAST_EXPORT_LABEL, value)
            }
        }

    /** 多核并行度：1（关闭）~4，配合 Root 使用。 */
    var workerCount: Int
        get() = prefs.getInt(KEY_WORKERS, 1).coerceIn(1, RootShell.MAX_WORKERS)
        set(value) {
            prefs.edit { putInt(KEY_WORKERS, value.coerceIn(1, RootShell.MAX_WORKERS)) }
        }

    val hasCustomPassword: Boolean
        get() = prefs.contains(KEY_PASSWORD_HASH)

    val defaultPassword: String get() = DEFAULT_PASSWORD

    override fun checkPassword(pwd: String): Boolean {
        val stored = prefs.getString(KEY_PASSWORD_HASH, null)
        if (stored == null) return constantTimeEquals(pwd, DEFAULT_PASSWORD)
        val ok = PasswordHash.matches(pwd, stored)
        // 旧格式（无盐 sha256）校验通过后顺手升级成 PBKDF2，用户无感
        if (ok && PasswordHash.isLegacy(stored)) {
            runCatching { prefs.edit { putString(KEY_PASSWORD_HASH, PasswordHash.hash(pwd)) } }
        }
        return ok
    }

    fun setPassword(pwd: String) {
        require(pwd.length >= 4) { "密码长度至少 4 位" }
        prefs.edit { putString(KEY_PASSWORD_HASH, PasswordHash.hash(pwd)) }
    }

    override fun approvedName(mac: String): String? {
        val key = normalize(mac)
        return prefs.getStringSet(KEY_APPROVED, emptySet())
            ?.firstOrNull { it.startsWith("$key$SEP") }
            ?.substringAfter(SEP)
    }

    override fun setApproved(mac: String, name: String) {
        val key = normalize(mac)
        if (key.isBlank()) return
        val set = currentApproved().filterNot { it.startsWith("$key$SEP") }.toMutableSet()
        set += "$key$SEP${cleanName(name)}"
        prefs.edit { putStringSet(KEY_APPROVED, set) }
    }

    override fun removeApproved(mac: String) {
        val key = normalize(mac)
        val set = currentApproved().filterNot { it.startsWith("$key$SEP") }.toSet()
        prefs.edit { putStringSet(KEY_APPROVED, set) }
    }

    fun clearApprovals() {
        prefs.edit { remove(KEY_APPROVED) }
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
        if (!name.isNullOrBlank()) set += "$key$SEP${cleanName(name)}"
        prefs.edit { putStringSet(KEY_ALIASES, set) }
    }

    private fun currentApproved(): Set<String> =
        HashSet(prefs.getStringSet(KEY_APPROVED, emptySet()) ?: emptySet())

    private fun normalize(mac: String): String = mac.trim().lowercase(Locale.US)

    /**
     * 设备名会拼进 `mac\u0001name` 存进字符串集合，名字里带控制字符（尤其 \u0001）
     * 会破坏这条记录的解析，所以写入前统一清洗，顺带限制长度。
     */
    private fun cleanName(raw: String): String =
        raw.filter { !it.isISOControl() }.trim().take(MAX_NAME_LEN)

    private fun constantTimeEquals(a: String, b: String): Boolean =
        MessageDigest.isEqual(
            a.toByteArray(Charsets.UTF_8),
            b.toByteArray(Charsets.UTF_8)
        )

    companion object {
        private const val KEY_MODE = "auth_mode"
        private const val KEY_PORT = "portal_port"
        private const val KEY_IFACE = "override_iface"
        private const val KEY_GATEWAY = "override_gateway"
        private const val KEY_PASSWORD_HASH = "password_hash"
        private const val KEY_APPROVED = "approved_devices"
        private const val KEY_ALIASES = "device_aliases"
        private const val KEY_DNS_HIJACK = "dns_hijack"
        private const val KEY_ACTIVATION = "activation_mode"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_WORKERS = "worker_count"
        private const val KEY_ACTIVITY = "activity_log"
        private const val KEY_SAMPLE_INTERVAL = "sample_interval_ms"
        private const val KEY_LAST_EXPORT = "last_export_ref"
        private const val KEY_LAST_EXPORT_LABEL = "last_export_label"
        private const val SEP = "\u0001"
        private const val MAX_NAME_LEN = 32
        private const val DEFAULT_PORT = 8080
        const val DEFAULT_SAMPLE_INTERVAL_MS = 2000
        const val MIN_SAMPLE_INTERVAL_MS = 1000
        const val MAX_SAMPLE_INTERVAL_MS = 5000
        const val DEFAULT_PASSWORD = "12345678"
    }
}
