package com.ashkb.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.3.3（审查 B15 / T13）：注射打卡前的发热软提示判定。
 *
 * 验收口径来自工作拆解：38.2℃ → 提示；37.5℃ → 不提示；无体温记录 → 不提示。
 * 阈值定为 38.0（低于同页的发热警报 38.5、高于发热下限 37.3）：注射是「打进去收不回」
 * 的动作，比列表警报更早一步确认更划算；取 37.3 会天天弹，取 38.5 则等于警报才提醒。
 */
class InjectionFeverPromptTest {

    @Test
    fun `三十八度二提示`() {
        assertEquals(38.2, InjectionFeverPrompt.prompt("injection", 38.2)!!.temperature, 0.0)
    }

    @Test
    fun `三十七度五不提示`() {
        assertNull(InjectionFeverPrompt.prompt("injection", 37.5))
    }

    @Test
    fun `无体温记录不提示`() {
        assertNull(InjectionFeverPrompt.prompt("injection", null))
    }

    @Test
    fun `口服药不提示`() {
        assertNull(InjectionFeverPrompt.prompt("oral", 39.5))
    }

    @Test
    fun `阈值边界三十八度提示三十七度九九不提示`() {
        assertEquals(38.0, InjectionFeverPrompt.prompt("injection", 38.0)!!.temperature, 0.0)
        assertNull(InjectionFeverPrompt.prompt("injection", 37.99))
    }

    @Test
    fun `提示文案里的体温保留一位小数且用 Locale US`() {
        val prompt = InjectionFeverPrompt.prompt("injection", 38.25)
        assertEquals("38.3", prompt?.temperatureText)
        assertTrue(prompt!!.temperature == 38.25)
    }

    @Test
    fun `阈值低于同页发热警报且高于发热下限`() {
        assertTrue(InjectionFever.INJECTION_DAY_FEVER < ClinicalThresholds.FEVER_ALERT)
        assertTrue(InjectionFever.INJECTION_DAY_FEVER > ClinicalThresholds.FEVER_LOW)
    }
}
