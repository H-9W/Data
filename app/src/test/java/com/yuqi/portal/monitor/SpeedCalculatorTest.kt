package com.yuqi.portal.monitor

import org.junit.Assert.assertEquals
import org.junit.Test

class SpeedCalculatorTest {

    @Test
    fun rate_normalDelta() {
        assertEquals(1000L, SpeedCalculator.rate(1000, 3000, 2000))
    }

    @Test
    fun rate_counterResetUsesCurrentValue() {
        assertEquals(500L, SpeedCalculator.rate(5000, 1000, 2000))
    }

    @Test
    fun rate_elapsedZeroReturnsZero() {
        assertEquals(0L, SpeedCalculator.rate(1000, 3000, 0))
    }

    @Test
    fun rate_negativeElapsedReturnsZero() {
        assertEquals(0L, SpeedCalculator.rate(1000, 3000, -100))
    }

    @Test
    fun rate_zeroCountersReturnZero() {
        assertEquals(0L, SpeedCalculator.rate(0, 0, 1000))
    }
}
