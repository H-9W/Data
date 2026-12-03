package com.yuqi.portal.monitor

object SpeedCalculator {

    fun rate(prevBytes: Long, currBytes: Long, elapsedMs: Long): Long {
        if (elapsedMs <= 0) return 0
        if (currBytes < prevBytes) {
            // 计数器重置，按当前累计值估算
            return currBytes * 1000 / elapsedMs
        }
        return (currBytes - prevBytes) * 1000 / elapsedMs
    }
}
