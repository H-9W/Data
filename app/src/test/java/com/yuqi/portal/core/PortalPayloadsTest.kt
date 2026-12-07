package com.yuqi.portal.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.5：门户接口 JSON 改成纯函数后，把字段与转义钉死，避免重构漏字段。
 *
 * 单测跑在 JVM 上，`android.jar` 里的 `org.json` 只是桩，所以这里断言序列化后的
 * 原文片段，而不是再解析一遍。
 */
class PortalPayloadsTest {

    private val iphoneUa =
        "Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 " +
            "(KHTML, like Gecko) Version/18.1 Mobile/15E148 Safari/604.1"

    private fun config(client: PortalPayloads.Client) = PortalPayloads.config(
        mode = com.yuqi.portal.session.AuthMode.PASSWORD,
        gateway = "192.168.43.1",
        port = 8080,
        version = "1.5",
        dns = true,
        client = client
    )

    @Test
    fun configCarriesEveryField() {
        // 型号由控制器传入（缓存里已经解析好的那份），这里不依赖机型目录的具体映射
        val json = config(
            PortalPayloads.Client("192.168.43.23", iphoneUa, "", knownModel = "iPhone")
        )
        assertTrue(json.contains("\"mode\":\"PASSWORD\""))
        assertTrue(json.contains("\"gateway\":\"192.168.43.1\""))
        assertTrue(json.contains("\"port\":8080"))
        assertTrue(json.contains("\"version\":\"1.5\""))
        assertTrue(json.contains("\"ip\":\"192.168.43.23\""))
        assertTrue(json.contains("\"dns\":true"))
        assertTrue(json.contains("\"model\":\"iPhone\""))
        assertTrue(json.contains("\"os\":\"iPhone\""))
        assertTrue(json.contains("\"isPc\":false"))
        assertTrue(json.contains("\"pcName\":\"\""))
    }

    @Test
    fun statusEscapesVisitorName() {
        val json = PortalPayloads.status(
            status = "APPROVED",
            name = "小明\"<script>",
            mode = com.yuqi.portal.session.AuthMode.APPROVAL,
            gateway = "192.168.43.1",
            since = 42L,
            client = PortalPayloads.Client("192.168.43.24", iphoneUa, null)
        )
        // 引号被 JSON 转义，尖括号不出现在裸标签位置，门户再按文本渲染
        assertTrue(json.contains("\"name\":\"小明\\\"<script>\""))
        assertTrue(json.contains("\"status\":\"APPROVED\""))
        assertTrue(json.contains("\"since\":42"))
        assertFalse(json.contains("<script>\"}"))
    }

    @Test
    fun authMapsOutcomes() {
        val ok = PortalPayloads.auth(
            com.yuqi.portal.session.AuthOutcome.Ok(
                com.yuqi.portal.session.SessionStatus.APPROVED, "通过"
            )
        )
        assertTrue(ok.contains("\"status\":\"APPROVED\""))
        assertTrue(ok.contains("\"message\":\"通过\""))

        val err = PortalPayloads.auth(com.yuqi.portal.session.AuthOutcome.Err("密码错误"))
        assertTrue(err.contains("\"status\":\"ERROR\""))
        assertTrue(err.contains("\"message\":\"密码错误\""))
    }
}
