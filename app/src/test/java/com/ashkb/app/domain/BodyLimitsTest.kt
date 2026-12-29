package com.ashkb.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.3.13（Zcode 审计 P1-8）：体重 / 体测可信区间与化验判读的非有限值保护。
 *
 * 区间与 `VitalsSheet` 的体温/血压/心率同一思路：界面按同一组 [BodyLimits] 做门禁，
 * 仓储在 `saveWeight` / `saveBodyMeasure` 里再兜一层底（见 `BodyRangeGuardTest`）。
 */
class BodyLimitsTest {

    @Test
    fun `weight range accepts plausible values and rejects the rest`() {
        assertTrue(BodyLimits.weightOk(20.0))
        assertTrue(BodyLimits.weightOk(65.5))
        assertTrue(BodyLimits.weightOk(500.0))
        assertFalse(BodyLimits.weightOk(19.9))
        assertFalse(BodyLimits.weightOk(500.1))
        assertFalse(BodyLimits.weightOk(0.0))
        assertFalse(BodyLimits.weightOk(-70.0))
        assertFalse(BodyLimits.weightOk(Double.NaN))
        assertFalse(BodyLimits.weightOk(Double.POSITIVE_INFINITY))
    }

    @Test
    fun `height girth and bmi ranges reject non finite and out of range`() {
        assertTrue(BodyLimits.heightOk(170.0))
        assertFalse(BodyLimits.heightOk(49.9))
        assertFalse(BodyLimits.heightOk(250.1))
        assertFalse(BodyLimits.heightOk(Double.NEGATIVE_INFINITY))
        assertTrue(BodyLimits.girthOk(80.0))
        assertFalse(BodyLimits.girthOk(29.9))
        assertFalse(BodyLimits.girthOk(300.1))
        assertFalse(BodyLimits.girthOk(Double.NaN))
        assertTrue(BodyLimits.bmiOk(22.5))
        assertFalse(BodyLimits.bmiOk(7.9))
        assertFalse(BodyLimits.bmiOk(100.1))
        assertFalse(BodyLimits.bmiOk(Double.NaN))
    }

    @Test
    fun `lab judge refuses to call a non finite value normal`() {
        assertNull(
            "NaN 与任何界比较都为 false，此前会落到 normal",
            LabBoundary.judge(Double.NaN, 0.0, 10.0, true, true),
        )
        assertNull(
            "Infinity 同理",
            LabBoundary.judge(Double.POSITIVE_INFINITY, 0.0, 10.0, true, true),
        )
        assertNull(
            "负无穷同理",
            LabBoundary.judge(Double.NEGATIVE_INFINITY, 0.0, 10.0, true, true),
        )
        // 正常有限值不受影响
        assertEquals("normal", LabBoundary.judge(5.0, 0.0, 10.0, true, true))
        assertEquals("high", LabBoundary.judge(11.0, 0.0, 10.0, true, true))
    }

    @Test
    fun `fever and morning stiffness reject implausible values`() {
        assertTrue(BodyLimits.feverTempOk(30.0))
        assertTrue(BodyLimits.feverTempOk(45.0))
        assertFalse(BodyLimits.feverTempOk(29.9))
        assertFalse(BodyLimits.feverTempOk(45.1))
        assertFalse(BodyLimits.feverTempOk(Double.NaN))
        assertTrue(BodyLimits.morningStiffnessOk(0))
        assertTrue(BodyLimits.morningStiffnessOk(1440))
        assertFalse(BodyLimits.morningStiffnessOk(-1))
        assertFalse(BodyLimits.morningStiffnessOk(1441))
    }
}
