package com.yuqi.portal.core

import com.yuqi.portal.session.AuthMode
import com.yuqi.portal.session.AuthOutcome
import com.yuqi.portal.util.ClientProfile
import com.yuqi.portal.util.DeviceModelCatalog
import com.yuqi.portal.util.Json

/**
 * 1.5：门户接口返回的 JSON 组装，从 `PortalController` 里抽成纯函数。
 *
 * 抽出来的原因有两个：控制器只负责编排，不该再拼字符串；纯函数可以用单测把
 * 「字段有没有少、访客名里的特殊字符会不会破坏 JSON」这类问题钉死。
 */
object PortalPayloads {

    /** 一位访客客户端在当前请求里的可读信息（UA 与电脑名都来自控制器缓存）。 */
    data class Client(
        val ip: String,
        val userAgent: String?,
        val pcName: String?,
        /** 控制器里已经解析好的设备型号（含电脑名合成结果），为空时按 UA 现算。 */
        val knownModel: String? = null,
        val knownLabel: String? = null
    ) {
        val profile: ClientProfile.Profile get() = ClientProfile.parse(userAgent)
    }

    fun config(
        mode: AuthMode,
        gateway: String,
        port: Int,
        version: String,
        dns: Boolean,
        client: Client
    ): String {
        val profile = client.profile
        return Json.obj(
            "mode" to mode.name,
            "gateway" to gateway,
            "port" to port,
            "version" to version,
            "ip" to client.ip,
            "dns" to dns,
            "model" to (client.knownModel ?: DeviceModelCatalog.display(client.userAgent)),
            "clientLabel" to client.knownLabel.orEmpty(),
            "os" to profile.os,
            "browser" to profile.browser,
            "category" to profile.category,
            "isPc" to profile.isPc,
            "pcName" to client.pcName.orEmpty()
        )
    }

    fun status(
        status: String,
        name: String,
        mode: AuthMode,
        gateway: String,
        since: Long,
        client: Client
    ): String {
        val profile = client.profile
        return Json.obj(
            "status" to status,
            "name" to name,
            "ip" to client.ip,
            "mode" to mode.name,
            "gateway" to gateway,
            "model" to (client.knownModel ?: DeviceModelCatalog.display(client.userAgent)),
            "clientLabel" to client.knownLabel.orEmpty(),
            "os" to profile.os,
            "browser" to profile.browser,
            "category" to profile.category,
            "isPc" to profile.isPc,
            "pcName" to client.pcName.orEmpty(),
            "since" to since
        )
    }

    fun auth(outcome: AuthOutcome): String = when (outcome) {
        is AuthOutcome.Ok -> Json.obj(
            "status" to outcome.status.name,
            "message" to outcome.message
        )

        is AuthOutcome.Err -> Json.obj(
            "status" to "ERROR",
            "message" to outcome.message
        )
    }
}
