package com.yuqi.portal.core

import org.junit.Assert.assertEquals
import org.junit.Test

class DeviceModelTest {

    @Test
    fun iosSafari_reportsDeviceFamily() {
        val ua = "Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 " +
            "(KHTML, like Gecko) Version/18.1 Mobile/15E148 Safari/604.1"
        assertEquals("iPhone", PortalController.parseDeviceModel(ua))
    }

    @Test
    fun ipadOsSafari_disguisedAsMac_isRecognizedAsIpad() {
        val ua = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 " +
            "(KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1"
        assertEquals("iPad", PortalController.parseDeviceModel(ua))
    }

    @Test
    fun macSafari_reportsMac() {
        val ua = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 " +
            "(KHTML, like Gecko) Version/17.0 Safari/605.1.15"
        assertEquals("Mac", PortalController.parseDeviceModel(ua))
    }

    @Test
    fun android_skipsLocaleAndGenericTokens() {
        val ua = "Mozilla/5.0 (Linux; U; Android 9; zh-CN; MI 8 Build/PKQ1.180729.001) " +
            "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"
        assertEquals("MI 8", PortalController.parseDeviceModel(ua))
    }

    @Test
    fun androidGenericReducedUa_returnsNull() {
        val ua = "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/120.0 Mobile Safari/537.36"
        assertEquals(null, PortalController.parseDeviceModel(ua))
    }

    @Test
    fun windows_reportsPc() {
        val ua = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/120.0 Safari/537.36"
        assertEquals("Windows PC", PortalController.parseDeviceModel(ua))
    }
}
