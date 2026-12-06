package com.yuqi.portal.monitor

import androidx.compose.runtime.Immutable
import java.util.Locale

/** 某个设备访问过的一个域名：次数与首末时间。 */
@Immutable
data class ActivityEntry(
    val host: String,
    val count: Int,
    val firstAt: Long,
    val lastAt: Long
)

/** 全局「最近访问」流里的一条。 */
@Immutable
data class RecentVisit(
    val key: String,
    val host: String,
    val at: Long
)

/**
 * 访客访问记录（1.3 新增）。
 *
 * 未认证设备的 DNS 请求会被防火墙重定向到内置应答器，因此「域名」就是设备上网时
 * 第一批暴露出来的目的地。这里按设备（MAC，取不到时退化为 ip）聚合：
 *
 * - 每台设备保留最近 [perDeviceLimit] 个不同域名，重复访问只累加次数与最近时间；
 * - 全局保留 [recentLimit] 条最近访问，用于实时页的「最近访问」卡片；
 * - 系统探测类域名（connectivitycheck、MTalk、portal 自身）单独归类，避免刷屏；
 * - 记录可一键清空，也可在设置里整体关闭。
 *
 * 全部操作都在小锁内完成，门户线程写入不会被界面读取阻塞。
 */
class DeviceActivityStore(
    private val perDeviceLimit: Int = 80,
    private val maxDevices: Int = 64,
    private val recentLimit: Int = 40,
    private val enabled: () -> Boolean = { true }
) {

    private val lock = Any()
    private val perDevice = LinkedHashMap<String, LinkedHashMap<String, ActivityEntry>>()
    private val recent = ArrayDeque<RecentVisit>()
    private var total = 0

    fun note(key: String, host: String, at: Long = System.currentTimeMillis()) {
        if (key.isBlank()) return
        val clean = host.trim().lowercase(Locale.US)
        if (clean.isBlank() || !enabled() || isNoise(clean)) return
        synchronized(lock) {
            val hosts = perDevice.getOrPut(key) { LinkedHashMap() }
            val old = hosts[clean]
            hosts[clean] = if (old == null) {
                ActivityEntry(clean, 1, at, at)
            } else {
                old.copy(count = old.count + 1, lastAt = at)
            }
            // 超出容量时丢掉最久没被访问的那一条，保留最近用过的域名
            while (hosts.size > perDeviceLimit) {
                val oldest = hosts.entries.minByOrNull { it.value.lastAt } ?: break
                hosts.remove(oldest.key)
            }
            // 设备太多时丢掉最久未更新的设备
            while (perDevice.size > maxDevices) {
                val oldest = perDevice.entries.minByOrNull { entry ->
                    entry.value.values.maxOfOrNull { it.lastAt } ?: 0L
                } ?: break
                perDevice.remove(oldest.key)
            }
            recent.addLast(RecentVisit(key, clean, at))
            while (recent.size > recentLimit) recent.removeFirst()
            total++
        }
    }

    /** 设备详情用：按 MAC / ip 两种键合并，按最近访问时间排序。 */
    fun forDevice(keys: Collection<String>): List<ActivityEntry> {
        val merged = HashMap<String, ActivityEntry>()
        synchronized(lock) {
            for (key in keys) {
                val hosts = perDevice[key] ?: continue
                for (entry in hosts.values) {
                    val old = merged[entry.host]
                    merged[entry.host] = if (old == null) {
                        entry
                    } else {
                        ActivityEntry(
                            host = entry.host,
                            count = old.count + entry.count,
                            firstAt = minOf(old.firstAt, entry.firstAt),
                            lastAt = maxOf(old.lastAt, entry.lastAt)
                        )
                    }
                }
            }
        }
        return merged.values.sortedWith(compareByDescending<ActivityEntry> { it.lastAt }.thenByDescending { it.count })
    }

    fun recent(limit: Int = 8): List<RecentVisit> = synchronized(lock) {
        recent.toList().takeLast(limit).reversed()
    }

    val totalVisits: Int get() = synchronized(lock) { total }

    fun deviceCount(): Int = synchronized(lock) { perDevice.size }

    fun clear() {
        synchronized(lock) {
            perDevice.clear()
            recent.clear()
            total = 0
        }
    }

    companion object {
        /** 系统连通性探测/推送类域名：不是「人访问的网站」，不计入访问记录。 */
        private val NOISE = listOf(
            "connectivitycheck.gstatic.com",
            "connectivitycheck.android.com",
            "www.google.com",
            "clients3.google.com",
            "mtalk.google.com",
            "android.clients.google.com",
            "time.android.com",
            "time.izatcloud.net",
            "weather.izatcloud.net",
            "captive.apple.com",
            "gateway.icloud.com",
            "www.apple.com",
            "miui.com",
            "update.miui.com",
            "data.mistat.xiaomi.com",
            "api.miwifi.com",
            "cdn.pic.mi.com",
            "localhost"
        )

        fun isNoise(host: String): Boolean {
            if (NOISE.any { host == it }) return true
            // 纯数字化 / 本地网段的解析（如 192.168.1.1）没有「访问了什么」的含义
            if (host.all { it.isDigit() || it == '.' }) return true
            if (host.startsWith("192.168.") || host.startsWith("10.") || host.startsWith("172.16.")) return true
            return false
        }
    }
}
