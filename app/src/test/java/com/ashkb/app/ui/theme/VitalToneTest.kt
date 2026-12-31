package com.ashkb.app.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Test

/** v1.3.18（P3-19）：三项体征判色的共享纯函数边界（AppShell 摘要格与 VitalsHero 同一口径）。 */
class VitalToneTest {

    @Test
    fun `体温判色是纯函数且边界不越界`() {
        assertEquals(StatusTone.Neutral, temperatureTone(null))
        assertEquals(StatusTone.Success, temperatureTone(36.5))
        assertEquals(StatusTone.Warning, temperatureTone(37.3))
        assertEquals(StatusTone.Warning, temperatureTone(38.4))
        assertEquals(StatusTone.Danger, temperatureTone(38.5))
    }

    @Test
    fun `血压判色缺一不判定高低优先`() {
        assertEquals(StatusTone.Neutral, bloodPressureTone(null, 80))
        assertEquals(StatusTone.Neutral, bloodPressureTone(120, null))
        assertEquals(StatusTone.Danger, bloodPressureTone(140, 80))
        assertEquals(StatusTone.Danger, bloodPressureTone(120, 90))
        assertEquals(StatusTone.Warning, bloodPressureTone(90, 60))
        assertEquals(StatusTone.Success, bloodPressureTone(120, 80))
    }

    @Test
    fun `心率判色越界提醒且缺值中性`() {
        assertEquals(StatusTone.Neutral, heartRateTone(null))
        assertEquals(StatusTone.Success, heartRateTone(60))
        assertEquals(StatusTone.Success, heartRateTone(100))
        assertEquals(StatusTone.Warning, heartRateTone(101))
        assertEquals(StatusTone.Warning, heartRateTone(59))
    }
}
