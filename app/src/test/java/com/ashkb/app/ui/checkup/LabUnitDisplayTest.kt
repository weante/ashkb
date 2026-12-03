package com.ashkb.app.ui.checkup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 2026-12-03（§7-B 真机走查）：没有单位的化验项被写进 `-` 占位符，列表里渲染成
 * 「0.7 - 偏低」——把「无单位」显示成了一个像模像样的单位。判据只清纯占位符。
 */
class LabUnitDisplayTest {

    @Test
    fun `占位符不当作单位`() {
        assertNull(displayUnit("-"))
        assertNull(displayUnit(" — "))
        assertNull(displayUnit(""))
        assertNull(displayUnit("   "))
        assertNull(displayUnit(null))
    }

    @Test
    fun `真实单位原样保留`() {
        assertEquals("mg/L", displayUnit("mg/L"))
        assertEquals("×10⁹/L", displayUnit(" ×10⁹/L "))
        assertEquals("%", displayUnit("%"))
        // 只认「整体等于占位符」，不当子串清洗：`mg-` 这种怪单位不该被静默改掉
        assertEquals("mg-", displayUnit("mg-"))
    }
}
