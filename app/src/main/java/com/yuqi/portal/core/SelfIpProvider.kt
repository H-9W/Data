package com.yuqi.portal.core

import java.net.Inet4Address
import java.net.NetworkInterface

/**
 * 1.5：本机站点内 IPv4 地址查询，从 `PortalController` 抽出。
 *
 * 场景：本机既开了热点、又作为客户端连上同一个热点时，它自己也会出现在设备列表里，
 * 用这些地址就能在界面上明确标成「本机 / 本设备」，避免和访客混淆。
 *
 * 枚举网卡本身不贵，但每 2 秒一次、每轮都分配一批对象没有必要；地址变化（连上/断开热点）
 * 通常以秒计，[ttlMs] 的缓存足够跟上，又不会让轮询白白做重复工作。
 */
class SelfIpProvider(
    private val ttlMs: Long = DEFAULT_TTL_MS,
    private val clock: () -> Long = System::currentTimeMillis,
    /** 便于单测注入固定的地址列表；生产环境走系统网卡枚举。 */
    private val source: (() -> List<String>)? = null
) {

    private var cache: List<String> = emptyList()
    private var cachedAt: Long? = null

    fun current(): List<String> {
        val now = clock()
        val at = cachedAt
        if (at != null && now - at < ttlMs) return cache
        val fresh = (source ?: ::enumerate)()
        cache = fresh
        cachedAt = now
        return fresh
    }

    /** 连接状态可能刚变（启停门户、切换热点），下一次重新读一次网卡地址。 */
    fun invalidate() {
        cachedAt = null
    }

    private fun enumerate(): List<String> = runCatching {
        val result = ArrayList<String>(4)
        val interfaces = NetworkInterface.getNetworkInterfaces() ?: return emptyList()
        for (iface in interfaces) {
            if (!iface.isUp || iface.isLoopback) continue
            for (address in iface.inetAddresses) {
                val ip = address as? Inet4Address ?: continue
                if (!ip.isSiteLocalAddress) continue
                val text = ip.hostAddress ?: continue
                if (text.isNotBlank() && text !in result) result.add(text)
            }
        }
        result
    }.getOrDefault(emptyList())

    companion object {
        const val DEFAULT_TTL_MS = 10_000L
    }
}
