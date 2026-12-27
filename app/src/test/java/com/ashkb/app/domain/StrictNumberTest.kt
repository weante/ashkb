package com.ashkb.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * v1.3.13（Zcode 审计 P1-8）：用户可输入数值解析必须是「有限十进制数」。
 *
 * 原状：`toDoubleOrNull()` 接受 `NaN` / `Infinity` / `1e999` / `0x1p3`，
 * 入库存疑、绘图层 `Float.roundToInt()` 直接崩；且 `NaN` 与参考界比较恒为 false，
 * 会被判读成正常。这里钉住解析器对各类写法的接受/拒绝口径。
 */
class StrictNumberTest {

    @Test
    fun `accepts plain decimals signs exponents and whitespace`() {
        assertEquals(38.5, "38.5".toFiniteDoubleOrNull())
        assertEquals(-2.0, "-2".toFiniteDoubleOrNull())
        assertEquals(0.5, ".5".toFiniteDoubleOrNull())
        assertEquals(12.0, "12.".toFiniteDoubleOrNull())
        assertEquals(1500.0, "1.5e3".toFiniteDoubleOrNull())
        assertEquals(0.015, "1.5E-2".toFiniteDoubleOrNull())
        assertEquals(42.0, "  42  ".toFiniteDoubleOrNull())
        assertEquals(1.5f, "1.5".toFiniteFloatOrNull())
    }

    @Test
    fun `rejects non finite values`() {
        assertNull("NaN".toFiniteDoubleOrNull())
        assertNull("Infinity".toFiniteDoubleOrNull())
        assertNull("-Infinity".toFiniteDoubleOrNull())
        assertNull("+Infinity".toFiniteDoubleOrNull())
        assertNull("1e999".toFiniteDoubleOrNull())
        assertNull("-1e999".toFiniteDoubleOrNull())
        assertNull("1e999".toFiniteFloatOrNull())
        assertNull("NaN".toFiniteFloatOrNull())
    }

    @Test
    fun `rejects hex floats and non numeric text`() {
        assertNull("0x1p3".toFiniteDoubleOrNull())
        assertNull("".toFiniteDoubleOrNull())
        assertNull("   ".toFiniteDoubleOrNull())
        assertNull("abc".toFiniteDoubleOrNull())
        assertNull("12 kg".toFiniteDoubleOrNull())
        assertNull("1,5".toFiniteDoubleOrNull())
        assertNull("1_000".toFiniteDoubleOrNull())
        assertNull("１２".toFiniteDoubleOrNull())
        assertNull(".".toFiniteDoubleOrNull())
        assertNull("+".toFiniteDoubleOrNull())
    }
}
